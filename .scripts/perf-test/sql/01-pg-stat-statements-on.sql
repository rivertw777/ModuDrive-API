-- Turns pg_stat_statements on for statement counts. Run by scenario.sh up, which restarts postgres.
alter system set shared_preload_libraries = 'pg_stat_statements';
alter system set pg_stat_statements.track_utility = off;   -- BEGIN/COMMIT/SET not counted
