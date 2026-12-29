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

/** 삭제된 세션도 다른 인스턴스에서는 {@link #TTL} 동안 통과할 수 있다 */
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

    // 한 요청이 취소돼도 함께 기다리는 요청의 확인은 계속돼야 한다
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
