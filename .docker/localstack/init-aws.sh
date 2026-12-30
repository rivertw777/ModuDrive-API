#!/bin/bash
# Terraform이 AWS에 만드는 SQS, S3, SES와 같아야 하므로 함께 바꾼다
set -euo pipefail

QUEUES=(
  member-signed-up
  mail-verification-requested
  mail-login-verification-requested
  mail-share-invite-requested
  notification-file-shared
  storage-blocks-purge-requested
  mail-ses-events
)

for queue in "${QUEUES[@]}"; do
  awslocal sqs create-queue --queue-name "$queue-dlq" >/dev/null
  url=$(awslocal sqs create-queue --queue-name "$queue" --query QueueUrl --output text)
  # create-queue는 이미 있는 큐의 속성이 다르면 실패하므로 속성을 따로 설정한다
  awslocal sqs set-queue-attributes --queue-url "$url" --attributes "{
    \"VisibilityTimeout\": \"10\",
    \"RedrivePolicy\": \"{\\\"deadLetterTargetArn\\\":\\\"arn:aws:sqs:${AWS_DEFAULT_REGION}:000000000000:$queue-dlq\\\",\\\"maxReceiveCount\\\":4}\"
  }"
done

# storage-service는 기동할 때만 버킷을 만들어 LocalStack만 재시작하면 버킷이 없다
# SQS 모듈의 큐 테스트는 S3 없이 실행해 이 값이 없다
if [ -n "${STORAGE_S3_BUCKET:-}" ]; then
  # us-east-1이 아니면 LocationConstraint에 리전을 지정해야 한다
  location=()
  if [ "$STORAGE_S3_REGION" != us-east-1 ]; then
    location=(--create-bucket-configuration "LocationConstraint=$STORAGE_S3_REGION")
  fi
  awslocal s3api head-bucket --bucket "$STORAGE_S3_BUCKET" 2>/dev/null \
    || awslocal s3api create-bucket --bucket "$STORAGE_S3_BUCKET" --region "$STORAGE_S3_REGION" "${location[@]}" >/dev/null
  # s3.tf의 CORS 규칙과 같아야 한다
  awslocal s3api put-bucket-cors --bucket "$STORAGE_S3_BUCKET" --cors-configuration "{
    \"CORSRules\": [{\"AllowedOrigins\": [\"$CLIENT_URL\"], \"AllowedMethods\": [\"PUT\"],
      \"AllowedHeaders\": [\"content-type\", \"if-none-match\", \"x-amz-checksum-sha256\"], \"MaxAgeSeconds\": 3600}]
  }"
fi

# SQS 모듈의 큐 테스트는 SES 없이 실행해 이 값이 없다
if [ -n "${MAIL_FROM:-}" ]; then
  awslocal ses verify-email-identity --email-address "$MAIL_FROM"

  # mail-service가 시간 초과된 전송이 실제로 나갔는지 Send 이벤트로 확인한다
  topic=$(awslocal sns create-topic --name mail-ses-events --query TopicArn --output text)
  awslocal sns subscribe --topic-arn "$topic" --protocol sqs --attributes RawMessageDelivery=true \
    --notification-endpoint "arn:aws:sqs:${AWS_DEFAULT_REGION}:000000000000:mail-ses-events" >/dev/null
  awslocal ses describe-configuration-set --configuration-set-name mail-events >/dev/null 2>&1 || {
    awslocal ses create-configuration-set --configuration-set Name=mail-events
    awslocal ses create-configuration-set-event-destination --configuration-set-name mail-events \
      --event-destination "Name=send-to-sns,Enabled=true,MatchingEventTypes=send,SNSDestination={TopicARN=$topic}"
  }
fi
