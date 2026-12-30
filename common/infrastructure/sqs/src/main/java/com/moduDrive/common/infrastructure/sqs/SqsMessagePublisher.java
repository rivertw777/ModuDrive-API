package com.moduDrive.common.infrastructure.sqs;

import com.moduDrive.common.infrastructure.messaging.MessagePublisher;
import com.moduDrive.common.infrastructure.messaging.PermanentPublishException;
import io.awspring.cloud.sqs.operations.SendBatchOperationFailedException;
import io.awspring.cloud.sqs.operations.SendResult;
import io.awspring.cloud.sqs.operations.SqsOperations;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

class SqsMessagePublisher implements MessagePublisher {

    private final SqsOperations sqsOperations;

    SqsMessagePublisher(SqsOperations sqsOperations) {
        this.sqsOperations = sqsOperations;
    }

    @Override
    public void publish(String queue, String deduplicationId, Object payload) {
        Message<Object> message = MessageBuilder.withPayload(payload)
                .setHeader(SqsAttributes.DEDUPLICATION_ID, deduplicationId)
                .build();
        try {
            sqsOperations.send(queue, message);
        } catch (RuntimeException e) {
            if (SqsFailures.isPermanentSendFailure(e)) {
                throw new PermanentPublishException(e);
            }
            throw e;
        }
    }

    /** Spring Cloud AWS가 {@code sendMany}를 관측하지 않아 trace 헤더를 직접 넣는다 */
    @Override
    public Map<String, RuntimeException> publishBatch(String queue, List<Outgoing> messages) {
        List<Message<Object>> batch = messages.stream()
                .map(m -> MessageBuilder.withPayload(m.payload())
                        .copyHeaders(m.traceHeaders())
                        .setHeader(SqsAttributes.DEDUPLICATION_ID, m.deduplicationId())
                        .build())
                .toList();
        SendResult.Batch<Object> result;
        try {
            // DO_NOT_THROW 설정에서는 실패가 예외가 아닌 결과로 돌아온다
            result = sqsOperations.sendMany(queue, batch);
        } catch (SendBatchOperationFailedException e) {
            // 일부 실패만 잡으며, 호출 전체의 실패는 상위 타입이라 그대로 전파된다
            result = e.getSendBatchResult(Object.class);
        }
        Map<String, RuntimeException> failures = new HashMap<>();
        for (SendResult.Failed<Object> failed : result.failed()) {
            String deduplicationId = failed.message().getHeaders().get(SqsAttributes.DEDUPLICATION_ID, String.class);
            if (deduplicationId == null) {
                // 어느 행이 실패했는지 몰라 전체를 실패로 돌려 하나씩 다시 보내게 한다
                throw new IllegalStateException("Batch failure without a deduplication id: " + failed.errorMessage());
            }
            Object code = failed.additionalInformation().get("code");
            RuntimeException cause = new IllegalStateException(code + ": " + failed.errorMessage());
            boolean permanent = SqsFailures.isPermanentBatchEntryFailure(
                    failed.additionalInformation().get("senderFault"), code);
            failures.put(deduplicationId, permanent ? new PermanentPublishException(cause) : cause);
        }
        return failures;
    }
}
