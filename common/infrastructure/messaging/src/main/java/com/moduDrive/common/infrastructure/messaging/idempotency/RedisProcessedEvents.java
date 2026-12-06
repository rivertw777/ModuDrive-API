package com.moduDrive.common.infrastructure.messaging.idempotency;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

/** For a consumer without a database (mail-service). A sent mail can't be rolled back, so the claim is
 * taken with {@code SETNX} before the send and given back if it fails. */
class RedisProcessedEvents implements ProcessedEvents {

    /** Must match the queues' visibility timeout, so a claim left by a crashed send lapses on redelivery. */
    private static final Duration CLAIM_LEASE = Duration.ofSeconds(10);

    /** A claim's value, distinct from a processed record's, so giving a claim back can't erase a record
     * written in the meantime (SES's Send event for a send that only looked failed). */
    private static final String CLAIMED = "claimed";
    private static final String PROCESSED = "";
    private static final RedisScript<Long> DELETE_IF_CLAIMED = RedisScript.of(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) end return 0", Long.class);

    private final StringRedisTemplate redisTemplate;

    RedisProcessedEvents(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean claim(String queue, String deduplicationId) {
        return Boolean.TRUE.equals(
                redisTemplate.opsForValue().setIfAbsent(key(queue, deduplicationId), CLAIMED, CLAIM_LEASE));
    }

    @Override
    public void release(String queue, String deduplicationId) {
        redisTemplate.execute(DELETE_IF_CLAIMED, List.of(key(queue, deduplicationId)), CLAIMED);
    }

    @Override
    public void markProcessed(String queue, String deduplicationId) {
        redisTemplate.opsForValue().set(key(queue, deduplicationId), PROCESSED, RETENTION);
    }

    private static String key(String queue, String deduplicationId) {
        return "processed:" + queue + ":" + deduplicationId;
    }
}
