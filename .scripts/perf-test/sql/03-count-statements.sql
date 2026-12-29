-- 측정할 요청 직전에 실행한다
select pg_stat_statements_reset();
-- 요청 뒤에 실행하며, 백그라운드로 도는 아웃박스 relay는 뺀다
select s.calls, round(s.total_exec_time::numeric, 1) as total_ms,
       left(regexp_replace(s.query, '\s+', ' ', 'g'), 120) as query
from pg_stat_statements s
join pg_roles r on r.oid = s.userid
join pg_database d on d.oid = s.dbid
where r.rolname = 'file_service' and d.datname = 'file_db'
  and s.query !~* 'outbox|shedlock|processed_event|pg_stat_statements'
order by s.calls desc;
