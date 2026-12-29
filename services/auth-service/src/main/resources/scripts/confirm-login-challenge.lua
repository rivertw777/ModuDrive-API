-- KEYS[1] = login-challenge:{sha256(id)}
-- ARGV[1] = 입력한 코드, ARGV[2] = 허용하는 틀린 횟수
-- 맞으면 {memberId, roles, email}을 반환하고 challenge를 지운다. 틀리면(코드를 보내기 전 포함) {'mismatch'},
-- 횟수를 다 쓰면 {'exhausted', email}(challenge는 남는다), challenge가 없으면 nil이다.
-- 동시 추측이 한도를 넘지 못하도록 비교와 집계를 한 스크립트에서 한다.
local fields = redis.call('HMGET', KEYS[1], 'memberId', 'roles', 'email', 'code', 'attempts')
if not fields[1] then
  return nil
end
if tonumber(fields[5] or '0') >= tonumber(ARGV[2]) then
  return {'exhausted', fields[3]}
end
if fields[4] ~= ARGV[1] then
  if redis.call('HINCRBY', KEYS[1], 'attempts', 1) >= tonumber(ARGV[2]) then
    return {'exhausted', fields[3]}
  end
  return {'mismatch'}
end
redis.call('DEL', KEYS[1])
return {fields[1], fields[2], fields[3]}
