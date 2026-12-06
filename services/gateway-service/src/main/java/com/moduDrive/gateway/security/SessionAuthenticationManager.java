package com.moduDrive.gateway.security;

import com.moduDrive.common.api.dto.auth.ValidateSessionRequest;
import com.moduDrive.common.api.dto.auth.ValidateSessionResponse;
import com.moduDrive.common.infrastructure.resilience4j.CircuitBreakerExceptionCase;
import com.moduDrive.gateway.client.AuthClient;
import com.moduDrive.gateway.exception.AuthExceptionCase;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * Every failure becomes a {@link SessionAuthenticationException}, or it escapes as a 500. If auth-service
 * couldn't be asked the answer is 503/504, never a 401 that would log every user out.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class SessionAuthenticationManager implements ReactiveAuthenticationManager {

    private final AuthClient authClient;
    private final JsonMapper jsonMapper;
    private final SessionCheckCache sessionCheckCache;

    /** Only checks that restart the idle timeout are cached. */
    @Override
    public Mono<Authentication> authenticate(Authentication authentication) {
        SessionAuthenticationToken token = (SessionAuthenticationToken) authentication;

        Mono<Authentication> check = Mono.defer(() -> check(token));
        return token.touch()
                ? sessionCheckCache.get(token.getCredentials(), check)
                : sessionCheckCache.getWithoutCaching(token.getCredentials(), check);
    }

    private Mono<Authentication> check(SessionAuthenticationToken token) {
        return authClient.validateSession(new ValidateSessionRequest(token.getCredentials(), token.touch()))
                .flatMap(apiResponse -> {
                    ValidateSessionResponse authData = apiResponse.getData();
                    if (authData == null) {
                        return Mono.error(new SessionAuthenticationException(AuthExceptionCase.UNAUTHORIZED));
                    }
                    return Mono.just(authenticated(authData.memberId(), authData.memberRoles()));
                })
                .onErrorMap(WebClientResponseException.class, this::fromAuthServiceResponse)
                // Open circuit, timeout, connect failure: auth-service didn't answer.
                .onErrorMap(e -> !(e instanceof AuthenticationException), e -> {
                    log.warn("Session check failed, auth-service unavailable: {}", e.toString());
                    return new SessionAuthenticationException(unavailable(e));
                });
    }

    private static CircuitBreakerExceptionCase unavailable(Throwable e) {
        if (e instanceof CallNotPermittedException) {
            return CircuitBreakerExceptionCase.SERVICE_IS_OPEN;
        }
        if (e instanceof TimeoutException) {
            return CircuitBreakerExceptionCase.CONNECTION_TIMEOUT;
        }
        return CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE;
    }

    private static Authentication authenticated(String memberId, List<String> memberRoles) {
        List<GrantedAuthority> authorities = memberRoles.stream()
                .filter(role -> role != null && !role.isBlank())
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(role))
                .toList();
        return UsernamePasswordAuthenticationToken.authenticated(memberId, null, authorities);
    }

    private SessionAuthenticationException fromAuthServiceResponse(WebClientResponseException e) {
        if (!e.getStatusCode().is4xxClientError()) {
            log.warn("Session check failed, auth-service HTTP {}", e.getStatusCode());
            return new SessionAuthenticationException(e.getStatusCode().value() == 504
                    ? CircuitBreakerExceptionCase.CONNECTION_TIMEOUT
                    : CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE);
        }
        try {
            String message = jsonMapper.readTree(e.getResponseBodyAsString())
                    .path("message").asString(AuthExceptionCase.UNAUTHORIZED.getMessage());
            return new SessionAuthenticationException(AuthExceptionCase.UNAUTHORIZED.getHttpStatus().name(), message);
        } catch (JacksonException parseFailure) {
            log.error("Couldn't parse auth-service error body, HTTP {}", e.getStatusCode(), parseFailure);
            return new SessionAuthenticationException(AuthExceptionCase.UNAUTHORIZED);
        }
    }
}
