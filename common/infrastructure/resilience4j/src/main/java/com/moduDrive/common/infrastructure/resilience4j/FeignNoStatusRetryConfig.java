package com.moduDrive.common.infrastructure.resilience4j;

import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.cloud.openfeign.clientconfig.HttpClient5FeignConfiguration.HttpClientBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 재시도는 Resilience4j가 맡으므로 Feign의 Apache 클라이언트가 503과 429를 다시 보내지 않게 한다 */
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
