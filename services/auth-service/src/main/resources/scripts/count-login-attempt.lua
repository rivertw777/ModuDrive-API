-- KEYS[1] = login-attempts:<email>, 알려진 기기는 login-attempts:<email>:<sha256(device)>
-- ARGV[1] = 구간(ms)
-- 누적 횟수를 반환한다. 구간은 첫 시도에 시작해 늘어나지 않으므로 계속 시도해도 구간이 끝나면 잠금이 풀린다.
local n = redis.call('INCR', KEYS[1])
if n == 1 then
    redis.call('PEXPIRE', KEYS[1], ARGV[1])
end
return n
