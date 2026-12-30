# 실행 역할은 앱이 뜨기 전에 ECS가 쓰고, 태스크 역할은 앱의 AWS SDK 호출에 쓰인다
data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "execution" {
  name               = "${var.project}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

data "aws_iam_policy_document" "execution_secrets" {
  statement {
    actions   = ["ssm:GetParameters"]
    resources = ["arn:aws:ssm:${var.region}:${data.aws_caller_identity.current.account_id}:parameter/${var.project}/*"]
  }
  # db-init이 Secrets Manager에 있는 RDS 관리자 비밀번호를 읽는다
  statement {
    actions   = ["secretsmanager:GetSecretValue"]
    resources = values(local.db_master_secret_arn)
  }
}

resource "aws_iam_role_policy" "execution_secrets" {
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.execution_secrets.json
}

# LocalStack은 권한을 검사하지 않아 빠진 권한은 AWS에서만 AccessDenied로 드러난다
# *Queues 상수나 @SqsListener를 바꾸면 함께 고친다
locals {
  queue_producers = {
    member = ["member-signed-up", "mail-verification-requested"]
    auth   = ["mail-login-verification-requested"]
    file   = ["mail-share-invite-requested", "notification-file-shared", "storage-blocks-purge-requested"]
  }
  queue_consumers = {
    file         = ["member-signed-up"]
    mail         = ["mail-verification-requested", "mail-login-verification-requested", "mail-share-invite-requested", "mail-ses-events"]
    notification = ["notification-file-shared"]
    storage      = ["storage-blocks-purge-requested"]
  }
}

resource "aws_iam_role" "task" {
  for_each = local.service_ports

  name               = "${var.project}-${each.key}-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

# gateway는 AWS API를 부르지 않아 정책이 없다
data "aws_iam_policy_document" "task" {
  for_each = { for name, port in local.service_ports : name => port if name != "gateway" }

  dynamic "statement" {
    for_each = contains(keys(local.queue_producers), each.key) ? [1] : []
    content {
      actions   = ["sqs:SendMessage", "sqs:GetQueueUrl", "sqs:GetQueueAttributes"]
      resources = [for q in local.queue_producers[each.key] : aws_sqs_queue.queue[q].arn]
    }
  }

  # 실패하면 visibility를 바꿔 백오프하고 redrive 정책도 읽는다
  dynamic "statement" {
    for_each = contains(keys(local.queue_consumers), each.key) ? [1] : []
    content {
      actions = [
        "sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:ChangeMessageVisibility",
        "sqs:GetQueueUrl", "sqs:GetQueueAttributes",
      ]
      resources = [for q in local.queue_consumers[each.key] : aws_sqs_queue.queue[q].arn]
    }
  }

  # 오류 핸들러가 영구 실패를 DLQ로 직접 보내고 QueueDepthMetrics가 개수를 센다
  dynamic "statement" {
    for_each = contains(keys(local.queue_consumers), each.key) ? [1] : []
    content {
      actions   = ["sqs:SendMessage", "sqs:GetQueueUrl", "sqs:GetQueueAttributes"]
      resources = [for q in local.queue_consumers[each.key] : aws_sqs_queue.dlq[q].arn]
    }
  }

  dynamic "statement" {
    for_each = each.key == "storage" ? [1] : []
    content {
      actions   = ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"]
      resources = ["${aws_s3_bucket.storage.arn}/blocks/*"]
    }
  }

  # ListBucket이 없으면 S3가 없는 키의 HEAD에 404가 아닌 403으로 답한다
  # HEAD에는 prefix가 없어 s3:prefix 조건을 걸면 맞지 않는다
  dynamic "statement" {
    for_each = each.key == "storage" ? [1] : []
    content {
      actions   = ["s3:ListBucket"]
      resources = [aws_s3_bucket.storage.arn]
    }
  }

  # SendRawEmail은 발신 identity와 configuration set의 권한을 모두 확인한다
  dynamic "statement" {
    for_each = each.key == "mail" ? [1] : []
    content {
      actions = ["ses:SendRawEmail"]
      resources = [
        "arn:aws:ses:${var.region}:${data.aws_caller_identity.current.account_id}:identity/*",
        "arn:aws:ses:${var.region}:${data.aws_caller_identity.current.account_id}:configuration-set/${aws_sesv2_configuration_set.mail_events.configuration_set_name}",
      ]
    }
  }

}

resource "aws_iam_role_policy" "task" {
  for_each = data.aws_iam_policy_document.task

  role   = aws_iam_role.task[each.key].id
  policy = each.value.json
}
