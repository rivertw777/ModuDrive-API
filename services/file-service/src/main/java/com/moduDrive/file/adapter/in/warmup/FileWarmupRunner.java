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
 * Goes through what users do with their drive, on the warmup account, before readiness turns ready: the
 * lists, then a real upload of a new block, opening, downloading, renaming, starring, sharing and deleting
 * that file. The file is purged at the end, so the account keeps only what it had.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class FileWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    static final int UPLOADS = 3;
    private static final int BLOCK_BYTES = 1024;

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final UUID warmupMemberId;
    private final String shareEmail;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    FileWarmupRunner(Environment environment,
                     @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId,
                     @Value("${modudrive.warmup.share-email:#{null}}") String shareEmail) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), environment, warmupMemberId, shareEmail);
    }

    FileWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId,
                     String shareEmail) {
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.warmupMemberId = warmupMemberId;
        // The infrastructure keeps a placeholder until someone sets a real address.
        this.shareEmail = shareEmail != null && shareEmail.contains("@") ? shareEmail : null;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            RestClient self = restClientBuilder
                    .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                    .build();
            if (warmupMemberId == null) {
                for (int i = 0; i < ROUNDS; i++) {
                    // An unknown member's drive is answered with a 4xx, after the same lookup.
                    send(self.get().uri("/api/v1/directories?path=/").header("X_USER_ID", UUID.randomUUID().toString()));
                }
            } else {
                RestClient me = self.mutate().defaultHeader("X_USER_ID", warmupMemberId.toString()).build();
                for (int i = 0; i < ROUNDS; i++) {
                    readLists(me);
                }
                String storage = environment.getRequiredProperty("clients.storage-service.url");
                for (int i = 0; i < UPLOADS; i++) {
                    // One invite mail per start is enough to load the sharing path.
                    uploadAndRemove(me, self, storage, i == 0 && shareEmail != null);
                }
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    private static void readLists(RestClient me) {
        for (String uri : List.of("/api/v1/directories?path=/", "/api/v1/files/usage", "/api/v1/files/recent",
                "/api/v1/files/favorites", "/api/v1/files/shared-with-me", "/api/v1/files/trash",
                "/api/v1/files/search?query=warmup")) {
            send(me.get().uri(uri));
        }
    }

    private void uploadAndRemove(RestClient me, RestClient anonymous, String storage, boolean share) {
        String name = "warmup-" + UUID.randomUUID() + ".txt";
        byte[] block = new byte[BLOCK_BYTES];
        random.nextBytes(block);
        String hash = HexFormat.of().formatHex(sha256(block));

        send(me.post().uri("/api/v1/files/batch").body(Map.of(
                "path", "/", "items", List.of(Map.of("relativePath", name, "directory", false, "size", BLOCK_BYTES)))));
        CommitFileUploadRequest commit = new CommitFileUploadRequest(List.of(new CommitFileUploadRequest.File(
                "/", name, UUID.randomUUID(), (long) BLOCK_BYTES, List.of(hash))), null);
        if (commitResult(me, commit).path("needBlocks").isMissingNode()) {
            throw new IllegalStateException("Warmup commit did not ask for the new block");
        }
        putBlock(me, anonymous, storage, hash, block);
        UUID fileId = UUID.fromString(commitResult(me, commit).path("fileId").asString());
        try {
            useFile(me, anonymous, storage, fileId, name, share);
        } finally {
            send(me.delete().uri("/api/v1/files/{id}", fileId));
            send(me.get().uri("/api/v1/files/trash"));
            send(me.delete().uri("/api/v1/files/{id}/purge", fileId));
        }
    }

    private void useFile(RestClient me, RestClient anonymous, String storage, UUID fileId, String name,
                         boolean share) {
        send(me.get().uri("/api/v1/files/{id}", fileId));
        send(me.get().uri(storage + "/api/v1/storage/view/{id}?fileName={name}", fileId, name));
        String token = me.post().uri(storage + "/api/v1/storage/archive")
                .body(Map.of("fileIds", List.of(fileId)))
                .retrieve().body(JsonNode.class).path("data").path("token").asString();
        send(anonymous.get().uri(storage + "/api/v1/storage/public/archive/{token}", token));
        send(me.patch().uri("/api/v1/files/{id}/name", fileId).body(Map.of("name", "renamed-" + name)));
        send(me.patch().uri("/api/v1/files/{id}/favorite", fileId).body(Map.of("favorite", true)));
        send(me.get().uri("/api/v1/files/favorites"));
        if (share) {
            String shareId = me.post().uri("/api/v1/files/{id}/shares", fileId)
                    .body(Map.of("email", shareEmail, "role", "VIEWER"))
                    .retrieve().body(JsonNode.class).path("data").path("shareId").asString();
            send(me.get().uri("/api/v1/files/{id}/shares", fileId));
            send(me.delete().uri("/api/v1/files/{id}/shares/{shareId}", fileId, shareId));
        }
    }

    // The first commit asks for the block and the second, after it is in S3, saves the file.
    private static JsonNode commitResult(RestClient me, CommitFileUploadRequest commit) {
        JsonNode result = me.post().uri("/api/v1/files/commit").body(commit)
                .retrieve().body(JsonNode.class).path("data").path("results").path(0);
        // A failure, such as storage-service being down, comes back inside a 200.
        if (!result.path("error").isMissingNode()) {
            throw new IllegalStateException("Warmup commit failed with " + result.path("error").path("status"));
        }
        return result;
    }

    // Sent the way the browser sends it: straight to the presigned S3 URL, with the signed checksum.
    private static void putBlock(RestClient me, RestClient anonymous, String storage, String hash, byte[] block) {
        String url = me.post().uri(storage + "/api/v1/storage/blocks/upload-urls")
                .body(Map.of("blocks", List.of(Map.of("hash", hash, "size", block.length))))
                .retrieve().body(JsonNode.class).path("data").path("urls").path(0).asString();
        anonymous.put().uri(URI.create(url))
                .header("x-amz-checksum-sha256", Base64.getEncoder().encodeToString(sha256(block)))
                .header("If-None-Match", "*")
                .body(block)
                .retrieve()
                .toBodilessEntity();
    }

    // A 4xx is an answer the warmup can live with. A 5xx throws, so a service that isn't up yet stops the
    // warmup at the first call and the circuit breakers don't count a burst of failures.
    private static void send(RestClient.RequestHeadersSpec<?> request) {
        request.retrieve().onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { }).toBodilessEntity();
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
