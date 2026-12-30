-- KEYS[1] = email-verify-code:{sha256(email)}, KEYS[2] = email-verify-attempts:{sha256(email)},
-- KEYS[3] = email-verify-cooldown:{sha256(email)}
-- ARGV[1] = 입력한 코드, ARGV[2] = 허용하는 틀린 횟수, ARGV[3] = 시도 횟수의 TTL(ms)
-- 맞으면 1, 틀렸지만 다시 시도할 수 있으면 0, 코드가 없으면 -1, 횟수를 다 썼으면 -2를 반환한다.
-- 횟수를 다 써도 계속 -2로 답하도록 코드는 만료될 때까지 두고, 새 코드를 바로 받도록 재전송 대기는 지운다.
-- 동시 추측이 한도를 넘지 못하도록 비교와 집계를 한 스크립트에서 한다.
local stored = redis.call('GET', KEYS[1])
if not stored then
  redis.call('DEL', KEYS[3])
  return -1
end
if tonumber(redis.call('GET', KEYS[2]) or '0') >= tonumber(ARGV[2]) then
  redis.call('DEL', KEYS[3])
  return -2
end
if stored == ARGV[1] then
  redis.call('DEL', KEYS[1], KEYS[2], KEYS[3])
  return 1
end
local n = redis.call('INCR', KEYS[2])
if n == 1 then
  redis.call('PEXPIRE', KEYS[2], ARGV[3])
end
if n >= tonumber(ARGV[2]) then
  redis.call('DEL', KEYS[3])
  return -2
end
return 0
