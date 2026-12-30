# 이미 있는 인스턴스를 지우고 다시 만들지 않도록 새 키로 옮긴다
moved {
  from = aws_db_instance.postgres
  to   = aws_db_instance.postgres["file"]
}

resource "aws_db_instance" "postgres" {
  for_each = var.db_instances

  # 식별자를 바꾸면 인스턴스가 교체되므로 처음 이름을 유지한다
  identifier     = each.key == "file" ? var.project : "${var.project}-${each.key}"
  engine         = "postgres"
  engine_version = "18"
  instance_class = each.value.instance_class

  allocated_storage     = 20
  max_allocated_storage = 200
  storage_type          = "gp3"
  storage_encrypted     = true

  # postgres_init.sh가 이 관리자로 접속하며, 비밀번호는 RDS가 Secrets Manager에 두고 교체한다
  username                    = "modudrive"
  manage_master_user_password = true

  db_subnet_group_name   = module.vpc.database_subnet_group_name
  vpc_security_group_ids = [aws_security_group.postgres[each.key].id]
  publicly_accessible    = false

  multi_az = each.value.nodes > 1

  parameter_group_name            = aws_db_parameter_group.postgres.name
  enabled_cloudwatch_logs_exports = ["postgresql"]

  backup_retention_period    = var.db_backup_retention_days
  backup_window              = "14:00-14:30"         # 23:00 KST이며 night_stop이 정지하기 전이다
  maintenance_window         = "mon:13:00-mon:13:30" # 22:00 KST다
  auto_minor_version_upgrade = true
  deletion_protection        = var.deletion_protection
  skip_final_snapshot        = !var.deletion_protection
  final_snapshot_identifier  = var.deletion_protection ? "${var.project}-${each.key}-final" : null

  depends_on = [aws_cloudwatch_log_group.postgres]
}

# 파일 이름은 사용자 데이터라서 느린 쿼리 로그에 파라미터 값을 남기지 않는다
resource "aws_db_parameter_group" "postgres" {
  name   = "${var.project}-postgres18"
  family = "postgres18"

  parameter {
    name  = "log_min_duration_statement"
    value = "500"
  }
  parameter {
    name  = "log_parameter_max_length"
    value = "0"
  }
  parameter {
    name  = "log_lock_waits"
    value = "1"
  }
  # RDS 기본 목록에 auto_explain을 더한 값이며 재부팅해야 적용된다
  parameter {
    name         = "shared_preload_libraries"
    value        = "pg_stat_statements,pg_tle,auto_explain"
    apply_method = "pending-reboot"
  }
  parameter {
    name  = "auto_explain.log_min_duration"
    value = "500"
  }
  parameter {
    name  = "auto_explain.log_parameter_max_length"
    value = "0"
  }
  # 시간대를 정하지 않는 세션(psql, 콘솔)도 서비스처럼 KST로 보이게 한다
  parameter {
    name  = "timezone"
    value = "Asia/Seoul"
  }
}

# RDS가 직접 만든 로그 그룹은 로그를 영원히 보관하므로 미리 만든다
resource "aws_cloudwatch_log_group" "postgres" {
  for_each = var.db_instances

  name              = "/aws/rds/instance/${each.key == "file" ? var.project : "${var.project}-${each.key}"}/postgresql"
  retention_in_days = 14
}

locals {
  db_address           = { for name, i in aws_db_instance.postgres : name => i.address }
  db_master_secret_arn = { for name, i in aws_db_instance.postgres : name => i.master_user_secret[0].secret_arn }
  db_master_username   = "modudrive"

  db_instance_of = merge([
    for name, instance in var.db_instances : { for client in instance.clients : client => name }
  ]...)
}
