#!/bin/bash
# Local mirror of the SQS queues, S3 bucket and SES sender Terraform creates on AWS: keep them in step.
# Runs on every LocalStack start and converges if state was kept.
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
  # Set separately, because create-queue refuses an existing queue whose attributes differ from the ones asked for.
  awslocal sqs set-queue-attributes --queue-url "$url" --attributes "{
    \"VisibilityTimeout\": \"10\",
    \"RedrivePolicy\": \"{\\\"deadLetterTargetArn\\\":\\\"arn:aws:sqs:${AWS_DEFAULT_REGION}:000000000000:$queue-dlq\\\",\\\"maxReceiveCount\\\":4}\"
  }"
done

# storage-service creates it only on startup, so a LocalStack restart alone would lose it.
# Unset in the SQS module's queue test, which runs LocalStack without S3.
if [ -n "${STORAGE_S3_BUCKET:-}" ]; then
  # Every region but us-east-1 has to be named again as the bucket's LocationConstraint.
  location=()
  if [ "$STORAGE_S3_REGION" != us-east-1 ]; then
    location=(--create-bucket-configuration "LocationConstraint=$STORAGE_S3_REGION")
  fi
  awslocal s3api head-bucket --bucket "$STORAGE_S3_BUCKET" 2>/dev/null \
    || awslocal s3api create-bucket --bucket "$STORAGE_S3_BUCKET" --region "$STORAGE_S3_REGION" "${location[@]}" >/dev/null
  # The WEB PUTs blocks straight here through presigned URLs: same rule as s3.tf.
  awslocal s3api put-bucket-cors --bucket "$STORAGE_S3_BUCKET" --cors-configuration "{
    \"CORSRules\": [{\"AllowedOrigins\": [\"$CLIENT_URL\"], \"AllowedMethods\": [\"PUT\"],
      \"AllowedHeaders\": [\"content-type\", \"if-none-match\", \"x-amz-checksum-sha256\"], \"MaxAgeSeconds\": 3600}]
  }"
fi

# Unset in the SQS module's queue test, which runs LocalStack without SES.
if [ -n "${MAIL_FROM:-}" ]; then
  awslocal ses verify-email-identity --email-address "$MAIL_FROM"

  # Send events let mail-service confirm a send that timed out. SES → SNS → mail-ses-events, raw.
  topic=$(awslocal sns create-topic --name mail-ses-events --query TopicArn --output text)
  awslocal sns subscribe --topic-arn "$topic" --protocol sqs --attributes RawMessageDelivery=true \
    --notification-endpoint "arn:aws:sqs:${AWS_DEFAULT_REGION}:000000000000:mail-ses-events" >/dev/null
  awslocal ses describe-configuration-set --configuration-set-name mail-events >/dev/null 2>&1 || {
    awslocal ses create-configuration-set --configuration-set Name=mail-events
    awslocal ses create-configuration-set-event-destination --configuration-set-name mail-events \
      --event-destination "Name=send-to-sns,Enabled=true,MatchingEventTypes=send,SNSDestination={TopicARN=$topic}"
  }
fi
