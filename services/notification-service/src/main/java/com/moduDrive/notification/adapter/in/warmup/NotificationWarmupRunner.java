package com.moduDrive.notification.adapter.in.warmup;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

/**
 * Lists the warmup account's notifications through this service's own endpoint before readiness turns ready,
 * so the first real list doesn't pay for class loading in the web layer and the first query. Without the
 * account an unknown member's empty list still runs the query.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class NotificationWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final UUID recipientId;

    @Autowired
    NotificationWarmupRunner(Environment environment,
                             @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), environment, warmupMemberId);
    }

    NotificationWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId) {
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.recipientId = warmupMemberId != null ? warmupMemberId : UUID.randomUUID();
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            RestClient self = restClientBuilder
                    .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                    .build();
            for (int i = 0; i < ROUNDS; i++) {
                self.get().uri("/api/v1/notifications")
                        .header("X_USER_ID", recipientId.toString())
                        .retrieve()
                        .toBodilessEntity();
                // Marking one read, for a notification that doesn't exist, so it is answered with a 4xx.
                self.patch().uri("/api/v1/notifications/{id}/read", UUID.randomUUID())
                        .header("X_USER_ID", recipientId.toString())
                        .retrieve()
                        .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { })
                        .toBodilessEntity();
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    private static JdkClientHttpRequestFactory timeoutRequestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
