package com.moduDrive.gateway.config;

import com.moduDrive.common.core.web.GlobalExceptionHandler;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Fails the call on a 503 so the route circuit counts it, unless marked {@code X-Dependency-Unavailable}. */
class UnmarkedServiceUnavailableFilter implements GatewayFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange).then(Mono.defer(() -> {
            ServerHttpResponse response = exchange.getResponse();
            if (HttpStatus.SERVICE_UNAVAILABLE.equals(response.getStatusCode())
                    && !response.getHeaders().containsHeader(GlobalExceptionHandler.DEPENDENCY_UNAVAILABLE_HEADER)) {
                return Mono.error(new ServiceUnavailableResponseException());
            }
            return Mono.empty();
        }));
    }

    public static class ServiceUnavailableResponseException extends RuntimeException {

        ServiceUnavailableResponseException() {
            super("503 from the service", null, false, false);
        }
    }
}
