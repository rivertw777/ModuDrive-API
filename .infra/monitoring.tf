locals {
  # 규칙은 .docker/observability/alert-rules.yaml과 같으며 안내 문구만 AWS용이다
  alert_rules = templatefile("${path.module}/monitoring/alert-rules.yaml", {
    project  = var.project
    services = keys(local.service_ports)
  })
}

# grafana.com에서 metrics, logs, traces, rules, alerts 쓰기 권한으로 만들고 첫 apply 전에 직접 넣는다
# aws ssm put-parameter --name /<project>/GRAFANA_CLOUD_TOKEN --type SecureString --value <token>
data "aws_ssm_parameter" "grafana_cloud_token" {
  name = "/${var.project}/GRAFANA_CLOUD_TOKEN"
}

# 조직의 홈 대시보드를 바꾸려면 Admin 권한이 필요하며 첫 apply 전에 직접 넣는다
# aws ssm put-parameter --name /<project>/GRAFANA_SETUP_TOKEN --type SecureString --value <glsa_…>
data "aws_ssm_parameter" "grafana_setup_token" {
  name = "/${var.project}/GRAFANA_SETUP_TOKEN"
}

data "aws_ssm_parameter" "discord_webhook" {
  for_each = aws_ssm_parameter.discord_webhook

  name = each.value.name
}

data "aws_ssm_parameter" "heartbeat_url" {
  name = aws_ssm_parameter.heartbeat_url.name
}

# AWS provider로는 올릴 수 없어 Mimir API를 쓰며, 네임스페이스를 통째로 바꿔 여기서 뺀 그룹은 지워진다
resource "terraform_data" "grafana_cloud_alerts" {
  triggers_replace = [
    local.alert_rules,
    local.grafana_cloud_alertmanager,
    sha256(data.aws_ssm_parameter.grafana_cloud_token.value),
  ]

  provisioner "local-exec" {
    interpreter = ["/bin/bash", "-c"]
    command     = <<-EOT
      set -euo pipefail
      rules="$PROMETHEUS_URL/api/prom/rules/alerts"
      curl -sS --fail-with-body -u "$PROMETHEUS_USER:$TOKEN" -X DELETE "$rules" || true
      for group in $${!RULE_GROUP_*}; do
        curl -sS --fail-with-body -u "$PROMETHEUS_USER:$TOKEN" -H 'Content-Type: application/yaml' \
          --data-binary "$${!group}" "$rules"
      done
      curl -sS --fail-with-body -u "$ALERTMANAGER_USER:$TOKEN" -H 'Content-Type: application/yaml' \
        --data-binary "$ALERTMANAGER_CONFIG" "$ALERTMANAGER_URL/api/v1/alerts"
    EOT
    environment = merge(
      {
        PROMETHEUS_URL      = var.grafana_cloud.prometheus_url
        PROMETHEUS_USER     = var.grafana_cloud.prometheus_user
        ALERTMANAGER_URL    = var.grafana_cloud.alertmanager_url
        ALERTMANAGER_USER   = var.grafana_cloud.alertmanager_user
        ALERTMANAGER_CONFIG = local.grafana_cloud_alertmanager
        TOKEN               = data.aws_ssm_parameter.grafana_cloud_token.value
      },
      { for i, g in yamldecode(local.alert_rules).groups : "RULE_GROUP_${i}" => yamlencode(g) },
    )
  }
}

# 폴더를 통째로 맞추므로 파일이 없어진 대시보드는 Grafana에서도 지워진다
locals {
  dashboards = { for f in fileset("${path.module}/../.docker/observability/grafana/dashboards", "*.json") :
  f => file("${path.module}/../.docker/observability/grafana/dashboards/${f}") }
}

resource "terraform_data" "grafana_cloud_dashboards" {
  triggers_replace = [
    local.dashboards,
    sha256(data.aws_ssm_parameter.grafana_setup_token.value),
  ]

  provisioner "local-exec" {
    interpreter = ["python3", "-c"]
    command     = <<-EOT
      import json, os, urllib.error, urllib.request

      def call(method, path, body=None):
          req = urllib.request.Request(os.environ["GRAFANA_URL"] + path, method=method,
              data=None if body is None else json.dumps(body).encode(),
              headers={"Authorization": "Bearer " + os.environ["TOKEN"], "Content-Type": "application/json"})
          with urllib.request.urlopen(req) as res:
              return json.load(res)

      try:
          call("POST", "/api/folders", {"uid": "modudrive", "title": "ModuDrive"})
      except urllib.error.HTTPError as e:
          if e.code not in (409, 412):  # 이미 있다
              raise
      uids = set()
      for name, text in os.environ.items():
          if name.startswith("DASHBOARD_"):
              dashboard = dict(json.loads(text), id=None)
              uids.add(dashboard["uid"])
              call("POST", "/api/dashboards/db", {"dashboard": dashboard, "folderUid": "modudrive", "overwrite": True})
      for hit in call("GET", "/api/search?type=dash-db&folderUIDs=modudrive"):
          if hit["uid"] not in uids:
              call("DELETE", "/api/dashboards/uid/" + hit["uid"])
      # PUT이 모든 설정을 덮어쓰므로 홈 대시보드와 시간대를 함께 보낸다
      call("PUT", "/api/org/preferences", {"homeDashboardUID": "modudrive-overview", "timezone": "Asia/Seoul"})
    EOT
    environment = merge(
      {
        GRAFANA_URL = var.grafana_cloud.grafana_url
        TOKEN       = data.aws_ssm_parameter.grafana_setup_token.value
      },
      { for f, text in local.dashboards : "DASHBOARD_${trimsuffix(f, ".json")}" => text },
    )
  }
}

locals {
  # 호스팅된 alertmanager는 파일을 읽지 못해 webhook URL을 본문에 넣으며, URL이 없는 채널은 service로 보낸다
  discord_webhook = { for k, p in data.aws_ssm_parameter.discord_webhook : k => p.value }
  heartbeat_url   = data.aws_ssm_parameter.heartbeat_url.value
  grafana_cloud_alertmanager = templatefile("${path.module}/monitoring/alertmanager-grafana-cloud.yaml", {
    heartbeat_url = startswith(local.heartbeat_url, "https://") ? local.heartbeat_url : null
    webhooks = {
      for c in ["messaging", "service", "infra"] : c => (
        startswith(local.discord_webhook["DISCORD_${upper(c)}_WEBHOOK_URL"], "https://")
        ? local.discord_webhook["DISCORD_${upper(c)}_WEBHOOK_URL"]
        : local.discord_webhook["DISCORD_SERVICE_WEBHOOK_URL"]
      )
    }
    discord_template = file("${path.module}/monitoring/discord.tmpl")
    night_stop       = var.night_stop
  })
}

# CloudWatch 알람과 Budgets는 AWS 관리형 키로 암호화한 토픽에 발행하지 못한다
resource "aws_sns_topic" "alerts" {
  name = "${var.project}-alerts"
}

resource "aws_sns_topic_policy" "alerts" {
  arn    = aws_sns_topic.alerts.arn
  policy = data.aws_iam_policy_document.alerts_topic.json
}

data "aws_iam_policy_document" "alerts_topic" {
  statement {
    actions   = ["sns:Publish", "sns:GetTopicAttributes"]
    resources = [aws_sns_topic.alerts.arn]
    principals {
      type        = "Service"
      identifiers = ["cloudwatch.amazonaws.com", "budgets.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [data.aws_caller_identity.current.account_id]
    }
  }
}

data "archive_file" "discord_forwarder" {
  type        = "zip"
  source_file = "${path.module}/monitoring/discord_forwarder.py"
  output_path = "${path.module}/.terraform/discord_forwarder.zip"
}

# NAT 장애도 알려야 하므로 NAT에 기대지 않도록 VPC 밖에 둔다
resource "aws_lambda_function" "discord_forwarder" {
  function_name    = "${var.project}-discord-forwarder"
  role             = aws_iam_role.discord_forwarder.arn
  runtime          = "python3.13"
  architectures    = ["arm64"]
  handler          = "discord_forwarder.handler"
  filename         = data.archive_file.discord_forwarder.output_path
  source_code_hash = data.archive_file.discord_forwarder.output_base64sha256
  timeout          = 15

  environment {
    variables = {
      MESSAGING_WEBHOOK_PARAM = aws_ssm_parameter.discord_webhook["DISCORD_MESSAGING_WEBHOOK_URL"].name
      SERVICE_WEBHOOK_PARAM   = aws_ssm_parameter.discord_webhook["DISCORD_SERVICE_WEBHOOK_URL"].name
      INFRA_WEBHOOK_PARAM     = aws_ssm_parameter.discord_webhook["DISCORD_INFRA_WEBHOOK_URL"].name
      ACCOUNT_WEBHOOK_PARAM   = aws_ssm_parameter.discord_webhook["DISCORD_ACCOUNT_WEBHOOK_URL"].name
    }
  }

  depends_on = [aws_cloudwatch_log_group.discord_forwarder]
}

resource "aws_cloudwatch_log_group" "discord_forwarder" {
  name              = "/aws/lambda/${var.project}-discord-forwarder"
  retention_in_days = 14
}

resource "aws_iam_role" "discord_forwarder" {
  name = "${var.project}-discord-forwarder"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Action    = "sts:AssumeRole"
      Principal = { Service = "lambda.amazonaws.com" }
    }]
  })
}

data "aws_iam_policy_document" "discord_forwarder" {
  statement {
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.discord_forwarder.arn}:*"]
  }
  statement {
    actions   = ["ssm:GetParameter"]
    resources = [for p in aws_ssm_parameter.discord_webhook : p.arn]
  }
}

resource "aws_iam_role_policy" "discord_forwarder" {
  role   = aws_iam_role.discord_forwarder.id
  policy = data.aws_iam_policy_document.discord_forwarder.json
}

resource "aws_lambda_permission" "discord_forwarder" {
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.discord_forwarder.function_name
  principal     = "sns.amazonaws.com"
  source_arn    = aws_sns_topic.alerts.arn
}

resource "aws_sns_topic_subscription" "discord_forwarder" {
  topic_arn = aws_sns_topic.alerts.arn
  protocol  = "lambda"
  endpoint  = aws_lambda_function.discord_forwarder.arn
}

# 저장소와 Actions 로그가 공개라 주소를 SSM에 두며, 첫 apply 전에 직접 넣는다("none"이면 메일을 보내지 않는다)
# aws ssm put-parameter --name /<project>/ALERT_EMAIL --type SecureString --value <address>
data "aws_ssm_parameter" "alert_email" {
  name = "/${var.project}/ALERT_EMAIL"
}

locals {
  alert_email = strcontains(data.aws_ssm_parameter.alert_email.value, "@") ? data.aws_ssm_parameter.alert_email.value : null
  # count에는 민감한 값을 쓸 수 없어 주소가 있는지만 꺼낸다
  alert_mail = nonsensitive(local.alert_email != null)
}

# forwarder가 실패했다는 알림은 forwarder로 보낼 수 없어 메일로만 보낸다
resource "aws_sns_topic" "forwarder_failures" {
  count = local.alert_mail ? 1 : 0

  name = "${var.project}-forwarder-failures"
}

resource "aws_sns_topic_subscription" "forwarder_failures" {
  count = local.alert_mail ? 1 : 0

  topic_arn = aws_sns_topic.forwarder_failures[0].arn
  protocol  = "email"
  endpoint  = local.alert_email
}

resource "aws_cloudwatch_metric_alarm" "discord_forwarder_errors" {
  count = local.alert_mail ? 1 : 0

  alarm_name          = "discord-forwarder-errors"
  alarm_description   = "Discord 전달 실패: discord-forwarder Lambda가 실패해 CloudWatch 경보·예산 알림이 Discord에 안 감 — 로그 확인 (aws logs tail /aws/lambda/${var.project}-discord-forwarder --since 1h), 웹후크가 폐기됐으면 SSM 값 교체"
  namespace           = "AWS/Lambda"
  metric_name         = "Errors"
  dimensions          = { FunctionName = aws_lambda_function.discord_forwarder.function_name }
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 0
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.forwarder_failures[0].arn]
  ok_actions          = [aws_sns_topic.forwarder_failures[0].arn]
}

# 알람 이름은 SNS 제목이 되므로 ASCII로 쓰며, Discord에는 description의 "제목: 내용"이 나온다
locals {
  alarm_actions = [aws_sns_topic.alerts.arn]
}

# 소비자가 느리거나 멈추면 메시지가 실패하지 않아 DLQ 알림이 울리지 않는다
resource "aws_cloudwatch_metric_alarm" "queue_age" {
  for_each = local.queues

  alarm_name          = "queue-age-${each.key}"
  alarm_description   = "큐 처리 지연: ${each.key}의 가장 오래된 메시지가 5분 넘게 대기 중 — 소비하는 서비스의 상태와 로그 확인 (aws logs tail /ecs/${var.project}/<서비스> --since 15m)"
  namespace           = "AWS/SQS"
  metric_name         = "ApproximateAgeOfOldestMessage"
  dimensions          = { QueueName = each.key }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 2
  threshold           = 300
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# gateway가 죽으면 ALB가 직접 5xx를 답해 앱의 5xx 규칙에는 잡히지 않는다
resource "aws_cloudwatch_metric_alarm" "alb_5xx" {
  alarm_name          = "alb-5xx"
  alarm_description   = "ALB 5xx: ALB가 5분에 5xx를 10건 넘게 직접 응답 — gateway 태스크 상태 확인"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HTTPCode_ELB_5XX_Count"
  dimensions          = { LoadBalancer = aws_lb.main.arn_suffix }
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 10
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

resource "aws_cloudwatch_metric_alarm" "gateway_unhealthy" {
  alarm_name          = "gateway-unhealthy"
  alarm_description   = "gateway 정상 태스크 없음: ALB 헬스 체크를 통과한 gateway 태스크가 0개 — 서비스 전체가 응답하지 않는다"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HealthyHostCount"
  dimensions          = { LoadBalancer = aws_lb.main.arn_suffix, TargetGroup = aws_lb_target_group.gateway.arn_suffix }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 1
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "breaching"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# EC2가 스스로 복구하므로 멈췄다는 사실만 알린다
resource "aws_cloudwatch_metric_alarm" "nat_instance" {
  alarm_name          = "nat-instance-status"
  alarm_description   = "NAT 인스턴스 상태 검사 실패: 바깥으로 나가는 통신(SQS·SES·이미지 받기)이 멈춤 — EC2 자동 복구를 기다리거나 인스턴스 재시작"
  namespace           = "AWS/EC2"
  metric_name         = "StatusCheckFailed"
  dimensions          = { InstanceId = aws_instance.nat.id }
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 0
  comparison_operator = "GreaterThanThreshold"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# JVM 기동 때 CPU가 잠깐 100%를 넘으므로 15분을 기다린다
# 메모리는 한도를 넘으면 느려지지 않고 바로 종료되므로 5분 최댓값 한 번에 알린다
resource "aws_cloudwatch_metric_alarm" "service_cpu" {
  for_each = local.service_ports

  alarm_name          = "service-cpu-${each.key}"
  alarm_description   = "서비스 CPU 높음: ${each.key}-service CPU가 15분째 80% 넘음 — 요청량과 느린 trace 확인, 계속되면 services.${each.key}.cpu 상향"
  namespace           = "AWS/ECS"
  metric_name         = "CPUUtilization"
  dimensions          = { ClusterName = aws_ecs_cluster.main.name, ServiceName = aws_ecs_service.service[each.key].name }
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 3
  threshold           = 80
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

resource "aws_cloudwatch_metric_alarm" "service_memory" {
  for_each = local.service_ports

  alarm_name          = "service-memory-${each.key}"
  alarm_description   = "서비스 메모리 높음: ${each.key}-service 메모리가 90% 넘음, 넘치면 태스크가 OOM으로 재시작 — 그 시각 요청(zip·다운로드 등) 확인, 계속되면 services.${each.key}.memory 상향"
  namespace           = "AWS/ECS"
  metric_name         = "MemoryUtilization"
  dimensions          = { ClusterName = aws_ecs_cluster.main.name, ServiceName = aws_ecs_service.service[each.key].name }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 90
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# unlimited 모드라서 크레딧이 떨어지면 느려지는 대신 추가 요금이 나간다
resource "aws_cloudwatch_metric_alarm" "db_cpu_credit" {
  for_each = { for k, v in aws_db_instance.postgres : k => v if startswith(v.instance_class, "db.t") }

  alarm_name          = "db-cpu-credit-${each.key}"
  alarm_description   = "DB CPU 크레딧 부족: ${each.value.identifier} 크레딧이 30 아래, 바닥나면 넘게 쓴 CPU만큼 추가 요금(무제한 모드) — CPU를 쓰는 쿼리 확인, 계속되면 instance_class 상향"
  namespace           = "AWS/RDS"
  metric_name         = "CPUCreditBalance"
  dimensions          = { DBInstanceIdentifier = each.value.identifier }
  statistic           = "Minimum"
  period              = 300
  evaluation_periods  = 2
  threshold           = 30
  comparison_operator = "LessThanThreshold"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# 약 64MB 아래면 Postgres가 스왑하며, 커넥션마다 프로세스가 하나씩 뜬다(db_pool_size)
resource "aws_cloudwatch_metric_alarm" "db_memory" {
  for_each = aws_db_instance.postgres

  alarm_name          = "db-memory-${each.key}"
  alarm_description   = "DB 메모리 부족: ${each.value.identifier} 남은 메모리가 10분째 64MB 아래, 스왑으로 느려짐 — DB 연결 수 확인, db_pool_size를 줄이거나 instance_class 상향"
  namespace           = "AWS/RDS"
  metric_name         = "FreeableMemory"
  dimensions          = { DBInstanceIdentifier = each.value.identifier }
  statistic           = "Minimum"
  period              = 300
  evaluation_periods  = 2
  threshold           = 64 * 1024 * 1024
  comparison_operator = "LessThanThreshold"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# noeviction이라 꽉 차면 쓰기가 실패해 로그인, 업로드, 다운로드 한도까지 실패한다
resource "aws_cloudwatch_metric_alarm" "redis_memory" {
  for_each = aws_elasticache_replication_group.redis

  alarm_name          = "redis-memory-${each.key}"
  alarm_description   = "Redis 메모리 높음: ${each.value.id} 사용량이 80% 넘음, 가득 차면 쓰기(로그인·업로드)가 실패 — 큰 키나 남은 업로드 블록 확인, 계속되면 node_type 상향"
  namespace           = "AWS/ElastiCache"
  metric_name         = "DatabaseMemoryUsagePercentage"
  dimensions          = { CacheClusterId = sort(tolist(each.value.member_clusters))[0] }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 80
  comparison_operator = "GreaterThanThreshold"
  alarm_actions       = local.alarm_actions
  ok_actions          = local.alarm_actions
}

# 위 알람은 내부에서만 보므로 DNS와 인증서 장애는 외부에서 확인한다
# Route 53은 상태를 us-east-1에만 발행해 토픽을 하나 더 둔다
resource "aws_route53_health_check" "api" {
  count = local.domain_based ? 1 : 0

  fqdn              = "api.${var.domain_name}"
  type              = "HTTPS"
  port              = 443
  resource_path     = "/readyz"
  request_interval  = 30
  failure_threshold = 3

  tags = { Name = "${var.project}-api" }
}

resource "aws_sns_topic" "alerts_us_east_1" {
  count    = local.domain_based ? 1 : 0
  provider = aws.us_east_1

  name = "${var.project}-alerts"
}

resource "aws_sns_topic_subscription" "discord_forwarder_us_east_1" {
  count    = local.domain_based ? 1 : 0
  provider = aws.us_east_1

  topic_arn = aws_sns_topic.alerts_us_east_1[0].arn
  protocol  = "lambda"
  endpoint  = aws_lambda_function.discord_forwarder.arn
}

resource "aws_lambda_permission" "discord_forwarder_us_east_1" {
  count = local.domain_based ? 1 : 0

  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.discord_forwarder.function_name
  principal     = "sns.amazonaws.com"
  source_arn    = aws_sns_topic.alerts_us_east_1[0].arn
}

resource "aws_cloudwatch_metric_alarm" "api_unreachable" {
  count    = local.domain_based ? 1 : 0
  provider = aws.us_east_1

  alarm_name          = "api-unreachable"
  alarm_description   = "외부 접속 실패: 바깥에서 https://api.${var.domain_name}/readyz 확인이 2분째 실패, 사용자가 서비스에 못 들어옴 — DNS·인증서·ALB·gateway 순서로 확인 (curl -sv https://api.${var.domain_name}/readyz)"
  namespace           = "AWS/Route53"
  metric_name         = "HealthCheckStatus"
  dimensions          = { HealthCheckId = aws_route53_health_check.api[0].id }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 2
  threshold           = 1
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "breaching"
  alarm_actions       = [aws_sns_topic.alerts_us_east_1[0].arn]
  ok_actions          = [aws_sns_topic.alerts_us_east_1[0].arn]
}

resource "aws_budgets_budget" "monthly" {
  name         = "${var.project}-monthly"
  budget_type  = "COST"
  limit_amount = tostring(var.monthly_budget_usd)
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  # 무료 플랜은 크레딧으로 청구액이 0이 되고 크레딧을 다 쓰면 계정이 닫히므로 크레딧 적용 전 사용량을 본다
  cost_types {
    include_credit = false
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 80
    threshold_type             = "PERCENTAGE"
    notification_type          = "ACTUAL"
    subscriber_sns_topic_arns  = [aws_sns_topic.alerts.arn]
    subscriber_email_addresses = local.alert_mail ? [local.alert_email] : []
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 100
    threshold_type             = "PERCENTAGE"
    notification_type          = "FORECASTED"
    subscriber_sns_topic_arns  = [aws_sns_topic.alerts.arn]
    subscriber_email_addresses = local.alert_mail ? [local.alert_email] : []
  }

  depends_on = [aws_sns_topic_policy.alerts]
}

# tail sampling은 한 trace의 span이 모두 한 프로세스에 모여야 하므로 태스크를 하나만 둔다
resource "aws_cloudwatch_log_group" "otel_collector" {
  name              = "/ecs/${var.project}/otel-collector"
  retention_in_days = 14
}

resource "aws_iam_role" "otel_collector" {
  name               = "${var.project}-otel-collector-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

data "aws_iam_policy_document" "otel_collector" {
  # List와 Describe는 리소스 단위 권한을 지원하지 않는다
  statement {
    actions = [
      "ecs:ListTasks", "ecs:ListServices", "ecs:DescribeTasks", "ecs:DescribeServices",
      "ecs:DescribeTaskDefinition", "ecs:DescribeContainerInstances", "ec2:DescribeInstances",
    ]
    resources = ["*"]
  }
}

resource "aws_iam_role_policy" "otel_collector" {
  role   = aws_iam_role.otel_collector.id
  policy = data.aws_iam_policy_document.otel_collector.json
}

resource "aws_ecs_task_definition" "otel_collector" {
  family                   = "${var.project}-otel-collector"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.otel_collector.cpu
  memory                   = var.otel_collector.memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.otel_collector.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "ARM64"
  }

  # ecs_observer가 대상 목록을 여기에 쓴다(otel-collector.yaml)
  volume {
    name = "tmp"
  }

  container_definitions = jsonencode([{
    name      = "otel-collector"
    essential = true

    # 셸이 없는 이미지라 컨테이너 헬스 체크를 둘 수 없고, 배포 서킷 브레이커가 기동 실패를 잡는다
    image       = "otel/opentelemetry-collector-contrib:0.159.0"
    command     = ["--config=env:OTEL_CONFIG"]
    environment = [{ name = "OTEL_CONFIG", value = local.otel_collector_config }]
    secrets     = [{ name = "GRAFANA_CLOUD_TOKEN", valueFrom = data.aws_ssm_parameter.grafana_cloud_token.arn }]

    # Fargate가 볼륨을 root 소유 0755로 마운트해 이미지의 기본 사용자로는 쓰지 못한다
    # 대신 capability를 모두 빼고 루트 파일시스템을 읽기 전용으로 둔다
    user                   = "0"
    readonlyRootFilesystem = true
    mountPoints            = [{ sourceVolume = "tmp", containerPath = "/tmp", readOnly = false }]
    linuxParameters = {
      capabilities = { drop = ["ALL"] }
    }

    portMappings = [{ name = "otlp", containerPort = 4318, protocol = "tcp", appProtocol = "http" }]

    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.otel_collector.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "ecs"
      }
    }
  }])
}

locals {
  otel_collector_config = templatefile("${path.module}/monitoring/otel-collector.yaml", {
    region          = var.region
    cluster         = aws_ecs_cluster.main.name
    scrape_interval = var.otel_collector.scrape_interval
    grafana_cloud   = var.grafana_cloud
  })
}

resource "aws_ecs_service" "otel_collector" {
  name            = "otel-collector"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.otel_collector.arn
  desired_count   = 1

  capacity_provider_strategy {
    capacity_provider = var.fargate_spot ? "FARGATE_SPOT" : "FARGATE"
    weight            = 1
  }

  network_configuration {
    subnets          = local.task_subnets
    security_groups  = [aws_security_group.otel_collector.id]
    assign_public_ip = local.task_assign_public_ip
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  # night_stop.tf가 개수를 바꾼다
  lifecycle {
    ignore_changes = [desired_count]
  }

  # 서비스의 기본 OTLP 주소가 compose와 같은 otel-collector:4318이다(application-observability.yml)
  service_connect_configuration {
    enabled   = true
    namespace = aws_service_discovery_http_namespace.main.arn

    service {
      port_name      = "otlp"
      discovery_name = "otel-collector"
      client_alias {
        dns_name = "otel-collector"
        port     = 4318
      }
    }
  }

  depends_on = [aws_route.private_nat_instance]
}

# description을 바꾸면 그룹이 교체되는데 실행 중인 collector가 이전 그룹을 잡고 있어 새 그룹을 먼저 만든다
resource "aws_security_group" "otel_collector" {
  name_prefix = "${var.project}-otel-collector-"
  description = "Central OTel collector"
  vpc_id      = module.vpc.vpc_id

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "otel_collector" {
  for_each = aws_security_group.service

  security_group_id            = aws_security_group.otel_collector.id
  referenced_security_group_id = each.value.id
  ip_protocol                  = "tcp"
  from_port                    = 4318
  to_port                      = 4318
}

resource "aws_vpc_security_group_ingress_rule" "otel_collector_scrape" {
  for_each = aws_security_group.service

  security_group_id            = each.value.id
  referenced_security_group_id = aws_security_group.otel_collector.id
  ip_protocol                  = "tcp"
  from_port                    = 9464
  to_port                      = 9464
}
