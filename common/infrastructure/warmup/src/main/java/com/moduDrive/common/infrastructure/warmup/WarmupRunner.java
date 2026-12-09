package com.moduDrive.common.infrastructure.warmup;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Sends requests to the service's own endpoints before readiness turns ready, which Spring Boot holds back
 * until every ApplicationRunner returns, so the first real requests don't pay for class loading.
 */
@Slf4j
public abstract class WarmupRunner implements ApplicationRunner {

    public static final int ROUNDS = 10;
    // While services deploy together, a service called can be between tasks for a few seconds, so a failed
    // pass runs again. One failure per pass stays far under the circuit breaker's minimum number of calls.
    public static final RetryPolicy RETRY = RetryPolicy.builder().maxRetries(3).delay(Duration.ofSeconds(3)).build();
    // For a runner that calls nothing but itself, where a failed pass would fail the same way again.
    public static final RetryPolicy NO_RETRY = RetryPolicy.withMaxRetries(0);
    public static final Duration TIMEOUT = Duration.ofSeconds(10);
    // What the infrastructure holds until someone sets the real value.
    private static final String PLACEHOLDER = "set-by-hand";

    private final RetryPolicy retryPolicy;

    protected WarmupRunner(RetryPolicy retryPolicy) {
        this.retryPolicy = retryPolicy;
    }

    /** One pass. Throwing stops it, and the pass runs again from the start. */
    protected abstract void warmUp();

    @Override
    public final void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            new RetryTemplate(retryPolicy).invoke(this::warmUp);
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    public static RestClient.Builder restClientBuilder() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(TIMEOUT);
        return RestClient.builder().requestFactory(factory);
    }

    protected static RestClient self(RestClient.Builder builder, Environment environment) {
        return builder.baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port")).build();
    }

    // A 4xx is an answer the warmup can live with. A 5xx throws, so a service that isn't up yet stops the
    // pass at the first call and the circuit breakers don't count a burst of failures.
    protected static void send(RestClient.RequestHeadersSpec<?> request) {
        request.retrieve().onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { }).toBodilessEntity();
    }

    protected static boolean isSet(String value) {
        return value != null && !value.isBlank() && !PLACEHOLDER.equals(value);
    }
}
