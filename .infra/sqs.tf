# .docker/localstack/init-aws.sh와 같아야 하므로 함께 바꾼다
locals {
  queues = toset([
    "member-signed-up",
    "mail-verification-requested",
    "mail-login-verification-requested",
    "mail-share-invite-requested",
    "notification-file-shared",
    "storage-blocks-purge-requested",
    "mail-ses-events",
  ])
}

resource "aws_sqs_queue" "dlq" {
  for_each = local.queues

  name = "${each.key}-dlq"
  # 사람이 처리할 때까지 남도록 최대 보관 기간으로 둔다
  message_retention_seconds = 1209600
}

resource "aws_sqs_queue" "queue" {
  for_each = local.queues

  name                       = each.key
  visibility_timeout_seconds = 10
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.dlq[each.key].arn
    maxReceiveCount     = 4
  })
}
