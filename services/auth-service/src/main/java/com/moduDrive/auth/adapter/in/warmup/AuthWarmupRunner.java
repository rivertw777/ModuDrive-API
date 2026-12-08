package com.moduDrive.auth.adapter.in.warmup;

import com.moduDrive.auth.adapter.in.web.dto.LoginRequest;
import com.moduDrive.common.api.auth.SessionCookie;
import com.moduDrive.common.api.dto.auth.ValidateSessionRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

/**
 * Sends logins and session checks to this service's own endpoints before readiness turns ready, so the first
 * real login and request don't pay for class loading in the web layer, the device lookup, the attempt counter,
 * the session store and the member-service call.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class AuthWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    // While services deploy together, member-service can be between tasks for a few seconds, so a failed
    // pass runs again. One failure per pass stays far under the circuit breaker's minimum number of calls.
    static final RetryPolicy RETRY = RetryPolicy.builder().maxRetries(3).delay(Duration.ofSeconds(3)).build();

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final RetryPolicy retryPolicy;

    @Autowired
    AuthWarmupRunner(Environment environment) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), environment, RETRY);
    }

    AuthWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, RetryPolicy retryPolicy) {
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.retryPolicy = retryPolicy;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            new RetryTemplate(retryPolicy).invoke(this::warmUp);
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    private void warmUp() {
        RestClient self = restClientBuilder
                .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                .build();
        for (int i = 0; i < ROUNDS; i++) {
            self.post().uri("/api/v1/auth/login")
                    .cookie(SessionCookie.DEVICE_NAME, UUID.randomUUID().toString())
                    .body(new LoginRequest(unknownEmail(), "warmup-password"))
                    .retrieve()
                    // The unknown email is answered with a 4xx. A 5xx throws, so member-service being down
                    // stops here and the circuit breaker doesn't count a burst of failures.
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { })
                    .toBodilessEntity();
            // The check the gateway makes on every request, for a session that doesn't exist.
            self.post().uri("/internal/v1/auth/sessions/validate")
                    .body(new ValidateSessionRequest(UUID.randomUUID().toString(), true))
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { })
                    .toBodilessEntity();
        }
    }

    // A new address each time, because the attempt counter would lock one address out after a few
    // restarts. Its key expires with the counter's window, and .invalid can never be a real member.
    private static String unknownEmail() {
        return "warmup-" + UUID.randomUUID() + "@modudrive.invalid";
    }

    private static JdkClientHttpRequestFactory timeoutRequestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
