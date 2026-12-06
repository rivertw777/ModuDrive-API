package com.moduDrive.common.infrastructure.messaging.idempotency;

import java.time.Duration;

/** Messages a consumer already handled. {@link #claim} checks and takes in one step, since standard
 * queues can deliver two copies at once. */
public interface ProcessedEvents {

    Duration RETENTION = Duration.ofDays(7);

    /** {@code false} means the event is already handled or being handled, so the caller skips it. */
    boolean claim(String queue, String deduplicationId);

    void release(String queue, String deduplicationId);

    void markProcessed(String queue, String deduplicationId);
}
