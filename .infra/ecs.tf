# Service Connect 이름과 포트를 compose와 같게 둬 clients.<service>.url을 바꾸지 않는다
locals {
  db_names     = { member = "member_db", file = "file_db", notification = "notification_db", auth = "auth_db" }
  sqs_clients  = ["member", "auth", "file", "storage", "mail", "notification"]
  domain_based = var.domain_name != null

  service_connect_servers = ["member", "auth", "file", "storage", "notification"]

  env = {
    for name, port in local.service_ports : name => merge(
      {
        SERVER_PORT = tostring(port)
        # dev 프로필은 테스트 사용자를 넣고 Swagger를 연다
        SPRING_PROFILES_ACTIVE = "demo"
        # SpringDoc은 끄지 않으면 모든 프로필에서 API 문서를 연다
        SPRINGDOC_API_DOCS_ENABLED   = "false"
        SPRINGDOC_SWAGGER_UI_ENABLED = "false"
        # 1GB 태스크에서 힙이 75%까지 차면 힙 밖 메모리와 합쳐 메모리 알림 기준(90%)에 닿으므로 70으로 둔다
        JAVA_TOOL_OPTIONS = "-XX:MaxRAMPercentage=70"
      },
      contains(keys(local.db_names), name) ? {
        SPRING_DATASOURCE_URL      = "jdbc:postgresql://${local.db_address[local.db_instance_of[name]]}:5432/${local.db_names[name]}?sslmode=require"
        SPRING_DATASOURCE_USERNAME = "${name}_service"
      } : {},
      contains(keys(local.db_names), name) && var.db_pool_size != null ? {
        SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE = tostring(var.db_pool_size)
      } : {},
      contains(local.redis_clients, name) ? {
        REDIS_HOST        = local.redis_host[name]
        REDIS_PORT        = "6379"
        REDIS_SSL_ENABLED = "true"
      } : {},
      # endpoint와 키를 비워 두면 SDK가 태스크 역할을 쓴다
      contains(local.sqs_clients, name) ? { SPRING_CLOUD_AWS_REGION_STATIC = var.region } : {},
      lookup({
        gateway = { CLIENT_URL = local.client_url }
        file    = { MODUDRIVE_FILE_DEFAULT_QUOTA_BYTES = "21474836480" }
        storage = {
          STORAGE_S3_BUCKET  = aws_s3_bucket.storage.bucket
          STORAGE_S3_REGION  = var.region
          STORAGE_BLOCK_SIZE = "4194304"
        }
        mail = { CLIENT_URL = local.client_url, MAIL_FROM = local.mail_from }
      }, name, {}),
    )
  }

  # 태스크 정의에 값이 남지 않도록 시작할 때 SSM에서 읽는다
  secrets = {
    for name, port in local.service_ports : name => merge(
      contains(keys(local.db_names), name) ? { SPRING_DATASOURCE_PASSWORD = aws_ssm_parameter.db_password[name].arn } : {},
      contains(local.redis_clients, name) ? { REDIS_PASSWORD = aws_ssm_parameter.redis_password[local.redis_cluster_of[name]].arn } : {},
    )
  }

  # 도메인이 없을 때 쓰는 자리 표시 값이며 어차피 HTTPS가 없어 로그인할 수 없다
  client_url = local.domain_based ? "https://app.${var.domain_name}" : "https://app.example.com"
  mail_from  = local.domain_based ? "noreply@${var.domain_name}" : "noreply@example.com"
}

resource "aws_ecs_cluster" "main" {
  name = var.project

  setting {
    name  = "containerInsights"
    value = "disabled"
  }
}

resource "aws_ecs_cluster_capacity_providers" "main" {
  cluster_name       = aws_ecs_cluster.main.name
  capacity_providers = ["FARGATE", "FARGATE_SPOT"]
}

resource "aws_service_discovery_http_namespace" "main" {
  name = var.project
}

resource "aws_cloudwatch_log_group" "service" {
  for_each = local.service_ports

  name = "/ecs/${var.project}/${each.key}-service"
  # 이 규모에서는 로그가 모니터링 비용의 대부분이라 짧게 둔다
  retention_in_days = 14
}

resource "aws_ecs_task_definition" "service" {
  for_each = local.service_ports

  family                   = "${var.project}-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.services[each.key].cpu
  memory                   = var.services[each.key].memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.task[each.key].arn

  # X86_64는 기본값이라 생략해야 한 서비스를 ARM으로 옮길 때 나머지가 다시 등록되지 않는다
  dynamic "runtime_platform" {
    for_each = var.services[each.key].arch == "ARM64" ? [1] : []
    content {
      operating_system_family = "LINUX"
      cpu_architecture        = "ARM64"
    }
  }

  # Fargate에는 tmpfs가 없어 임시 스토리지를 쓴다
  volume {
    name = "tmp"
  }

  container_definitions = jsonencode([{
    name      = "${each.key}-service"
    image     = "${aws_ecr_repository.service[each.key].repository_url}:${var.image_tag}"
    essential = true

    portMappings = [
      { name = "http", containerPort = each.value, protocol = "tcp", appProtocol = "http" },
      { name = "management", containerPort = 9464, protocol = "tcp" },
    ]

    environment = [for k, v in local.env[each.key] : { name = k, value = v }]
    secrets     = [for k, arn in local.secrets[each.key] : { name = k, valueFrom = arn }]

    # collector의 ecs_observer가 이 라벨이 있는 컨테이너를 수집한다(monitoring.tf)
    dockerLabels = {
      ECS_PROMETHEUS_EXPORTER_PORT = "9464"
      ECS_PROMETHEUS_METRICS_PATH  = "/actuator/prometheus"
    }

    # /tmp만 쓸 수 있게 하고 리눅스 capability를 모두 뺀다
    readonlyRootFilesystem = true
    mountPoints            = [{ sourceVolume = "tmp", containerPath = "/tmp", readOnly = false }]
    linuxParameters = {
      capabilities = { drop = ["ALL"] }
    }

    # 10초 간격이어야 배포가 새 태스크를 정상으로 보고 빨리 넘어간다
    # /actuator/health는 DB와 Redis까지 보므로 그쪽 장애 때 멀쩡한 태스크가 계속 교체된다
    healthCheck = {
      command  = ["CMD-SHELL", "wget -qO- http://localhost:9464/actuator/health/liveness || exit 1"]
      interval = 10
      timeout  = 5
      retries  = 3
      # demo의 0.5 vCPU에서는 Spring Boot 기동에 몇 분이 걸릴 수 있어 ECS 최댓값으로 둔다
      startPeriod = 300
    }

    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.service[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = "ecs"
      }
    }
  }])
}

resource "aws_ecs_service" "service" {
  for_each = local.service_ports

  name            = "${each.key}-service"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.service[each.key].arn
  desired_count   = var.services[each.key].min

  capacity_provider_strategy {
    capacity_provider = var.fargate_spot ? "FARGATE_SPOT" : "FARGATE"
    weight            = 1
  }

  network_configuration {
    subnets          = local.task_subnets
    security_groups  = [aws_security_group.service[each.key].id]
    assign_public_ip = local.task_assign_public_ip
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  # 기동이 끝나기 전에 ALB가 gateway 태스크를 종료시키지 않게 한다
  health_check_grace_period_seconds = each.key == "gateway" ? 300 : null

  dynamic "load_balancer" {
    for_each = each.key == "gateway" ? [1] : []
    content {
      target_group_arn = aws_lb_target_group.gateway.arn
      container_name   = "gateway-service"
      container_port   = each.value
    }
  }

  service_connect_configuration {
    enabled   = true
    namespace = aws_service_discovery_http_namespace.main.arn

    # gateway는 다른 서비스를 부르기만 하므로 등록하지 않는다
    dynamic "service" {
      for_each = contains(local.service_connect_servers, each.key) ? [1] : []
      content {
        port_name      = "http"
        discovery_name = "${each.key}-service"
        client_alias {
          dns_name = "${each.key}-service"
          port     = each.value
        }

        # Envoy의 기본 제한(15초)은 다운로드를 끊으며, 유휴 제한은 생략하면 기본값이 아닌 0(끔)이 된다
        dynamic "timeout" {
          for_each = each.key == "storage" ? [1] : []
          content {
            per_request_timeout_seconds = 0
            idle_timeout_seconds        = 300
          }
        }
      }
    }
  }

  # 개수는 오토스케일링이, 리비전은 배포 워크플로가 정하므로 apply가 되돌리지 않게 한다
  lifecycle {
    ignore_changes = [desired_count, task_definition]
  }

  # 새 태스크가 NAT를 거쳐 이미지를 받으므로 라우트가 먼저 있어야 한다
  depends_on = [aws_route.private_nat_instance]
}

resource "aws_appautoscaling_target" "service" {
  for_each = local.service_ports

  service_namespace  = "ecs"
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.service[each.key].name}"
  scalable_dimension = "ecs:service:DesiredCount"
  min_capacity       = var.services[each.key].min
  max_capacity       = var.services[each.key].max
}

resource "aws_appautoscaling_policy" "cpu" {
  for_each = aws_appautoscaling_target.service

  name               = "${each.key}-cpu"
  policy_type        = "TargetTrackingScaling"
  service_namespace  = each.value.service_namespace
  resource_id        = each.value.resource_id
  scalable_dimension = each.value.scalable_dimension

  target_tracking_scaling_policy_configuration {
    target_value = 60
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
  }
}

# RDS가 비공개라 postgres_init.sh를 VPC 안의 일회성 태스크로 돌리며, 두 번째 실행은 CREATE ROLE에서 실패한다
resource "aws_cloudwatch_log_group" "db_init" {
  name              = "/ecs/${var.project}/db-init"
  retention_in_days = 14
}

moved {
  from = aws_ecs_task_definition.db_init
  to   = aws_ecs_task_definition.db_init["file"]
}

resource "aws_ecs_task_definition" "db_init" {
  for_each = var.db_instances

  family                   = each.key == "file" ? "${var.project}-db-init" : "${var.project}-db-init-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 256
  memory                   = 512
  execution_role_arn       = aws_iam_role.execution.arn

  container_definitions = jsonencode([{
    name      = "db-init"
    image     = "postgres:18-alpine"
    essential = true
    command   = ["sh", "-c", file("${path.module}/../.docker/postgres/postgres_init.sh")]

    environment = [
      { name = "PGHOST", value = local.db_address[each.key] },
      { name = "PGSSLMODE", value = "require" },
      { name = "POSTGRES_USER", value = local.db_master_username },
      { name = "DB_SERVICES", value = join(" ", each.value.clients) },
    ]
    secrets = concat(
      [{ name = "PGPASSWORD", valueFrom = "${local.db_master_secret_arn[each.key]}:password::" }],
      [for client in each.value.clients : { name = local.db_logins[client], valueFrom = aws_ssm_parameter.db_password[client].arn }],
    )

    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.db_init.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "ecs"
      }
    }
  }])
}
