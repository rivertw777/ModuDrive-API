package com.moduDrive.gateway.filter;

import io.micrometer.tracing.handler.TracingObservationHandler.TracingContext;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/** 응답을 커밋하는 스레드에 span이 없을 수 있어 서버 observation에서 읽는다 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class TraceIdResponseFilter implements WebFilter {

    static final String HEADER_TRACE_ID = "X-Trace-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        exchange.getResponse().beforeCommit(() -> {
            ServerRequestObservationContext.findCurrent(exchange.getAttributes())
                    .map(context -> context.<TracingContext>get(TracingContext.class))
                    .map(TracingContext::getSpan)
                    .ifPresent(span -> exchange.getResponse().getHeaders().set(HEADER_TRACE_ID, span.context().traceId()));
            return Mono.empty();
        });
        return chain.filter(exchange);
    }
}
