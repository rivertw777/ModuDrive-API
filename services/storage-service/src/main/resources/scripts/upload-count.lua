-- KEYS[1] = upload-count:{ownerId}
-- ARGV = limit, windowMillis, count
-- 한도를 넘으면 모두 거절하고 더한 수를 되돌린다. 동시 업로드가 함께 통과하지 못하도록 한 번에 처리한다.
local count = redis.call('INCRBY', KEYS[1], ARGV[3])
if count == tonumber(ARGV[3]) then
    redis.call('PEXPIRE', KEYS[1], ARGV[2])
end
if count > tonumber(ARGV[1]) then
    redis.call('DECRBY', KEYS[1], ARGV[3])
    return 0
end
return 1
