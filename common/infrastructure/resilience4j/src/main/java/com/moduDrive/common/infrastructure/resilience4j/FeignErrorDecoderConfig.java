package com.moduDrive.common.infrastructure.resilience4j;

import feign.codec.ErrorDecoder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(ErrorDecoder.class)
public class FeignErrorDecoderConfig {

    @Bean
    ErrorDecoder dependencyUnavailableErrorDecoder() {
        return new DependencyUnavailableErrorDecoder();
    }
}
