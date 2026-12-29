package com.moduDrive.common.infrastructure.sqs;

import com.moduDrive.common.infrastructure.messaging.MessagePublisher;
import io.awspring.cloud.sqs.listener.MessageListenerContainerRegistry;
import io.awspring.cloud.sqs.listener.errorhandler.AsyncErrorHandler;
import io.awspring.cloud.sqs.listener.errorhandler.ExponentialBackoffErrorHandler;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

@AutoConfiguration
public class SqsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AsyncErrorHandler.class)
    AsyncErrorHandler<Object> deadLetteringErrorHandler(SqsAsyncClient sqsAsyncClient,
                                                        ObjectProvider<ObservationRegistry> observationRegistry) {
        // 재시도 간격은 큐의 maxReceiveCount(4)에 맞춘 1초, 2초, 4초다
        AsyncErrorHandler<Object> retry = ExponentialBackoffErrorHandler.builder()
                .initialVisibilityTimeoutSeconds(1)
                .multiplier(2)
                .maxVisibilityTimeoutSeconds(10)
                .build();
        return new DeadLetteringErrorHandler(sqsAsyncClient, retry,
                observationRegistry.getIfAvailable(() -> ObservationRegistry.NOOP));
    }

    @Bean(initMethod = "start", destroyMethod = "stop")
    QueueDepthMetrics queueDepthMetrics(SqsAsyncClient sqsAsyncClient,
                                        MessageListenerContainerRegistry containers,
                                        ObjectProvider<MeterRegistry> meterRegistry) {
        return new QueueDepthMetrics(sqsAsyncClient, containers, meterRegistry.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean(MessagePublisher.class)
    MessagePublisher sqsMessagePublisher(SqsTemplate sqsTemplate) {
        return new SqsMessagePublisher(sqsTemplate);
    }
}
