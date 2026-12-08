package com.moduDrive.gateway.warmup;

import com.moduDrive.common.api.auth.SessionCookie;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Sends requests through this gateway before readiness turns ready. Rejected ones set up the routes and the
 * session check; then, signed in as the warmup account, the pages users open and a write go through the whole
 * chain of filters to each service. The session is logged out at the end.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class GatewayWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    static final List<String> PAGES = List.of("/api/v1/auth/session", "/api/v1/member/find",
            "/api/v1/directories?path=/", "/api/v1/files/usage", "/api/v1/notifications", "/api/v1/files/recent");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    // What the infrastructure holds until someone sets the real value.
    private static final String PLACEHOLDER = "set-by-hand";
    // While services deploy together, the ones behind can be between tasks for a few seconds, so a failed
    // pass runs again. One failure per pass stays far under the circuit breaker's minimum number of calls.
    private static final RetryPolicy RETRY = RetryPolicy.builder().maxRetries(3).delay(Duration.ofSeconds(3)).build();

    private final WebClient.Builder webClientBuilder;
    private final Environment environment;
    private final String clientUrl;
    private final Map<String, String> login;
    private final String deviceId;
    private final RetryPolicy retryPolicy;

    @Autowired
    GatewayWarmupRunner(WebClient.Builder webClientBuilder, Environment environment,
                        @Value("${client.url}") String clientUrl,
                        @Value("${modudrive.warmup.email:#{null}}") String email,
                        @Value("${modudrive.warmup.password:#{null}}") String password,
                        @Value("${modudrive.warmup.device-id:#{null}}") String deviceId) {
        this(webClientBuilder, environment, clientUrl, email, password, deviceId, RETRY);
    }

    GatewayWarmupRunner(WebClient.Builder webClientBuilder, Environment environment, String clientUrl, String email,
                        String password, String deviceId, RetryPolicy retryPolicy) {
        this.retryPolicy = retryPolicy;
        this.webClientBuilder = webClientBuilder;
        this.environment = environment;
        this.clientUrl = clientUrl;
        boolean set = isSet(email) && isSet(password) && isSet(deviceId);
        this.login = set ? Map.of("email", email, "password", password) : null;
        this.deviceId = set ? deviceId : null;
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
        WebClient self = webClientBuilder
                .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                .build();
        for (int i = 0; i < ROUNDS; i++) {
            send(self.get().uri("/api/v1/files/public/{fileId}", UUID.randomUUID()));
            send(self.get().uri("/api/v1/notifications").cookie(SessionCookie.NAME, UUID.randomUUID().toString()));
        }
        Optional<String> session = login == null ? Optional.empty() : signIn(self);
        session.ifPresent(id -> {
            try {
                for (int i = 0; i < ROUNDS; i++) {
                    signedIn(self, id);
                }
            } finally {
                send(self.post().uri("/api/v1/auth/logout").header(HttpHeaders.ORIGIN, clientUrl)
                        .cookie(SessionCookie.NAME, id));
            }
        });
    }

    // Empty when the device has to be verified again, which happens once its cookie expires.
    private Optional<String> signIn(WebClient self) {
        Optional<String> session = self.post().uri("/api/v1/auth/login")
                .header(HttpHeaders.ORIGIN, clientUrl)
                .cookie(SessionCookie.DEVICE_NAME, deviceId)
                .bodyValue(login)
                // A 5xx fails the pass so it runs again, while a 4xx means the device has to be verified.
                .exchangeToMono(response -> response.statusCode().is5xxServerError()
                        ? Mono.error(new IllegalStateException("Warmup sign-in answered " + response.statusCode()))
                        : response.releaseBody().then(Mono.justOrEmpty(response.statusCode().is2xxSuccessful()
                                ? response.cookies().getFirst(SessionCookie.NAME) : null)))
                .map(ResponseCookie::getValue)
                .blockOptional(TIMEOUT);
        if (session.isEmpty()) {
            log.info("JVM warmup could not sign in, so the signed-in requests are skipped");
        }
        return session;
    }

    private void signedIn(WebClient self, String session) {
        for (String page : PAGES) {
            send(self.get().uri(page).cookie(SessionCookie.NAME, session));
        }
        // A write, for a notification and a file that don't exist, so both are answered with a 4xx.
        send(self.patch().uri("/api/v1/notifications/{id}/read", UUID.randomUUID())
                .header(HttpHeaders.ORIGIN, clientUrl).cookie(SessionCookie.NAME, session));
        send(self.get().uri("/api/v1/storage/view/{id}?fileName=warmup.txt", UUID.randomUUID())
                .cookie(SessionCookie.NAME, session));
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank() && !PLACEHOLDER.equals(value);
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
