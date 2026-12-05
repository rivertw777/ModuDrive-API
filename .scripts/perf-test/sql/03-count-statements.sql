-- Counts the statements one request ran (file_db, as superuser).
-- 1) Right before the request
select pg_stat_statements_reset();
-- 2) After the request: calls per statement by the file-service role (background outbox relay excluded)
select s.calls, round(s.total_exec_time::numeric, 1) as total_ms,
       left(regexp_replace(s.query, '\s+', ' ', 'g'), 120) as query
from pg_stat_statements s
join pg_roles r on r.oid = s.userid
join pg_database d on d.oid = s.dbid
where r.rolname = 'file_service' and d.datname = 'file_db'
  and s.query !~* 'outbox|shedlock|processed_event|pg_stat_statements'
order by s.calls desc;
-- For the total only, wrap the query above in select sum(calls) from (...)
