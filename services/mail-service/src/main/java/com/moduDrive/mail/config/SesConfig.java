package com.moduDrive.mail.config;

import io.awspring.cloud.autoconfigure.ses.SesClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
class SesConfig {

    /** Caps a send inside the queues' visibility timeout. No SDK retries: SendRawEmail isn't idempotent. */
    @Bean
    SesClientCustomizer sesTimeouts() {
        return builder -> builder.overrideConfiguration(builder.overrideConfiguration().toBuilder()
                .apiCallTimeout(Duration.ofSeconds(7))
                .retryStrategy(r -> r.maxAttempts(1))
                .build());
    }
}
