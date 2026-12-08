package com.moduDrive.storage.adapter.in.warmup;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Uploads a new block the way the browser does and opens and downloads one of the warmup account's files,
 * through this service's own endpoints, before readiness turns ready. The block is never committed, so the
 * hourly sweep of uncommitted uploads removes it.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class StorageWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    static final int UPLOADS = 3;
    // While services deploy together, file-service can be between tasks for a few seconds, so a failed
    // pass runs again. One failure per pass stays far under the circuit breaker's minimum number of calls.
    static final RetryPolicy RETRY = RetryPolicy.builder().maxRetries(3).delay(Duration.ofSeconds(3)).build();
    private static final int BLOCK_BYTES = 1024;

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final RetryPolicy retryPolicy;
    private final UUID warmupMemberId;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    StorageWarmupRunner(Environment environment, @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), environment, warmupMemberId, RETRY);
    }

    StorageWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId,
                        RetryPolicy retryPolicy) {
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.retryPolicy = retryPolicy;
        this.warmupMemberId = warmupMemberId;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Every call here works on an account's blocks and files, so there is nothing to do without one.
        if (warmupMemberId == null) {
            return;
        }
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
        RestClient anonymous = restClientBuilder
                .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                .build();
        RestClient me = anonymous.mutate().defaultHeader("X_USER_ID", warmupMemberId.toString()).build();
        for (int i = 0; i < UPLOADS; i++) {
            upload(me, anonymous);
        }
        JsonNode file = anyFile(me);
        for (int i = 0; i < ROUNDS && file != null; i++) {
            String fileId = file.path("fileId").asString();
            me.get().uri("/api/v1/storage/view/{id}?fileName={name}", fileId, file.path("name").asString())
                    .retrieve().toBodilessEntity();
            String token = me.post().uri("/api/v1/storage/archive").body(Map.of("fileIds", List.of(fileId)))
                    .retrieve().body(JsonNode.class).path("data").path("token").asString();
            anonymous.get().uri("/api/v1/storage/public/archive/{token}", token).retrieve().toBodilessEntity();
        }
    }

    private void upload(RestClient me, RestClient anonymous) {
        byte[] block = new byte[BLOCK_BYTES];
        random.nextBytes(block);
        byte[] digest = sha256(block);
        String hash = HexFormat.of().formatHex(digest);
        String url = me.post().uri("/api/v1/storage/blocks/upload-urls")
                .body(Map.of("blocks", List.of(Map.of("hash", hash, "size", block.length))))
                .retrieve().body(JsonNode.class).path("data").path("urls").path(0).asString();
        anonymous.put().uri(URI.create(url))
                .header("x-amz-checksum-sha256", Base64.getEncoder().encodeToString(digest))
                .header("If-None-Match", "*")
                .body(block)
                .retrieve()
                .toBodilessEntity();
        anonymous.post().uri("/internal/storage/blocks/uploaded")
                .body(Map.of("ownerId", warmupMemberId, "hashes", List.of(hash)))
                .retrieve()
                .toBodilessEntity();
    }

    // Asked of file-service, which owns the files. Null when the drive has no uploaded file yet.
    private JsonNode anyFile(RestClient me) {
        JsonNode content = me.get()
                .uri(environment.getRequiredProperty("clients.file-service.url") + "/api/v1/directories?path=/")
                .retrieve().body(JsonNode.class).path("data").path("content");
        for (JsonNode entry : content) {
            if (!entry.path("directory").asBoolean() && "UPLOADED".equals(entry.path("status").asString())) {
                return entry;
            }
        }
        log.info("JVM warmup found no uploaded file to open");
        return null;
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JdkClientHttpRequestFactory timeoutRequestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
