# mail-service가 모든 메일에 이 이름을 넣어, 없으면 SES가 거절하고 메일이 DLQ로 간다
resource "aws_sesv2_configuration_set" "mail_events" {
  configuration_set_name = "mail-events"
}

# 시간 초과된 전송이 실제로 나갔는지 mail-service가 Send 이벤트로 확인한다
resource "aws_sns_topic" "mail_ses_events" {
  name = "mail-ses-events"
}

resource "aws_sesv2_configuration_set_event_destination" "send_to_sns" {
  configuration_set_name = aws_sesv2_configuration_set.mail_events.configuration_set_name
  event_destination_name = "send-to-sns"

  event_destination {
    enabled              = true
    matching_event_types = ["SEND"]

    sns_destination {
      topic_arn = aws_sns_topic.mail_ses_events.arn
    }
  }
}

resource "aws_sns_topic_subscription" "mail_ses_events" {
  topic_arn            = aws_sns_topic.mail_ses_events.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.queue["mail-ses-events"].arn
  raw_message_delivery = true
}

# 위조된 Send 이벤트는 보내지 않은 메일을 보낸 것으로 만들므로 이 토픽만 쓰게 한다
resource "aws_sqs_queue_policy" "mail_ses_events" {
  queue_url = aws_sqs_queue.queue["mail-ses-events"].id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = aws_sqs_queue.queue["mail-ses-events"].arn
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.mail_ses_events.arn } }
    }]
  })
}

# MAIL FROM을 따로 둬야 SPF가 발신 도메인과 맞는다
# AWS에 운영 권한을 직접 신청해 승인받기 전에는 SES 샌드박스라 인증된 주소로만 보낼 수 있다
resource "aws_sesv2_email_identity" "domain" {
  count = var.domain_name == null ? 0 : 1

  email_identity         = var.domain_name
  configuration_set_name = aws_sesv2_configuration_set.mail_events.configuration_set_name
}

resource "aws_route53_record" "ses_dkim" {
  count = var.domain_name == null ? 0 : 3

  zone_id = aws_route53_zone.main[0].zone_id
  name    = "${aws_sesv2_email_identity.domain[0].dkim_signing_attributes[0].tokens[count.index]}._domainkey.${var.domain_name}"
  type    = "CNAME"
  ttl     = 1800
  records = ["${aws_sesv2_email_identity.domain[0].dkim_signing_attributes[0].tokens[count.index]}.dkim.amazonses.com"]
}

resource "aws_sesv2_email_identity_mail_from_attributes" "domain" {
  count = var.domain_name == null ? 0 : 1

  email_identity   = aws_sesv2_email_identity.domain[0].email_identity
  mail_from_domain = "mail.${var.domain_name}"
}

resource "aws_route53_record" "ses_mail_from_mx" {
  count = var.domain_name == null ? 0 : 1

  zone_id = aws_route53_zone.main[0].zone_id
  name    = "mail.${var.domain_name}"
  type    = "MX"
  ttl     = 1800
  records = ["10 feedback-smtp.${var.region}.amazonses.com"]
}

resource "aws_route53_record" "ses_mail_from_spf" {
  count = var.domain_name == null ? 0 : 1

  zone_id = aws_route53_zone.main[0].zone_id
  name    = "mail.${var.domain_name}"
  type    = "TXT"
  ttl     = 1800
  records = ["v=spf1 include:amazonses.com ~all"]
}
