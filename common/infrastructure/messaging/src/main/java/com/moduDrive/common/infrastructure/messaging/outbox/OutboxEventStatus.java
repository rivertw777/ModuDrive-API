package com.moduDrive.common.infrastructure.messaging.outbox;

/** FAILED rows are resent by setting them back to PENDING. */
enum OutboxEventStatus {
    PENDING,
    SENT,
    FAILED
}
