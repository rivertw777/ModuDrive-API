resource "aws_lb" "main" {
  name               = var.project
  load_balancer_type = "application"
  subnets            = module.vpc.public_subnets
  security_groups    = [aws_security_group.alb.id]

  # 이름이 이상한 헤더와 클라이언트가 보낸 X_USER_ID가 gateway에 닿지 않게 한다
  drop_invalid_header_fields = true
  enable_deletion_protection = var.deletion_protection
}

resource "aws_lb_target_group" "gateway" {
  name        = "${var.project}-gateway"
  port        = local.service_ports.gateway
  protocol    = "HTTP"
  target_type = "ip"
  vpc_id      = module.vpc.vpc_id

  # 기본값(30초 간격 5회)은 배포마다 몇 분을 붙잡아 10초 간격 2회로 줄인다
  health_check {
    port              = "9464"
    path              = "/actuator/health/readiness"
    matcher           = "200"
    interval          = 10
    healthy_threshold = 2
  }

  deregistration_delay = var.alb_deregistration_delay
}

# 도메인이 없으면 HTTP만 열려 로그인할 수 없다(__Host- 쿠키는 HTTPS에서만 동작한다)
resource "aws_acm_certificate" "api" {
  count = local.domain_based ? 1 : 0

  domain_name       = "api.${var.domain_name}"
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_route53_record" "api_cert_validation" {
  for_each = local.domain_based ? {
    for o in aws_acm_certificate.api[0].domain_validation_options : o.domain_name => o
  } : {}

  zone_id = aws_route53_zone.main[0].zone_id
  name    = each.value.resource_record_name
  type    = each.value.resource_record_type
  ttl     = 300
  records = [each.value.resource_record_value]
}

resource "aws_acm_certificate_validation" "api" {
  count = local.domain_based ? 1 : 0

  certificate_arn         = aws_acm_certificate.api[0].arn
  validation_record_fqdns = [for r in aws_route53_record.api_cert_validation : r.fqdn]
}

resource "aws_lb_listener" "https" {
  count = local.domain_based ? 1 : 0

  load_balancer_arn = aws_lb.main.arn
  port              = 443
  protocol          = "HTTPS"
  ssl_policy        = "ELBSecurityPolicy-TLS13-1-2-2021-06"
  certificate_arn   = aws_acm_certificate_validation.api[0].certificate_arn

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.gateway.arn
  }
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.main.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type             = local.domain_based ? "redirect" : "forward"
    target_group_arn = local.domain_based ? null : aws_lb_target_group.gateway.arn

    dynamic "redirect" {
      for_each = local.domain_based ? [1] : []
      content {
        port        = "443"
        protocol    = "HTTPS"
        status_code = "HTTP_301"
      }
    }
  }
}

resource "aws_route53_record" "api" {
  count = local.domain_based ? 1 : 0

  zone_id = aws_route53_zone.main[0].zone_id
  name    = "api.${var.domain_name}"
  type    = "A"

  alias {
    name                   = aws_lb.main.dns_name
    zone_id                = aws_lb.main.zone_id
    evaluate_target_health = true
  }
}
