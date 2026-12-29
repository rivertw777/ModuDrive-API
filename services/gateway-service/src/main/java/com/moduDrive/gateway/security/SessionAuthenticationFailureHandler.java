package com.moduDrive.gateway.security;

import com.moduDrive.gateway.exception.AuthExceptionCase;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.WebFilterExchange;
import org.springframework.security.web.server.authentication.ServerAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** 공개 경로가 계속 동작하도록 만료된 세션은 익명으로 넘긴다 */
@Component
class SessionAuthenticationFailureHandler implements ServerAuthenticationFailureHandler {

    @Override
    public Mono<Void> onAuthenticationFailure(WebFilterExchange webFilterExchange, AuthenticationException exception) {
        if (exception instanceof SessionAuthenticationException e) {
            AuthErrorAttributeUtils.setAuthErrorAttribute(webFilterExchange.getExchange(), e.getStatus(), e.getMessage());
        } else {
            AuthErrorAttributeUtils.setAuthErrorAttribute(webFilterExchange.getExchange(), AuthExceptionCase.UNAUTHORIZED);
        }
        return webFilterExchange.getChain().filter(webFilterExchange.getExchange());
    }
}
