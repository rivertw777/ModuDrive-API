package com.moduDrive.common.infrastructure.redis;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class RedisRepository {

    private final StringRedisTemplate redisTemplate;

    public RedisRepository(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void set(String key, String value, Duration ttl) {
        redisTemplate.opsForValue().set(key, value, ttl);
    }

    public String get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    public String hashGet(String key, String field) {
        return redisTemplate.<String, String>opsForHash().get(key, field);
    }

    /** 없는 키는 그 자리에 null이 온다 */
    public List<String> multiGet(List<String> keys) {
        List<String> values = redisTemplate.opsForValue().multiGet(keys);
        return values == null ? Collections.nCopies(keys.size(), null) : values;
    }

    /** 읽기와 삭제를 한 번에 해 일회용 토큰이 동시에 두 번 쓰이지 않는다 */
    public String getAndDelete(String key) {
        return redisTemplate.opsForValue().getAndDelete(key);
    }

    public void delete(String key) {
        redisTemplate.delete(key);
    }

    /** 이미 있는 멤버는 score만 바뀐다 */
    public void addToSortedSet(String key, Collection<String> members, double score) {
        redisTemplate.opsForZSet().add(key, members.stream()
                .map(member -> ZSetOperations.TypedTuple.of(member, score))
                .collect(Collectors.toSet()));
    }

    /** 집합에 없는 멤버는 그 자리에 null이 온다 */
    public List<Double> scoresInSortedSet(String key, List<String> members) {
        return redisTemplate.opsForZSet().score(key, members.toArray());
    }

    public <T> T executeScript(RedisScript<T> script, List<String> keys, Object... args) {
        return redisTemplate.execute(script, keys, args);
    }

    public static <T> RedisScript<T> loadScript(String classpathLocation, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource(classpathLocation));
        script.setResultType(resultType);
        return script;
    }
}
