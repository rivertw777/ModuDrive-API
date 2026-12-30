package com.moduDrive.common.infrastructure.messaging.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** SENT 행은 보관 기간이 지나면 지우고 FAILED 행은 사람이 처리할 때까지 남긴다 */
@Getter
@Entity
@Table(name = "outbox_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class OutboxEventJpaEntity {

    /** 서비스별 마이그레이션의 {@code failure_reason} 컬럼 길이와 같아야 한다 */
    static final int FAILURE_REASON_COLUMN_LENGTH = 1000;
    /** 알림에 보일 만큼만 남기며 전체 오류는 로그에 있다 */
    static final int FAILURE_REASON_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String queue;

    @Column(nullable = false)
    private String payloadType;

    @Column(nullable = false, length = 65_535)
    private String payload;

    /** 기록한 요청의 W3C trace 헤더(JSON)이며 소비자의 span을 같은 trace로 잇는다 */
    @Column(length = 65_535)
    private String traceHeaders;

    @Column(nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OutboxEventStatus status;

    private Instant sentAt;

    private Instant failedAt;

    @Column(length = FAILURE_REASON_COLUMN_LENGTH)
    private String failureReason;

    OutboxEventJpaEntity(String queue, String payloadType, String payload,
                         String traceHeaders) {
        this.queue = queue;
        this.payloadType = payloadType;
        this.payload = payload;
        this.traceHeaders = traceHeaders;
        this.createdAt = Instant.now();
        this.status = OutboxEventStatus.PENDING;
    }

    void markSent() {
        this.status = OutboxEventStatus.SENT;
        this.sentAt = Instant.now();
    }

    void markFailed(Throwable cause) {
        this.status = OutboxEventStatus.FAILED;
        this.failedAt = Instant.now();
        String reason = cause.getClass().getSimpleName() + ": " + cause.getMessage();
        this.failureReason = reason.length() <= FAILURE_REASON_LENGTH ? reason : reason.substring(0, FAILURE_REASON_LENGTH);
    }
}
