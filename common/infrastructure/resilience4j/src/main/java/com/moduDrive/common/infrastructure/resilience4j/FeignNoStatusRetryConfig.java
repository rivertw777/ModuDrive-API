package com.moduDrive.common.infrastructure.resilience4j;

import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.cloud.openfeign.clientconfig.HttpClient5FeignConfiguration.HttpClientBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Stops Feign's Apache client from resending a 503/429 after its {@code Retry-After} on its own.
 * Retries belong to Resilience4j. IO-error retries (a stale pooled connection) stay as they are. */
@Configuration
@ConditionalOnClass(HttpClientBuilderCustomizer.class)
public class FeignNoStatusRetryConfig {

    @Bean
    HttpClientBuilderCustomizer noStatusRetry() {
        return builder -> builder.setRetryStrategy(new DefaultHttpRequestRetryStrategy() {
            @Override
            public boolean retryRequest(HttpResponse response, int execCount, HttpContext context) {
                return false;
            }
        });
    }
}
