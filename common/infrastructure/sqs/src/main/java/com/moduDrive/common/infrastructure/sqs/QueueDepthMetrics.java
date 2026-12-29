package com.moduDrive.common.infrastructure.sqs;

import io.awspring.cloud.sqs.listener.AbstractMessageListenerContainer;
import io.awspring.cloud.sqs.listener.MessageListenerContainerRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 소비자는 DLQ를 보지 않으므로 직접 폴링한다 */
@Slf4j
class QueueDepthMetrics {

    static final String METER_NAME = "modudrive.dlq.messages";
    static final String QUEUE_METER_NAME = "modudrive.queue.messages";
    // 알림 평가가 1분 간격이라 더 자주 조회해도 API 호출만 늘어난다
    private static final int INTERVAL_SECONDS = 30;

    private final SqsAsyncClient sqsAsyncClient;
    private final MessageListenerContainerRegistry containers;
    private final MeterRegistry meterRegistry;
    private final RedrivePolicy.Cache redrivePolicies;
    private final Map<String, String> queueUrls = new ConcurrentHashMap<>();
    private final Map<String, String> deadLetterQueueUrls = new ConcurrentHashMap<>();
    private MultiGauge messages;
    private MultiGauge queueMessages;
    private ScheduledExecutorService executor;

    QueueDepthMetrics(SqsAsyncClient sqsAsyncClient, MessageListenerContainerRegistry containers,
                           MeterRegistry meterRegistry) {
        this.sqsAsyncClient = sqsAsyncClient;
        this.containers = containers;
        this.meterRegistry = meterRegistry;
        this.redrivePolicies = new RedrivePolicy.Cache(sqsAsyncClient);
    }

    void start() {
        if (meterRegistry == null) {
            return;
        }
        messages = MultiGauge.builder(METER_NAME)
                .description("Messages parked in a consumed queue's dead letter queue")
                .register(meterRegistry);
        queueMessages = MultiGauge.builder(QUEUE_METER_NAME)
                .description("Messages waiting in a consumed queue, not yet received (in-flight and delayed left out)")
                .register(meterRegistry);
        // SQS 호출이 블로킹이라 Boot의 공용 스케줄러를 쓰지 않는다
        executor = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("queue-metrics").factory());
        // 기동 직후에는 리스너 컨테이너가 아직 등록되지 않았을 수 있다
        executor.scheduleWithFixedDelay(() -> {
            try {
                refresh();
            } catch (Exception e) {
                // 예외가 빠져나가면 이후 실행이 모두 취소된다
                log.error("Queue metrics tick failed", e);
            }
        }, INTERVAL_SECONDS, INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    void refresh() {
        List<MultiGauge.Row<?>> rows = new ArrayList<>();
        List<MultiGauge.Row<?>> queueRows = new ArrayList<>();
        for (String queue : consumedQueues()) {
            try {
                rows.add(MultiGauge.Row.of(Tags.of("queue", queue), deadLetterCount(queue)));
            } catch (Exception e) {
                log.warn("Couldn't read the DLQ of {}", queue, e);
            }
            try {
                queueRows.add(MultiGauge.Row.of(Tags.of("queue", queue), count(queueUrl(queue))));
            } catch (Exception e) {
                log.warn("Couldn't read the depth of {}", queue, e);
            }
        }
        messages.register(rows, true);
        queueMessages.register(queueRows, true);
    }

    private List<String> consumedQueues() {
        return containers.getListenerContainers().stream()
                .filter(AbstractMessageListenerContainer.class::isInstance)
                .flatMap(container -> ((AbstractMessageListenerContainer<?, ?, ?>) container).getQueueNames().stream())
                .distinct()
                .toList();
    }

    private long deadLetterCount(String queue) {
        return count(deadLetterQueueUrls.computeIfAbsent(queue, q -> {
            String deadLetterQueue = redrivePolicies.get(queueUrl(q)).join().deadLetterQueueOr(q);
            return sqsAsyncClient.getQueueUrl(r -> r.queueName(deadLetterQueue)).join().queueUrl();
        }));
    }

    private String queueUrl(String queue) {
        return queueUrls.computeIfAbsent(queue, q -> sqsAsyncClient.getQueueUrl(r -> r.queueName(q)).join().queueUrl());
    }

    private long count(String url) {
        return Long.parseLong(sqsAsyncClient
                .getQueueAttributes(r -> r.queueUrl(url)
                        .attributeNames(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES))
                .join().attributes().get(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES));
    }
}
