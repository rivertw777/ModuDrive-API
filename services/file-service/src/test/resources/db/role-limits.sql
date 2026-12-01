-- Stands in for postgres_init.sh, which gives each service's login these limits (spec 006 2-5-1): new
-- sessions of the test login get the statement and lock-wait limits.
ALTER ROLE test SET statement_timeout = '5s';
ALTER ROLE test SET lock_timeout = '3s';
ALTER ROLE test SET idle_in_transaction_session_timeout = '60s';
