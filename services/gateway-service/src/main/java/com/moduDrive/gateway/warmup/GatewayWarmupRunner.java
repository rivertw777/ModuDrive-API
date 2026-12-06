package com.moduDrive.gateway.warmup;

import com.moduDrive.common.api.auth.SessionCookie;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

/**
 * Sends requests through this gateway before readiness turns ready: one routed to a service and one with a
 * session cookie to check. Both are rejected, but the route, the filters and the auth client are set up.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class GatewayWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final WebClient.Builder webClientBuilder;
    private final Environment environment;

    GatewayWarmupRunner(WebClient.Builder webClientBuilder, Environment environment) {
        this.webClientBuilder = webClientBuilder;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            WebClient self = webClientBuilder
                    .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                    .build();
            for (int i = 0; i < ROUNDS; i++) {
                send(self.get().uri("/api/v1/files/public/{fileId}", UUID.randomUUID()));
                send(self.get().uri("/api/v1/notifications").cookie(SessionCookie.NAME, UUID.randomUUID().toString()));
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    // A 5xx means a service behind isn't up yet. Stopping at the first one keeps the route's circuit
    // breaker from counting a burst of failures.
    private static void send(WebClient.RequestHeadersSpec<?> request) {
        request.exchangeToMono(response -> response.statusCode().is5xxServerError()
                        ? Mono.error(new IllegalStateException("Warmup request answered " + response.statusCode()))
                        : response.releaseBody())
                .block(TIMEOUT);
    }
}
