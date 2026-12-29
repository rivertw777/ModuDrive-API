-- KEYS[1] = login-code-requests:{sha256(email)}, KEYS[2] = login-code-cooldown:{sha256(email)}
-- ARGV[1] = 구간(ms), ARGV[2] = 재전송 대기(ms)
-- 누적 요청 수를 반환하며, 재전송 대기 중이면 세지 않고 0을 반환한다. 구간은 첫 요청에 시작해 늘어나지 않는다.
-- member-service의 count-verification-request.lua와 규칙이 같아야 한다.
if not redis.call('SET', KEYS[2], '1', 'NX', 'PX', ARGV[2]) then
    return 0
end
local n = redis.call('INCR', KEYS[1])
if n == 1 then
    redis.call('PEXPIRE', KEYS[1], ARGV[1])
end
return n
