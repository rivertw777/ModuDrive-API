# /internal/**에는 인증이 없어 실제 호출자에게만 연다
# Feign이나 WebClient 호출을 추가하면 호출자를 여기에 넣어야 하며, 빠지면 AWS에서만 시간 초과가 난다
locals {
  service_ports = {
    gateway      = 10001
    member       = 10010
    auth         = 10011
    file         = 10012
    storage      = 10013
    mail         = 10014
    notification = 10015
  }

  # mail은 SQS만 쓰고 HTTP API가 없어 비운다
  service_callers = {
    gateway      = ["alb"]
    auth         = ["gateway"]                 # 라우트, 세션 확인(AuthClient)
    member       = ["gateway", "auth", "file"] # 라우트, 로그인 확인, 공유 대상 조회
    file         = ["gateway", "storage"]      # 라우트, 버전, zip 항목, 커밋된 블록
    storage      = ["gateway", "file"]         # 라우트, 커밋할 때 업로드된 블록 조회
    notification = ["gateway"]                 # 라우트
    mail         = []
  }

  service_ingress = merge([
    for service, callers in local.service_callers : {
      for caller in callers : "${caller}-to-${service}" => { service = service, caller = caller }
    }
  ]...)

}

resource "aws_security_group" "alb" {
  name        = "${var.project}-alb"
  description = "Public entry point"
  vpc_id      = module.vpc.vpc_id
}

# 도메인이 있으면 80은 443으로 넘기기만 한다(alb.tf)
resource "aws_vpc_security_group_ingress_rule" "alb_public" {
  for_each = toset(["80", "443"])

  security_group_id = aws_security_group.alb.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = tonumber(each.key)
  to_port           = tonumber(each.key)
}

resource "aws_security_group" "service" {
  for_each = local.service_ports

  name        = "${var.project}-${each.key}"
  description = "${each.key}-service tasks"
  vpc_id      = module.vpc.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "service" {
  for_each = local.service_ingress

  security_group_id = aws_security_group.service[each.value.service].id
  referenced_security_group_id = (
    each.value.caller == "alb" ? aws_security_group.alb.id : aws_security_group.service[each.value.caller].id
  )
  ip_protocol = "tcp"
  from_port   = local.service_ports[each.value.service]
  to_port     = local.service_ports[each.value.service]
}

resource "aws_vpc_security_group_ingress_rule" "alb_to_gateway_health" {
  security_group_id            = aws_security_group.service["gateway"].id
  referenced_security_group_id = aws_security_group.alb.id
  ip_protocol                  = "tcp"
  from_port                    = 9464
  to_port                      = 9464
}

resource "aws_security_group" "db_init" {
  name        = "${var.project}-db-init"
  description = "One-off database setup task"
  vpc_id      = module.vpc.vpc_id
}

# 서비스가 다른 서비스의 인스턴스에 접속하지 못하도록 인스턴스마다 따로 둔다
resource "aws_security_group" "postgres" {
  for_each = var.db_instances

  name        = each.key == "file" ? "${var.project}-postgres" : "${var.project}-postgres-${each.key}"
  description = "RDS PostgreSQL (${join(", ", each.value.clients)})"
  vpc_id      = module.vpc.vpc_id
}

moved {
  from = aws_security_group.postgres
  to   = aws_security_group.postgres["file"]
}

# 접속이 끊기지 않도록 기존 규칙을 새 키로 옮긴다
moved {
  from = aws_vpc_security_group_ingress_rule.postgres["member"]
  to   = aws_vpc_security_group_ingress_rule.postgres["file/member"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.postgres["file"]
  to   = aws_vpc_security_group_ingress_rule.postgres["file/file"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.postgres["notification"]
  to   = aws_vpc_security_group_ingress_rule.postgres["file/notification"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.postgres["auth"]
  to   = aws_vpc_security_group_ingress_rule.postgres["file/auth"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.postgres["db-init"]
  to   = aws_vpc_security_group_ingress_rule.postgres["file/db-init"]
}

resource "aws_vpc_security_group_ingress_rule" "postgres" {
  for_each = merge([
    for instance, cfg in var.db_instances : merge(
      { for client in cfg.clients : "${instance}/${client}" => { instance = instance, source = aws_security_group.service[client].id } },
      { "${instance}/db-init" = { instance = instance, source = aws_security_group.db_init.id } },
    )
  ]...)

  security_group_id            = aws_security_group.postgres[each.value.instance].id
  referenced_security_group_id = each.value.source
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

# 서비스가 다른 용도의 클러스터에 접속하지 못하도록 클러스터마다 따로 둔다
resource "aws_security_group" "redis" {
  for_each = var.redis_clusters

  name        = each.key == "auth" ? "${var.project}-redis" : "${var.project}-redis-${each.key}"
  description = "ElastiCache Valkey (${join(", ", each.value.clients)})"
  vpc_id      = module.vpc.vpc_id
}

moved {
  from = aws_security_group.redis
  to   = aws_security_group.redis["auth"]
}

# 접속이 끊기지 않도록 기존 규칙을 새 키로 옮긴다
moved {
  from = aws_vpc_security_group_ingress_rule.redis["auth"]
  to   = aws_vpc_security_group_ingress_rule.redis["auth/auth"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.redis["member"]
  to   = aws_vpc_security_group_ingress_rule.redis["auth/member"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.redis["mail"]
  to   = aws_vpc_security_group_ingress_rule.redis["auth/mail"]
}

moved {
  from = aws_vpc_security_group_ingress_rule.redis["storage"]
  to   = aws_vpc_security_group_ingress_rule.redis["storage/storage"]
}

resource "aws_vpc_security_group_ingress_rule" "redis" {
  for_each = merge([
    for cluster, cfg in var.redis_clusters : {
      for client in cfg.clients : "${cluster}/${client}" => { cluster = cluster, client = client }
    }
  ]...)

  security_group_id            = aws_security_group.redis[each.value.cluster].id
  referenced_security_group_id = aws_security_group.service[each.value.client].id
  ip_protocol                  = "tcp"
  from_port                    = 6379
  to_port                      = 6379
}

# 격리는 인바운드 규칙이 맡으므로 아웃바운드는 모두 연다
resource "aws_vpc_security_group_egress_rule" "all" {
  for_each = merge(
    { for name, sg in aws_security_group.service : name => sg.id },
    { alb = aws_security_group.alb.id, db-init = aws_security_group.db_init.id, otel-collector = aws_security_group.otel_collector.id },
  )

  security_group_id = each.value
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}
