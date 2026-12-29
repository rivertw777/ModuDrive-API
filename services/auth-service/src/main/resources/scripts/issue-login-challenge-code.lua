-- KEYS[1] = login-challenge:{sha256(id)}
-- ARGV[1] = 새 코드, ARGV[2] = TTL(ms)
-- 이전 코드를 바꾸고 틀린 횟수와 TTL을 새로 시작한다. challenge가 없으면 0을 반환한다.
if redis.call('EXISTS', KEYS[1]) == 0 then
  return 0
end
redis.call('HSET', KEYS[1], 'code', ARGV[1], 'attempts', 0)
redis.call('PEXPIRE', KEYS[1], ARGV[2])
return 1
