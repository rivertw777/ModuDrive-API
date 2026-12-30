#!/bin/sh
# 빈 볼륨에서만 실행되므로 고친 뒤에는 make reset이 필요하다
set -eu

create_db() { # 인자는 <db> <role> <password>다
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres -v pw="$3" <<SQL
CREATE ROLE $2 LOGIN PASSWORD :'pw';
-- Owning a database needs SET ROLE on the owner. A superuser (local) has it already; RDS's admin is
-- only CREATEROLE, and since PostgreSQL 16 creating a role no longer grants that, so grant it.
GRANT $2 TO CURRENT_USER;
CREATE DATABASE $1 OWNER $2;
-- So one slow query can't hold a pooled connection. Admin sessions stay unlimited.
ALTER ROLE $2 SET statement_timeout = '5s';
ALTER ROLE $2 SET lock_timeout = '3s';
ALTER ROLE $2 SET idle_in_transaction_session_timeout = '60s';
REVOKE ALL ON DATABASE $1 FROM PUBLIC;
-- The view exists only in a database that created the extension.
\connect $1
CREATE EXTENSION IF NOT EXISTS pg_stat_statements;
SQL
}

# AWS에서는 RDS 인스턴스마다 일부 DB만 두므로 DB_SERVICES로 고른다
for service in ${DB_SERVICES:-member file notification auth}; do
    password_var="$(echo "$service" | tr 'a-z' 'A-Z')_DB_PASSWORD"
    eval "password=\${$password_var}"
    create_db "${service}_db" "${service}_service" "$password"
done


