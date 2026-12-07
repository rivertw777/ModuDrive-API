package com.moduDrive.file.adapter.in.warmup;

import com.moduDrive.file.adapter.in.web.dto.CommitFileUploadRequest;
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
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Lists the warmup account's drive and usage, and commits a file whose block was never uploaded, through this
 * service's own endpoints before readiness turns ready. That commit only answers needBlocks, so it writes
 * nothing but still runs the web layer, the queries and the storage-service call of a real upload.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class FileWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final UUID warmupMemberId;

    @Autowired
    FileWarmupRunner(Environment environment, @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), environment, warmupMemberId);
    }

    FileWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId) {
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.warmupMemberId = warmupMemberId;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            RestClient self = restClientBuilder
                    .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                    .build();
            for (int i = 0; i < ROUNDS; i++) {
                if (warmupMemberId == null) {
                    // An unknown member's drive is answered with a 4xx, after the same lookup.
                    list(self, UUID.randomUUID());
                    continue;
                }
                list(self, warmupMemberId);
                self.get().uri("/api/v1/files/usage")
                        .header("X_USER_ID", warmupMemberId.toString())
                        .retrieve()
                        .toBodilessEntity();
                commitUnknownBlock(self);
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    private static void list(RestClient self, UUID memberId) {
        self.get().uri("/api/v1/directories?path=/")
                .header("X_USER_ID", memberId.toString())
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { })
                .toBodilessEntity();
    }

    private void commitUnknownBlock(RestClient self) {
        CommitFileUploadRequest request = new CommitFileUploadRequest(List.of(new CommitFileUploadRequest.File(
                "/", "warmup", UUID.randomUUID(), 1L, List.of(unknownHash()))), null);
        JsonNode response = self.post().uri("/api/v1/files/commit")
                .header("X_USER_ID", warmupMemberId.toString())
                .body(request)
                .retrieve()
                .body(JsonNode.class);
        JsonNode error = response.path("data").path("results").path(0).path("error");
        // A failure, such as storage-service being down, comes back inside a 200. Stopping here keeps the
        // circuit breaker from counting a burst of failures.
        if (!error.isMissingNode()) {
            throw new IllegalStateException("Warmup commit failed with " + error.path("status"));
        }
    }

    // Two random UUIDs make the 64 hex characters of a block hash nobody has.
    private static String unknownHash() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }

    private static JdkClientHttpRequestFactory timeoutRequestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
