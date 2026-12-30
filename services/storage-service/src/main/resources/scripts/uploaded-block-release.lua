-- KEYS[1] = uploaded-blocks:{<c>}(정리 대상 인덱스 키 16개 중 하나)
-- ARGV = score, member...
-- 그사이 다시 업로드된 블록은 더 늦은 score를 유지해야 하므로 GT를 쓴다.
for i = 2, #ARGV do
    redis.call('ZADD', KEYS[1], 'GT', ARGV[1], ARGV[i])
end
return 1
