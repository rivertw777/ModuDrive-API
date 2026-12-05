package com.moduDrive.gateway.security;

import com.moduDrive.common.api.auth.SessionCookie;
import com.moduDrive.gateway.exception.AuthExceptionCase;
import org.springframework.http.HttpCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.server.authentication.ServerAuthenticationConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
class SessionAuthenticationConverter implements ServerAuthenticationConverter {

    /** Sent on polling requests so they don't restart the idle timeout. */
    static final String BACKGROUND_REQUEST_HEADER = "X-Background-Request";

    @Override
    public Mono<Authentication> convert(ServerWebExchange exchange) {
        HttpCookie sessionCookie = exchange.getRequest().getCookies().getFirst(SessionCookie.NAME);
        if (sessionCookie == null || sessionCookie.getValue().isBlank()) {
            AuthErrorAttributeUtils.setAuthErrorAttribute(exchange, AuthExceptionCase.NO_SESSION);
            return Mono.empty();
        }

        boolean touch = !"true".equalsIgnoreCase(
                exchange.getRequest().getHeaders().getFirst(BACKGROUND_REQUEST_HEADER));
        return Mono.just(new SessionAuthenticationToken(sessionCookie.getValue(), touch));
    }
}
