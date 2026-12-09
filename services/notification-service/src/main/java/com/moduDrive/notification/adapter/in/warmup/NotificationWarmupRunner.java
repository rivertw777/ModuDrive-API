package com.moduDrive.notification.adapter.in.warmup;

import com.moduDrive.common.infrastructure.warmup.Warmup;
import com.moduDrive.common.infrastructure.warmup.WarmupRunner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Lists the warmup account's notifications through this service's own endpoint, so the first real list doesn't
 * pay for class loading in the web layer and the first query. Without the account an unknown member's empty
 * list still runs the query.
 */
@Warmup
class NotificationWarmupRunner extends WarmupRunner {

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final UUID recipientId;

    @Autowired
    NotificationWarmupRunner(Environment environment,
                             @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this(restClientBuilder(), environment, warmupMemberId, NO_RETRY);
    }

    NotificationWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId,
                             RetryPolicy retryPolicy) {
        super(retryPolicy);
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.recipientId = warmupMemberId != null ? warmupMemberId : UUID.randomUUID();
    }

    @Override
    protected void warmUp() {
        RestClient self = self(restClientBuilder, environment);
        for (int i = 0; i < ROUNDS; i++) {
            self.get().uri("/api/v1/notifications").header("X_USER_ID", recipientId.toString())
                    .retrieve().toBodilessEntity();
            // Marking one read, for a notification that doesn't exist, so it is answered with a 4xx.
            send(self.patch().uri("/api/v1/notifications/{id}/read", UUID.randomUUID())
                    .header("X_USER_ID", recipientId.toString()));
        }
    }
}
