package com.moduDrive.gateway.config;

import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.GatewayFilterSpec;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Set;

@RequiredArgsConstructor
@Configuration
class RouteConfig {

    private final Environment env;

    @Bean
    public RouteLocator gatewayRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("member-service", r -> r.path("/api/v1/member/**")
                        .filters(f -> addCircuitBreaker(f, "memberServiceCircuitBreaker"))
                        .uri(url("member-service")))
                .route("auth-service", r -> r.path("/api/v1/auth/**")
                        .filters(f -> addCircuitBreaker(f, "authServiceCircuitBreaker"))
                        .uri(url("auth-service")))
                .route("file-service", r -> r.path("/api/v1/files/**", "/api/v1/directories/**")
                        .filters(f -> addCircuitBreaker(f, "fileServiceCircuitBreaker"))
                        .uri(url("file-service")))
                // Upload URLs make no S3 call, so read-path 503s shouldn't open their circuit.
                // Before the catch-all, because routes match in order.
                .route("storage-service-upload-urls", r -> r.path("/api/v1/storage/blocks/**")
                        .filters(f -> addCircuitBreaker(f, "storageServiceUploadUrlsCircuitBreaker"))
                        .uri(url("storage-service")))
                .route("storage-service", r -> r.path("/api/v1/storage/**")
                        .filters(f -> addCircuitBreaker(f, "storageServiceCircuitBreaker"))
                        .uri(url("storage-service")))
                .route("notification-service", r -> r.path("/api/v1/notifications/**")
                        .filters(f -> addCircuitBreaker(f, "notificationServiceCircuitBreaker"))
                        .uri(url("notification-service")))
                .build();
    }

    private String url(String service) {
        return env.getRequiredProperty("clients." + service + ".url");
    }

    // 502/504 and unmarked 503s count as circuit failures. Order 1, inside the circuit filter's 0.
    private GatewayFilterSpec addCircuitBreaker(GatewayFilterSpec filterSpec, String circuitBreakerName) {
        return filterSpec.circuitBreaker(c -> c.setName(circuitBreakerName)
                        .setStatusCodes(Set.of("502", "504"))
                        .setFallbackUri("forward:/fallback/default"))
                .filter(new UnmarkedServiceUnavailableFilter(), 1);
    }

}
