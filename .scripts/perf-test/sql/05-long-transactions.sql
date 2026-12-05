-- Server-side transactions still running (they can outlive a client timeout).
-- Wait for zero rows before the next run (scenario.sh wait).
select pid, state, now() - xact_start as running, left(query, 100) as query
from pg_stat_activity
where usename = 'file_service' and state <> 'idle' and now() - xact_start > interval '5 seconds';
