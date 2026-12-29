-- KEYS[1] = session:{sha256(id)}
-- ARGV[1] = 유휴 만료(ms), ARGV[2] = 절대 만료(ms), ARGV[3] = 유휴 만료를 연장하려면 '1'
-- 살아 있으면 {memberId, roles}, 아니면 nil을 반환한다.
-- 로그아웃이나 만료가 사이에 끼지 못하도록 조회, 확인, 연장을 한 번에 한다.
local fields = redis.call('HMGET', KEYS[1], 'memberId', 'roles', 'createdAt')
if not fields[1] or not fields[3] then
  return nil
end

local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)
local remaining = tonumber(fields[3]) + tonumber(ARGV[2]) - now
if remaining <= 0 then
  redis.call('DEL', KEYS[1])
  return nil
end

if ARGV[3] == '1' then
  -- 최근에 사용했어도 절대 만료를 넘기지 않는다
  redis.call('PEXPIRE', KEYS[1], math.min(tonumber(ARGV[1]), remaining))
end
return {fields[1], fields[2]}
