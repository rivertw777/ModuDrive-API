package com.moduDrive.gateway.client;

import com.moduDrive.common.api.dto.auth.ValidateSessionRequest;
import com.moduDrive.common.api.dto.auth.ValidateSessionResponse;
import com.moduDrive.common.core.web.ApiResponse;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import io.github.resilience4j.reactor.timelimiter.TimeLimiterOperator;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class AuthClient {

    private final WebClient authWebClient;
    // 같은 서비스이므로 auth-service 라우트와 서킷을 공유한다
    private final CircuitBreaker circuitBreaker;
    // 모든 요청이 기다리는 확인이라 라우트 기본값 15초는 너무 길다
    private final TimeLimiter timeLimiter;

    public AuthClient(WebClient authWebClient,
                      CircuitBreakerRegistry circuitBreakerRegistry,
                      TimeLimiterRegistry timeLimiterRegistry) {
        this.authWebClient = authWebClient;
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("authServiceCircuitBreaker");
        this.timeLimiter = timeLimiterRegistry.timeLimiter("authSessionTimeLimiter");
    }

    public Mono<ApiResponse<ValidateSessionResponse>> validateSession(ValidateSessionRequest request) {
        return authWebClient.post()
                .uri("/internal/v1/auth/sessions/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<ValidateSessionResponse>>() {})
                // 연결과 응답을 합친 시간을 제한한다
                .transformDeferred(TimeLimiterOperator.of(timeLimiter))
                .transformDeferred(CircuitBreakerOperator.of(circuitBreaker));
    }
}
