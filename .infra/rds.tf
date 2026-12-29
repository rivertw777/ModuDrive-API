# PostgreSQL on RDS, one instance for all four services (var.db_instances).
# Each service gets its own database and login, made by .docker/postgres/postgres_init.sh (ecs.tf).

# The stack's first, shared instance is the one that holds file_db: kept, not destroyed and made again.
moved {
  from = aws_db_instance.postgres
  to   = aws_db_instance.postgres["file"]
}

resource "aws_db_instance" "postgres" {
  for_each = var.db_instances

  # "file" keeps the stack's first identifier, because changing it would replace the instance.
  identifier     = each.key == "file" ? var.project : "${var.project}-${each.key}"
  engine         = "postgres"
  engine_version = "18"
  instance_class = each.value.instance_class

  allocated_storage     = 20
  max_allocated_storage = 200
  storage_type          = "gp3"
  storage_encrypted     = true

  # postgres_init.sh connects as this admin. RDS keeps its password in Secrets Manager and rotates it.
  username                    = "modudrive"
  manage_master_user_password = true

  db_subnet_group_name   = module.vpc.database_subnet_group_name
  vpc_security_group_ids = [aws_security_group.postgres[each.key].id]
  publicly_accessible    = false

  # A standby in another AZ at two nodes.
  multi_az = each.value.nodes > 1

  parameter_group_name            = aws_db_parameter_group.postgres.name
  enabled_cloudwatch_logs_exports = ["postgresql"]

  backup_retention_period    = var.db_backup_retention_days
  backup_window              = "14:00-14:30"         # 23:00 KST, before night_stop stops it
  maintenance_window         = "mon:13:00-mon:13:30" # 22:00 KST
  auto_minor_version_upgrade = true
  deletion_protection        = var.deletion_protection
  skip_final_snapshot        = !var.deletion_protection
  final_snapshot_identifier  = var.deletion_protection ? "${var.project}-${each.key}-final" : null

  depends_on = [aws_cloudwatch_log_group.postgres]
}

# Statements past 500ms are logged with their plan but without parameter values (file names are user data),
# and lock waits past 1s with the PID holding the lock.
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
  # RDS's default list plus auto_explain. Static: takes effect on the next reboot.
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
  # Sessions that don't set their own zone (psql, consoles) show times in KST, as the services do.
  # pgjdbc already opens app sessions in the JVM's Asia/Seoul.
  parameter {
    name  = "timezone"
    value = "Asia/Seoul"
  }
}

# Declared here because the log group RDS makes on its own keeps logs forever.
resource "aws_cloudwatch_log_group" "postgres" {
  for_each = var.db_instances

  name              = "/aws/rds/instance/${each.key == "file" ? var.project : "${var.project}-${each.key}"}/postgresql"
  retention_in_days = 14
}

locals {
  # Where each instance answers, and its admin login.
  db_address           = { for name, i in aws_db_instance.postgres : name => i.address }
  db_master_secret_arn = { for name, i in aws_db_instance.postgres : name => i.master_user_secret[0].secret_arn }
  db_master_username   = "modudrive"

  # The instance each service's database lives on.
  db_instance_of = merge([
    for name, instance in var.db_instances : { for client in instance.clients : client => name }
  ]...)
}
