package com.moduDrive.common.infrastructure.observability;

import io.awspring.cloud.autoconfigure.AwsSyncClientCustomizer;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.awssdk.v2_2.AwsSdkTelemetry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.opentelemetry.autoconfigure.OpenTelemetrySdkAutoConfiguration;
import org.springframework.context.annotation.Bean;
import software.amazon.awssdk.core.client.builder.SdkClientBuilder;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;

/**
 * 서비스의 customizer는 {@code overrideConfiguration().toBuilder()}를
 * 확장해야 하며, 람다 오버로드는 이 인터셉터를 지운다
 */
@AutoConfiguration(after = OpenTelemetrySdkAutoConfiguration.class)
@ConditionalOnClass(name = {"io.awspring.cloud.autoconfigure.AwsSyncClientCustomizer",
        "io.opentelemetry.instrumentation.awssdk.v2_2.AwsSdkTelemetry"})
@ConditionalOnBean(OpenTelemetry.class)
public class AwsSdkTracingAutoConfiguration {

    @Bean
    AwsSyncClientCustomizer awsSdkTracing(OpenTelemetry openTelemetry) {
        ExecutionInterceptor interceptor = AwsSdkTelemetry.create(openTelemetry).createExecutionInterceptor();

        return builder -> {
            if (builder instanceof SdkClientBuilder<?, ?> client) {
                client.overrideConfiguration(client.overrideConfiguration().toBuilder()
                        .addExecutionInterceptor(interceptor).build());
            }
        };
    }
}
