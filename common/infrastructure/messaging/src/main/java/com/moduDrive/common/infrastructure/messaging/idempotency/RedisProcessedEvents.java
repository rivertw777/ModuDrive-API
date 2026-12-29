package com.moduDrive.common.infrastructure.messaging.idempotency;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

/** 보낸 메일은 되돌릴 수 없어 전송 전에 {@code SETNX}로 선점하고 실패하면 돌려준다 */
class RedisProcessedEvents implements ProcessedEvents {

    /** 큐의 visibility timeout과 같아야 전송 중에 죽은 선점이 재전달 때 풀린다 */
    private static final Duration CLAIM_LEASE = Duration.ofSeconds(10);

    /** 처리 완료 값과 달라야 선점을 돌려줄 때 그사이 기록된 완료를 지우지 않는다 */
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
