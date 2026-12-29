package com.moduDrive.common.infrastructure.messaging.outbox;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.Map;

/** 호출자의 트랜잭션에 참여해 이벤트가 비즈니스 변경과 함께 커밋되거나 롤백된다 */
public class OutboxEventRecorder {

    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;
    private final JsonMapper jsonMapper;
    private final Tracer tracer;
    private final Propagator propagator;

    OutboxEventRecorder(EntityManager entityManager, TransactionTemplate transactionTemplate,
                        JsonMapper jsonMapper, Tracer tracer, Propagator propagator) {
        this.entityManager = entityManager;
        this.transactionTemplate = transactionTemplate;
        this.jsonMapper = jsonMapper;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    public void record(String queue, Object event) {
        Map<String, String> traceHeaders = new HashMap<>();
        Span span = tracer.currentSpan();
        if (span != null) {
            propagator.inject(span.context(), traceHeaders, Map::put);
        }
        OutboxEventJpaEntity row = new OutboxEventJpaEntity(queue, event.getClass().getName(),
                jsonMapper.writeValueAsString(event), jsonMapper.writeValueAsString(traceHeaders));
        transactionTemplate.executeWithoutResult(status -> entityManager.persist(row));
    }
}
