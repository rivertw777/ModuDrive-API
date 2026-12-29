# SSM SecureString은 Secrets Manager와 달리 무료다
locals {
  db_logins = {
    member       = "MEMBER_DB_PASSWORD"
    file         = "FILE_DB_PASSWORD"
    notification = "NOTIFICATION_DB_PASSWORD"
    auth         = "AUTH_DB_PASSWORD"
  }
}

resource "random_password" "db" {
  for_each = local.db_logins

  length  = 32
  special = false
}

resource "aws_ssm_parameter" "db_password" {
  for_each = local.db_logins

  name  = "/${var.project}/${each.value}"
  type  = "SecureString"
  value = random_password.db[each.key].result
}

# ElastiCache AUTH 토큰은 16~128자이며 @, ", /, 공백을 쓸 수 없다
resource "random_password" "redis" {
  for_each = var.redis_clusters

  length  = 64
  special = false
}

moved {
  from = random_password.redis
  to   = random_password.redis["auth"]
}

# auth는 처음 만든 파라미터 이름을 유지한다
resource "aws_ssm_parameter" "redis_password" {
  for_each = var.redis_clusters

  name  = each.key == "auth" ? "/${var.project}/REDIS_PASSWORD" : "/${var.project}/REDIS_PASSWORD_${upper(each.key)}"
  type  = "SecureString"
  value = random_password.redis[each.key].result
}

moved {
  from = aws_ssm_parameter.redis_password
  to   = aws_ssm_parameter.redis_password["auth"]
}

# webhook은 Discord에서 만들어 값을 한 번 직접 넣는다(aws ssm put-parameter --overwrite)
resource "aws_ssm_parameter" "discord_webhook" {
  for_each = toset([for c in ["MESSAGING", "SERVICE", "INFRA", "ACCOUNT"] : "DISCORD_${c}_WEBHOOK_URL"])

  name  = "/${var.project}/${each.key}"
  type  = "SecureString"
  value = "set-by-hand"

  lifecycle {
    ignore_changes = [value]
  }
}

# ping URL은 healthchecks.io에서 만들어 직접 넣으며, ping이 끊기면 그쪽에서 알린다
resource "aws_ssm_parameter" "heartbeat_url" {
  name  = "/${var.project}/HEARTBEAT_URL"
  type  = "SecureString"
  value = "set-by-hand"

  lifecycle {
    ignore_changes = [value]
  }
}
