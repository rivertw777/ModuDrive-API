package com.moduDrive.common.infrastructure.messaging;

import java.util.List;
import java.util.Map;

public interface MessagePublisher {

    /**
     * @param queue           queue name as {@code common:event} declares it
     * @param deduplicationId same value for every resend of one event, so the consumer can tell a
     *                        resend from a new event
     * @throws PermanentPublishException when the broker rejects this message itself, so resending can
     *                                   never work. Anything else counts as transient
     */
    void publish(String queue, String deduplicationId, Object payload);

    /**
     * Sends up to 10 messages to one queue in one call.
     *
     * @return failures keyed by deduplication id; every message not in it was sent
     * @throws RuntimeException when the whole call failed
     */
    Map<String, RuntimeException> publishBatch(String queue, List<Outgoing> messages);

    record Outgoing(String deduplicationId, Object payload, Map<String, String> traceHeaders) {
    }
}
