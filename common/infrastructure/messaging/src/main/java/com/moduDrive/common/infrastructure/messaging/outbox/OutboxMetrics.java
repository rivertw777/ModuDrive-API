package com.moduDrive.common.infrastructure.messaging.outbox;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;

import jakarta.persistence.EntityManager;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class OutboxMetrics {

    static final String LAG_METER_NAME = "modudrive.outbox.lag";
    static final String FAILED_METER_NAME = "modudrive.outbox.failed";
    private static final int MAX_PARKED_ROWS_READ = 500;
    private static final int MAX_DETAIL_LENGTH = 100;

    private final EntityManager entityManager;
    private MultiGauge lagByQueue;
    private MultiGauge failedByQueue;

    OutboxMetrics(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    void bindTo(MeterRegistry registry) {
        lagByQueue = MultiGauge.builder(LAG_METER_NAME)
                .description("Age of the oldest outbox row still waiting to be sent")
                .baseUnit("seconds")
                .register(registry);
        failedByQueue = MultiGauge.builder(FAILED_METER_NAME)
                .description("Outbox rows parked for a human to deal with")
                .register(registry);
        // AOT 학습 실행에는 DB가 없어 여기서 조회하지 않는다
    }

    void refresh() {
        refreshLag();
        refreshFailed();
    }

    /** 비워진 큐의 시계열을 제거해야 알림이 해소된다 */
    void refreshLag() {
        if (lagByQueue == null) {
            return;
        }
        lagByQueue.register(pendingLag().stream()
                .map(group -> MultiGauge.Row.of(Tags.of("queue", group.queue()), group.ageSeconds()))
                .toList(), true);
    }

    List<LagGroup> pendingLag() {
        Instant now = Instant.now();
        return entityManager
                .createQuery("select e.queue, min(e.createdAt) from OutboxEventJpaEntity e "
                        + "where e.status = :pending group by e.queue", Object[].class)
                .setParameter("pending", OutboxEventStatus.PENDING)
                .getResultList().stream()
                .map(row -> new LagGroup((String) row[0],
                        Duration.between((Instant) row[1], now).toMillis() / 1000d))
                .toList();
    }

    /** 처리된 실패의 시계열을 제거해야 알림이 해소된다 */
    void refreshFailed() {
        if (failedByQueue == null) {
            return;
        }
        failedByQueue.register(failedGroups().stream()
                .map(group -> MultiGauge.Row.of(group.tags(), group.count()))
                .toList(), true);
    }

    /** 사유를 예외 클래스까지 자른 뒤 묶어야 해서 SQL이 아닌 Java에서 묶는다 */
    List<FailedGroup> failedGroups() {
        List<Object[]> rows = entityManager
                .createQuery("select e.queue, e.failureReason from OutboxEventJpaEntity e "
                        + "where e.status = :failed order by e.id", Object[].class)
                .setParameter("failed", OutboxEventStatus.FAILED)
                .setMaxResults(MAX_PARKED_ROWS_READ)
                .getResultList();

        record Key(String queue, String reason, String detail) {}
        Map<Key, Long> counted = new LinkedHashMap<>();
        for (Object[] row : rows) {
            counted.merge(new Key((String) row[0], exceptionClass((String) row[1]), detail((String) row[1])),
                    1L, Long::sum);
        }
        return counted.entrySet().stream()
                .map(entry -> new FailedGroup(entry.getKey().queue(), entry.getKey().reason(),
                        entry.getKey().detail(), entry.getValue()))
                .toList();
    }

    private static String exceptionClass(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            return "unknown";
        }
        String type = failureReason.split(":", 2)[0].trim();
        return type.substring(type.lastIndexOf('.') + 1);
    }

    /** AWS SDK 메시지 끝의 요청 id는 행마다 달라 라벨에 넣지 않는다 */
    private static String detail(String failureReason) {
        if (failureReason == null || !failureReason.contains(":")) {
            return "";
        }
        String message = failureReason.split(":", 2)[1]
                .replaceFirst(" \\(Service: .*", "")
                .replaceAll("\\s+", " ").trim();
        return message.length() <= MAX_DETAIL_LENGTH ? message : message.substring(0, MAX_DETAIL_LENGTH) + "…";
    }

    record LagGroup(String queue, double ageSeconds) {}

    record FailedGroup(String queue, String reason, String detail, long count) {

        Tags tags() {
            return Tags.of("queue", queue, "reason", reason, "detail", detail);
        }
    }
}
