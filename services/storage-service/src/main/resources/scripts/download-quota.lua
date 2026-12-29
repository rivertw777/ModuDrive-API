-- KEYS[1] = download-quota:{scope}:{fileKey}
-- ARGV[1] = 이번 요청이 보낸 바이트, ARGV[2] = 구간(초)
-- 중간에 죽어 TTL 없는 카운터가 남지 않도록 INCRBY와 첫 요청의 EXPIRE를 한 스크립트에서 한다.
local first = redis.call('EXISTS', KEYS[1]) == 0
redis.call('INCRBY', KEYS[1], ARGV[1])
if first then
  redis.call('EXPIRE', KEYS[1], ARGV[2])
end
return 1
