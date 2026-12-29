-- KEYS[1] = session:{sha256(id)}
-- ARGV[1] = memberId, ARGV[2] = roles(쉼표로 구분), ARGV[3] = 유휴 만료(ms)
-- 절대 만료를 touch-session.lua와 같은 시계로 재도록 createdAt에 Redis 시각을 쓴다.
local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)
redis.call('HSET', KEYS[1], 'memberId', ARGV[1], 'roles', ARGV[2], 'createdAt', now)
redis.call('PEXPIRE', KEYS[1], ARGV[3])
return 1
