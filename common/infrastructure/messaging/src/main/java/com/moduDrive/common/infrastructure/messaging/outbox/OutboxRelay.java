package com.moduDrive.common.infrastructure.messaging.outbox;

import com.moduDrive.common.infrastructure.messaging.MessagePublisher;
import com.moduDrive.common.infrastructure.messaging.PermanentPublishException;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.transport.ReceiverContext;
import io.micrometer.observation.transport.SenderContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.ClassUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 최소 한 번 전송하며, {@code FOR UPDATE SKIP LOCKED}로 여러 인스턴스가 동시에 돌 수 있다 */
@Slf4j
class OutboxRelay {

    static final int BATCH_SIZE = 100;
    // SQS SendMessageBatch의 한도다
    static final int SEND_BATCH_SIZE = 10;
    static final Duration SENT_RETENTION = Duration.ofDays(7);
    // Hibernate가 SKIP LOCKED로 해석하는 값이다
    private static final int SKIP_LOCKED = -2;
    private static final TypeReference<Map<String, String>> TRACE_HEADERS = new TypeReference<>() {};

    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;
    private final MessagePublisher messagePublisher;
    private final JsonMapper jsonMapper;
    private final ObservationRegistry observationRegistry;
    private final OutboxMetrics metrics;
    private ScheduledExecutorService executor;

    OutboxRelay(EntityManager entityManager, TransactionTemplate transactionTemplate,
                MessagePublisher messagePublisher, JsonMapper jsonMapper,
                ObservationRegistry observationRegistry, OutboxMetrics metrics) {
        this.entityManager = entityManager;
        this.transactionTemplate = transactionTemplate;
        this.messagePublisher = messagePublisher;
        this.jsonMapper = jsonMapper;
        this.observationRegistry = observationRegistry;
        this.metrics = metrics;
    }

    void start() {
        executor = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("outbox-relay").factory());
        executor.scheduleWithFixedDelay(() -> {
            try {
                relay();
                metrics.refresh();
            } catch (Exception e) {
                // 예외가 빠져나가면 이후 실행이 모두 취소된다
                log.error("Outbox relay tick failed", e);
            }
        }, 1, 1, TimeUnit.SECONDS);
        // relay와 같은 스레드에서 돌아 삭제와 전송이 겹치지 않는다
        executor.scheduleWithFixedDelay(() -> {
            try {
                purgeSent();
            } catch (Exception e) {
                log.error("Outbox purge failed", e);
            }
        }, 1, 60, TimeUnit.MINUTES);
    }

    void stop() {
        executor.shutdownNow();
    }

    void relay() {
        transactionTemplate.executeWithoutResult(status -> {
            List<OutboxEventJpaEntity> rows = entityManager
                    .createQuery("select e from OutboxEventJpaEntity e where e.status = :pending order by e.id",
                            OutboxEventJpaEntity.class)
                    .setParameter("pending", OutboxEventStatus.PENDING)
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                    .setHint("jakarta.persistence.lock.timeout", SKIP_LOCKED)
                    .setMaxResults(BATCH_SIZE)
                    .getResultList();

            // 순서는 큐 안에서만 지키며 큐 사이의 순서에 기대는 이벤트는 없다
            Map<String, List<Rebuilt>> byQueue = new LinkedHashMap<>();
            for (OutboxEventJpaEntity row : rows) {
                try {
                    Object event = jsonMapper.readValue(row.getPayload(),
                            ClassUtils.forName(row.getPayloadType(), ClassUtils.getDefaultClassLoader()));
                    byQueue.computeIfAbsent(row.getQueue(), q -> new ArrayList<>()).add(new Rebuilt(row, event));
                } catch (Exception e) {
                    // 이벤트 클래스 이름이 바뀐 경우처럼 재시도해도 풀리지 않는다
                    log.error("Outbox row can't be rebuilt, parking it: id={}, type={}", row.getId(), row.getPayloadType(), e);
                    row.markFailed(e);
                }
            }

            for (Map.Entry<String, List<Rebuilt>> queue : byQueue.entrySet()) {
                List<Rebuilt> pending = queue.getValue();
                for (int from = 0; from < pending.size(); from += SEND_BATCH_SIZE) {
                    if (!sendBatch(queue.getKey(), pending.subList(from, Math.min(from + SEND_BATCH_SIZE, pending.size())))) {
                        return;
                    }
                }
            }
        });
    }

    /** false면 일시적 실패이므로 나머지는 다음 실행에 보낸다 */
    private boolean sendBatch(String queue, List<Rebuilt> batch) {
        List<TracedSend> sends = new ArrayList<>(batch.size());
        Map<String, RuntimeException> failures;
        try {
            for (Rebuilt rebuilt : batch) {
                sends.add(startSend(queue, rebuilt));
            }
            failures = messagePublisher.publishBatch(queue, sends.stream().map(TracedSend::message).toList());
        } catch (Exception e) {
            sends.forEach(send -> send.stop(e));
            // 하나씩 보내야 문제가 메시지에 있는지 브로커에 있는지 가려진다
            log.warn("Outbox batch send failed, sending one by one: queue={}, rows={}", queue, batch.size(), e);
            return sendEach(batch);
        }
        boolean carryOn = true;
        for (int i = 0; i < batch.size(); i++) {
            Rebuilt rebuilt = batch.get(i);
            RuntimeException failure = failures.get(deduplicationId(rebuilt.row()));
            sends.get(i).stop(failure);
            if (failure == null) {
                rebuilt.row().markSent();
            } else if (failure instanceof PermanentPublishException) {
                park(rebuilt.row(), failure);
            } else {
                // 같은 배치의 나머지는 이미 전송돼 이 행만 다음 실행을 기다린다
                log.warn("Outbox send failed, will retry: id={}, queue={}", rebuilt.row().getId(), queue, failure);
                carryOn = false;
            }
        }
        return carryOn;
    }

    private boolean sendEach(List<Rebuilt> batch) {
        for (Rebuilt rebuilt : batch) {
            OutboxEventJpaEntity row = rebuilt.row();
            try {
                send(row, rebuilt.event());
            } catch (PermanentPublishException e) {
                park(row, e);
                continue;
            } catch (Exception e) {
                log.warn("Outbox send failed, will retry: id={}, queue={}", row.getId(), row.getQueue(), e);
                return false;
            }
            row.markSent();
        }
        return true;
    }

    void purgeSent() {
        int purged = transactionTemplate.execute(status -> entityManager
                .createQuery("delete from OutboxEventJpaEntity e where e.status = :sent and e.sentAt < :cutoff")
                .setParameter("sent", OutboxEventStatus.SENT)
                .setParameter("cutoff", Instant.now().minus(SENT_RETENTION))
                .executeUpdate());
        if (purged > 0) {
            log.info("Purged {} sent outbox rows older than {}", purged, SENT_RETENTION);
        }
    }

    /** Spring Cloud AWS가 배치 전송을 추적하지 않아 span을 직접 연다 */
    private TracedSend startSend(String queue, Rebuilt rebuilt) {
        Map<String, String> stored = traceHeaders(rebuilt.row());
        Observation relay = relayObservation(stored).start();
        Map<String, String> injected = new HashMap<>();
        SenderContext<Map<String, String>> sending = new SenderContext<>(Map::put);
        sending.setCarrier(injected);
        Observation send = Observation.createNotStarted("outbox.send", () -> sending, observationRegistry)
                .contextualName(queue + " send")
                .parentObservation(relay)
                .start();
        return new TracedSend(relay, send, new MessagePublisher.Outgoing(deduplicationId(rebuilt.row()),
                rebuilt.event(), injected.isEmpty() ? stored : injected));
    }

    /** 읽을 수 없는 헤더 때문에 전송이 막히지 않도록 trace만 포기한다 */
    private Map<String, String> traceHeaders(OutboxEventJpaEntity row) {
        if (row.getTraceHeaders() == null) {
            return Map.of();
        }
        try {
            return jsonMapper.readValue(row.getTraceHeaders(), TRACE_HEADERS);
        } catch (Exception e) {
            log.warn("Outbox row trace headers unreadable, sending without the trace: id={}", row.getId(), e);
            return Map.of();
        }
    }

    private static String deduplicationId(OutboxEventJpaEntity row) {
        return "outbox-" + row.getId();
    }

    private void send(OutboxEventJpaEntity row, Object event) {
        // 비동기 publisher가 현재 Observation을 부모로 삼으므로 span이 아닌 Observation을 연다
        relayObservation(traceHeaders(row))
                .observe(() -> messagePublisher.publish(row.getQueue(), deduplicationId(row), event));
    }

    private Observation relayObservation(Map<String, String> traceHeaders) {
        ReceiverContext<Map<String, String>> context = new ReceiverContext<>(Map::get);
        context.setCarrier(traceHeaders);
        return Observation.createNotStarted("outbox.relay", () -> context, observationRegistry)
                .contextualName("outbox relay");
    }

    private static void park(OutboxEventJpaEntity row, Throwable failure) {
        log.error("Outbox row rejected by the broker, parking it: id={}, queue={}", row.getId(), row.getQueue(), failure);
        row.markFailed(rootCause(failure));
    }

    private record Rebuilt(OutboxEventJpaEntity row, Object event) {
    }

    private record TracedSend(Observation relay, Observation send, MessagePublisher.Outgoing message) {

        void stop(Throwable failure) {
            if (failure != null) {
                send.error(failure);
            }
            send.stop();
            relay.stop();
        }
    }

    private static Throwable rootCause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
