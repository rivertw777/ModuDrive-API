package com.moduDrive.common.infrastructure.sqs;

import com.moduDrive.common.infrastructure.messaging.PermanentFailures;
import com.moduDrive.common.infrastructure.messaging.RetryLaterException;
import io.awspring.cloud.sqs.listener.SqsHeaders;
import io.awspring.cloud.sqs.listener.SqsHeaders.MessageSystemAttributes;
import io.awspring.cloud.sqs.listener.errorhandler.AsyncErrorHandler;
import io.awspring.cloud.sqs.listener.errorhandler.ErrorHandlerVisibilityHelper;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.transport.ReceiverContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Moves a message to its DLQ with a {@code DeadLetterReason} when the failure is permanent or on the
 * last allowed receive; otherwise backs off exponentially (or by {@link RetryLaterException#delay()}).
 */
@Slf4j
class DeadLetteringErrorHandler implements AsyncErrorHandler<Object> {

    static final String REASON_ATTRIBUTE = "DeadLetterReason";
    // SQS allows at most 10 message attributes.
    private static final int MAX_ATTRIBUTES = 10;
    private static final int MAX_REASON_LENGTH = 500;

    private final SqsAsyncClient sqsAsyncClient;
    private final AsyncErrorHandler<Object> retry;
    private final RedrivePolicy.Cache redrivePolicies;
    private final ObservationRegistry observationRegistry;

    DeadLetteringErrorHandler(SqsAsyncClient sqsAsyncClient, AsyncErrorHandler<Object> retry,
                              ObservationRegistry observationRegistry) {
        this.sqsAsyncClient = sqsAsyncClient;
        this.retry = retry;
        this.observationRegistry = observationRegistry;
        this.redrivePolicies = new RedrivePolicy.Cache(sqsAsyncClient);
    }

    @Override
    public CompletableFuture<Void> handle(Message<Object> message, Throwable failure) {
        String queueUrl = message.getHeaders().get(SqsHeaders.SQS_QUEUE_URL_HEADER, String.class);
        boolean permanent = PermanentFailures.isPermanentForConsumer(failure);
        return redrivePolicies.get(queueUrl).thenCompose(policy -> {
            long receiveCount = receiveCount(message);
            boolean lastAttempt = policy.maxReceiveCount() != null && receiveCount >= policy.maxReceiveCount();
            if (!permanent && !lastAttempt) {
                Throwable later = PermanentFailures.findCause(failure, RetryLaterException.class::isInstance);
                return later == null
                        ? retry.handle(message, failure)
                        : retryAfter(message, failure, ((RetryLaterException) later).delay());
            }
            String reason = permanent
                    ? reason(failure)
                    : "Retries exhausted after " + receiveCount + " attempts: " + reason(failure);
            return moveToDeadLetterQueue(message, policy, reason).exceptionallyCompose(moveFailure -> {
                log.warn("Couldn't move a failed message to its DLQ, retrying it instead", moveFailure);
                return retry.handle(message, failure);
            });
        });
    }

    private static CompletableFuture<Void> retryAfter(Message<Object> message, Throwable failure, Duration delay) {
        return ErrorHandlerVisibilityHelper.getVisibility(message).changeToAsync((int) delay.toSeconds())
                .thenCompose(v -> CompletableFuture.failedFuture(failure));
    }

    private CompletableFuture<Void> moveToDeadLetterQueue(Message<Object> message, RedrivePolicy policy, String reason) {
        var raw = message.getHeaders().get(SqsHeaders.SQS_SOURCE_DATA_HEADER,
                software.amazon.awssdk.services.sqs.model.Message.class);
        String queue = message.getHeaders().get(SqsHeaders.SQS_QUEUE_NAME_HEADER, String.class);
        if (raw == null || queue == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("No SQS source data on the message"));
        }
        String deadLetterQueue = policy.deadLetterQueueOr(queue);
        Map<String, MessageAttributeValue> attributes = new HashMap<>(raw.messageAttributes());
        if (attributes.size() < MAX_ATTRIBUTES) {
            attributes.put(REASON_ATTRIBUTE, MessageAttributeValue.builder().dataType("String").stringValue(reason).build());
        }
        return sqsAsyncClient.getQueueUrl(r -> r.queueName(deadLetterQueue))
                .thenCompose(url -> sqsAsyncClient.sendMessage(r -> r.queueUrl(url.queueUrl())
                        .messageBody(raw.body())
                        .messageAttributes(attributes)))
                .thenAccept(sent -> resumeTrace(raw, queue).observe(() -> log.warn("Moved message {} from {} to {}: {}",
                        raw.messageId(), queue, deadLetterQueue, reason)));
    }

    /** Runs on an SDK thread after the listener's span ended, so the trace comes from the message. */
    private Observation resumeTrace(software.amazon.awssdk.services.sqs.model.Message raw, String queue) {
        ReceiverContext<Map<String, MessageAttributeValue>> context = new ReceiverContext<>((attributes, key) -> {
            MessageAttributeValue value = attributes.get(key);
            return value == null ? null : value.stringValue();
        });
        context.setCarrier(raw.messageAttributes());
        return Observation.createNotStarted("sqs.dead-letter", () -> context, observationRegistry)
                .contextualName(queue + " dead-letter");
    }

    private static long receiveCount(Message<Object> message) {
        Object count = message.getHeaders().get(MessageSystemAttributes.SQS_APPROXIMATE_RECEIVE_COUNT);
        return count == null ? 0 : Long.parseLong(count.toString());
    }

    static String reason(Throwable failure) {
        Throwable shown = PermanentFailures.findCause(failure, c -> PermanentFailures.isPermanentForConsumer(c)
                && (c.getCause() == null || !PermanentFailures.isPermanentForConsumer(c.getCause())));
        if (shown == null) {
            shown = failure;
            while (shown.getCause() != null && shown.getCause() != shown) {
                shown = shown.getCause();
            }
        }
        String reason = shown.getClass().getName() + ": " + shown.getMessage();
        return reason.length() <= MAX_REASON_LENGTH ? reason : reason.substring(0, MAX_REASON_LENGTH);
    }
}
