-- postgres_init.sh가 서비스 로그인에 거는 제한과 같아야 한다
ALTER ROLE test SET statement_timeout = '5s';
ALTER ROLE test SET lock_timeout = '3s';
ALTER ROLE test SET idle_in_transaction_session_timeout = '60s';
