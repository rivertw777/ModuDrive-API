package com.moduDrive.common.infrastructure.messaging.idempotency;

import java.time.Duration;

/** 표준 큐는 같은 메시지를 동시에 두 번 전달할 수 있어 확인과 선점을 한 번에 한다 */
public interface ProcessedEvents {

    Duration RETENTION = Duration.ofDays(7);

    /** false면 이미 처리됐거나 처리 중이므로 건너뛴다 */
    boolean claim(String queue, String deduplicationId);

    void release(String queue, String deduplicationId);

    void markProcessed(String queue, String deduplicationId);
}
