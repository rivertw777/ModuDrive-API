package com.moduDrive.gateway.security;

import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Successful session checks, kept for {@link #TTL} so a page load's burst costs one auth-service call.
 * A deleted session can keep passing for up to {@link #TTL} on other instances.
 */
@Component
class SessionCheckCache {

    static final Duration TTL = Duration.ofSeconds(5);

    private final AsyncCache<String, Authentication> checks = Caffeine.newBuilder()
            .expireAfterWrite(TTL)
            .maximumSize(10_000)
            .buildAsync();

    Mono<Authentication> get(String sessionId, Mono<Authentication> check) {

        return Mono.deferContextual(context -> join(
                checks.get(key(sessionId), (key, executor) -> check.contextWrite(context).toFuture())));
    }

    Mono<Authentication> getWithoutCaching(String sessionId, Mono<Authentication> check) {
        CompletableFuture<Authentication> cached = checks.getIfPresent(key(sessionId));
        return cached != null ? join(cached) : check;
    }

    void evict(String sessionId) {
        checks.synchronous().invalidate(key(sessionId));
    }

    // One waiter cancelling (a client gone) must not cancel the shared check for the others.
    private static Mono<Authentication> join(CompletableFuture<Authentication> future) {
        return Mono.fromFuture(future, true);
    }

    private static String key(String sessionId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
