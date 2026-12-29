-- KEYS[1] = uploaded-blocks:{<c>}(정리 대상 인덱스 키 16개 중 하나)
-- ARGV = cutoffMillis, limit
-- 동시에 정리해도 같은 블록을 두 번 가져가지 않도록 조회와 삭제를 한 번에 한다.
local members = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1], 'LIMIT', 0, ARGV[2])
if #members > 0 then
    redis.call('ZREM', KEYS[1], unpack(members))
end
return members
