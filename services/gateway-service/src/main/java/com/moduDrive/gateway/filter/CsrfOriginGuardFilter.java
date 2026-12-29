package com.moduDrive.gateway.filter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Set;

/** SameSite=Strict를 보완하며 로그인 요청도 검사한다 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class CsrfOriginGuardFilter implements WebFilter {

    private static final Set<HttpMethod> STATE_CHANGING_METHODS =
            Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);

    private final String clientUrl;

    CsrfOriginGuardFilter(@Value("${client.url}") String clientUrl) {
        this.clientUrl = clientUrl;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        if (STATE_CHANGING_METHODS.contains(request.getMethod()) && !isFromAllowedOrigin(request)) {
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }

    private boolean isFromAllowedOrigin(ServerHttpRequest request) {
        String origin = request.getHeaders().getOrigin();
        if (origin != null) {
            return origin.equals(clientUrl);
        }
        // app.example.com.attacker.example 같은 주소가 통과하지 못하도록 경로 경계까지 비교한다
        String referer = request.getHeaders().getFirst(HttpHeaders.REFERER);
        return referer != null && (referer.equals(clientUrl) || referer.startsWith(clientUrl + "/"));
    }
}
