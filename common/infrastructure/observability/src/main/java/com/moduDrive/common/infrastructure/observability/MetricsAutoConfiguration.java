package com.moduDrive.common.infrastructure.observability;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/** ObservabilityAutoConfiguration과 달리 WebFlux인 gateway에도 적용된다 */
@AutoConfiguration
public class MetricsAutoConfiguration {

    @Bean
    MemoryMetrics memoryMetrics() {
        return new MemoryMetrics();
    }
}
