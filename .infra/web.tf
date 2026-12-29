# HTTPS가 필요해 domain_name이 없으면 아무것도 만들지 않는다

# CloudFront는 us-east-1의 인증서만 받는다
provider "aws" {
  alias               = "us_east_1"
  region              = "us-east-1"
  allowed_account_ids = var.account_id == null ? null : [var.account_id]

  default_tags {
    tags = {
      Project     = var.project
      Environment = var.environment
      ManagedBy   = "terraform"
    }
  }
}

locals {
  web_domain = local.domain_based ? "app.${var.domain_name}" : null

  # ModuDrive-WEB vite.config.ts의 contentSecurityPolicy()와 같아야 하므로 함께 바꾼다
  web_csp = local.domain_based ? join("; ", [
    "default-src 'self'",
    "script-src 'self'",
    "style-src 'self' https://fonts.googleapis.com",
    "font-src 'self' https://fonts.gstatic.com",
    "img-src 'self' blob: data:",
    "media-src 'self' blob: https://api.${var.domain_name}",
    # 블록은 브라우저가 버킷으로 직접 올린다
    "connect-src 'self' https://api.${var.domain_name} https://${aws_s3_bucket.storage.bucket_regional_domain_name}",
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
  ]) : null
}

# 공개된 빌드 결과물만 있어 비우고 바꿔도 되므로 prevent_destroy를 두지 않는다
resource "aws_s3_bucket" "web" {
  count = local.domain_based ? 1 : 0

  bucket        = "${var.project}-web-${data.aws_caller_identity.current.account_id}"
  force_destroy = true
}

resource "aws_s3_bucket_public_access_block" "web" {
  count = local.domain_based ? 1 : 0

  bucket                  = aws_s3_bucket.web[0].id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# CloudFront를 거치지 않고 버킷을 직접 읽지 못하게 한다
resource "aws_s3_bucket_policy" "web" {
  count = local.domain_based ? 1 : 0

  bucket = aws_s3_bucket.web[0].id
  policy = data.aws_iam_policy_document.web_bucket[0].json
}

data "aws_iam_policy_document" "web_bucket" {
  count = local.domain_based ? 1 : 0

  statement {
    actions   = ["s3:GetObject"]
    resources = ["${aws_s3_bucket.web[0].arn}/*"]
    principals {
      type        = "Service"
      identifiers = ["cloudfront.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "AWS:SourceArn"
      values   = [aws_cloudfront_distribution.web[0].arn]
    }
  }
}

resource "aws_acm_certificate" "web" {
  count    = local.domain_based ? 1 : 0
  provider = aws.us_east_1

  domain_name       = local.web_domain
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_route53_record" "web_cert_validation" {
  for_each = local.domain_based ? {
    for o in aws_acm_certificate.web[0].domain_validation_options : o.domain_name => o
  } : {}

  zone_id = aws_route53_zone.main[0].zone_id
  name    = each.value.resource_record_name
  type    = each.value.resource_record_type
  records = [each.value.resource_record_value]
  ttl     = 300
}

resource "aws_acm_certificate_validation" "web" {
  count    = local.domain_based ? 1 : 0
  provider = aws.us_east_1

  certificate_arn         = aws_acm_certificate.web[0].arn
  validation_record_fqdns = [for r in aws_route53_record.web_cert_validation : r.fqdn]
}

resource "aws_cloudfront_origin_access_control" "web" {
  count = local.domain_based ? 1 : 0

  name                              = "${var.project}-web"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

resource "aws_cloudfront_response_headers_policy" "web" {
  count = local.domain_based ? 1 : 0

  name = "${var.project}-web"

  security_headers_config {
    content_security_policy {
      content_security_policy = local.web_csp
      override                = true
    }
    strict_transport_security {
      access_control_max_age_sec = 31536000
      include_subdomains         = true
      override                   = true
    }
    content_type_options {
      override = true
    }
    frame_options {
      frame_option = "DENY"
      override     = true
    }
    referrer_policy {
      referrer_policy = "strict-origin-when-cross-origin"
      override        = true
    }
  }
}

data "aws_cloudfront_cache_policy" "caching_optimized" {
  name = "Managed-CachingOptimized"
}

resource "aws_cloudfront_distribution" "web" {
  count = local.domain_based ? 1 : 0

  enabled             = true
  is_ipv6_enabled     = true
  aliases             = [local.web_domain]
  default_root_object = "index.html"
  http_version        = "http2and3"
  # 한국 엣지가 들어 있는 가장 싼 등급이다
  price_class = "PriceClass_200"

  origin {
    origin_id                = "web"
    domain_name              = aws_s3_bucket.web[0].bucket_regional_domain_name
    origin_access_control_id = aws_cloudfront_origin_access_control.web[0].id
  }

  default_cache_behavior {
    target_origin_id           = "web"
    viewer_protocol_policy     = "redirect-to-https"
    allowed_methods            = ["GET", "HEAD"]
    cached_methods             = ["GET", "HEAD"]
    compress                   = true
    cache_policy_id            = data.aws_cloudfront_cache_policy.caching_optimized.id
    response_headers_policy_id = aws_cloudfront_response_headers_policy.web[0].id
  }

  # SPA 경로는 객체가 없어 S3가 403으로 답하므로 index.html로 돌려 라우터가 처리하게 한다
  custom_error_response {
    error_code         = 403
    response_code      = 200
    response_page_path = "/index.html"
  }
  custom_error_response {
    error_code         = 404
    response_code      = 200
    response_page_path = "/index.html"
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  viewer_certificate {
    acm_certificate_arn      = aws_acm_certificate_validation.web[0].certificate_arn
    ssl_support_method       = "sni-only"
    minimum_protocol_version = "TLSv1.2_2021"
  }
}

resource "aws_route53_record" "web" {
  for_each = local.domain_based ? toset(["A", "AAAA"]) : toset([])

  zone_id = aws_route53_zone.main[0].zone_id
  name    = local.web_domain
  type    = each.key

  alias {
    name                   = aws_cloudfront_distribution.web[0].domain_name
    zone_id                = aws_cloudfront_distribution.web[0].hosted_zone_id
    evaluate_target_health = false
  }
}

# 해당 저장소의 demo environment만 신뢰하며, dist/를 올리고 캐시를 지우는 권한만 가진다
data "aws_iam_policy_document" "github_web_deploy_assume" {
  count = local.domain_based ? 1 : 0

  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]
    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["repo:${var.web_github_repository}:environment:demo"]
    }
  }
}

resource "aws_iam_role" "github_web_deploy" {
  count = local.domain_based ? 1 : 0

  name               = "${var.project}-github-web-deploy"
  assume_role_policy = data.aws_iam_policy_document.github_web_deploy_assume[0].json
}

data "aws_iam_policy_document" "github_web_deploy" {
  count = local.domain_based ? 1 : 0

  statement {
    actions   = ["s3:ListBucket"]
    resources = [aws_s3_bucket.web[0].arn]
  }
  statement {
    actions   = ["s3:PutObject", "s3:DeleteObject"]
    resources = ["${aws_s3_bucket.web[0].arn}/*"]
  }
  statement {
    actions   = ["cloudfront:CreateInvalidation", "cloudfront:GetInvalidation"]
    resources = [aws_cloudfront_distribution.web[0].arn]
  }
}

resource "aws_iam_role_policy" "github_web_deploy" {
  count = local.domain_based ? 1 : 0

  role   = aws_iam_role.github_web_deploy[0].id
  policy = data.aws_iam_policy_document.github_web_deploy[0].json
}
