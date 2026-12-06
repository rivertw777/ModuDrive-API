package com.moduDrive.gateway.security;

import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.common.core.web.GlobalExceptionHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuple2;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class CustomAuthenticationEntryPoint implements ServerAuthenticationEntryPoint {

    private final JsonMapper jsonMapper;

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException ex) {
        Tuple2<String, String> authError = AuthErrorAttributeUtils.getAuthErrorAttribute(exchange);
        // 401, or 503/504 when auth-service couldn't be asked (SessionAuthenticationManager).
        HttpStatus status = HttpStatus.valueOf(authError.getT1());

        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        if (status == HttpStatus.SERVICE_UNAVAILABLE) {
            response.getHeaders().set(HttpHeaders.RETRY_AFTER, GlobalExceptionHandler.RETRY_AFTER_SECONDS);
        }
        try {
            byte[] body = jsonMapper.writeValueAsBytes(ApiResponse.error(status, authError.getT2()));
            return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
        } catch (JacksonException e) {
            return Mono.error(e);
        }
    }
}
