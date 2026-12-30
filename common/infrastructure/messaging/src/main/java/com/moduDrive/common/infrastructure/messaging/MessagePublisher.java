package com.moduDrive.common.infrastructure.messaging;

import java.util.List;
import java.util.Map;

public interface MessagePublisher {

    /**
     * {@code deduplicationId}는 같은 이벤트를 다시 보낼 때도 같아야 한다.
     * {@link PermanentPublishException}은 다시 보내도 실패한다는 뜻이다.
     */
    void publish(String queue, String deduplicationId, Object payload);

    /** deduplicationId별 실패를 반환하며 거기 없는 메시지는 전송된 것이다. 호출 전체가 실패하면 예외를 던진다. */
    Map<String, RuntimeException> publishBatch(String queue, List<Outgoing> messages);

    record Outgoing(String deduplicationId, Object payload, Map<String, String> traceHeaders) {
    }
}
