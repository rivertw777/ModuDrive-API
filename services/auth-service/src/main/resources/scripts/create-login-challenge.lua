-- KEYS[1] = login-challenge:{sha256(id)}
-- ARGV[1] = memberId, ARGV[2] = roles(쉼표로 구분), ARGV[3] = email, ARGV[4] = TTL(ms)
-- 코드는 회원이 요청할 때 issue-login-challenge-code.lua가 넣는다.
redis.call('HSET', KEYS[1], 'memberId', ARGV[1], 'roles', ARGV[2], 'email', ARGV[3], 'attempts', 0)
redis.call('PEXPIRE', KEYS[1], ARGV[4])
return 1
