-- shared_preload_libraries는 재시작해야 적용되므로 scenario.sh up이 postgres를 재시작한다
alter system set shared_preload_libraries = 'pg_stat_statements';
alter system set pg_stat_statements.track_utility = off;   -- BEGIN, COMMIT, SET은 세지 않는다
