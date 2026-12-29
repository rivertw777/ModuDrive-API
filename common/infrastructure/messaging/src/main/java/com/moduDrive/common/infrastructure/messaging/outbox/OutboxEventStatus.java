package com.moduDrive.common.infrastructure.messaging.outbox;

/** FAILED 행은 PENDING으로 되돌리면 다시 전송된다 */
enum OutboxEventStatus {
    PENDING,
    SENT,
    FAILED
}
