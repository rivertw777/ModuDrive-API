package com.moduDrive.mail.config;

import io.awspring.cloud.autoconfigure.ses.SesClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
class SesConfig {

    /** 큐의 visibility timeout 안에 끝나야 하며, SendRawEmail은 멱등하지 않아 SDK 재시도를 끈다 */
    @Bean
    SesClientCustomizer sesTimeouts() {
        return builder -> builder.overrideConfiguration(builder.overrideConfiguration().toBuilder()
                .apiCallTimeout(Duration.ofSeconds(7))
                .retryStrategy(r -> r.maxAttempts(1))
                .build());
    }
}
