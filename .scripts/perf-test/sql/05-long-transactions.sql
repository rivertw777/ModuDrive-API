-- 클라이언트가 시간 초과로 끊겨도 서버의 트랜잭션은 남으므로 0행이 될 때까지 기다린다
select pid, state, now() - xact_start as running, left(query, 100) as query
from pg_stat_activity
where usename = 'file_service' and state <> 'idle' and now() - xact_start > interval '5 seconds';
