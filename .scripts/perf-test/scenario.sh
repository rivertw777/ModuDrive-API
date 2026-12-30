#!/bin/bash
# .docs/perf-test/002의 쿼리와 지연 시간 측정이며(스크립트는 002-*/, 공용 코드는 bench.py)
# 인프라와 서비스를 띄운 뒤 저장소 루트에서 실행한다.
#   scenario.sh up                : pg_stat_statements를 켜고(postgres 재시작) modudrive_network에 벤치 컨테이너를 띄운다
#   scenario.sh down              : 벤치 컨테이너를 지우고 pg_stat_statements를 끈다(postgres 재시작)
#   scenario.sh deploy <label>    : 작업 트리로 file-service를 빌드해 <label> 태그를 붙이고 (재)시작한다
#   scenario.sh cascade <label> [sizes...]  : 001: 이동/휴지통/복원/영구 삭제 (env ROUNDS, SKIP_WAIT)
#   scenario.sh contend <label> [sizes...]  : 001: 연쇄 작업 중 같은 드라이브의 가장 느린 커밋 (env ROUNDS)
#   scenario.sh index <label> [sizes...]    : 001: 다른 파일이 BACKGROUND개 있는 드라이브의 폴더 영구 삭제 (env ROUNDS, BACKGROUND)
#   scenario.sh wait              : file-service 트랜잭션이 서버에서 모두 끝날 때까지 기다린다
#   scenario.sh cleanup           : 벤치 드라이브와 그 아래를 모두 지운다
set -u
DIR=$(cd "$(dirname "$0")" && pwd)
SERVICE_COMPOSE=.docker/docker-compose.service.yml
PG=modudrive-infra-postgres-1
psql_su() { docker exec -i $PG psql -U modudrive -v ON_ERROR_STOP=1 "$@"; }
pg_restart() { docker restart $PG >/dev/null; until docker exec $PG pg_isready -q -U modudrive -d postgres; do sleep 1; done; }
# 스크립트 옆에 results/가 생기도록 /w/<dir>에서 실행한다
bench() { d=$1; shift; docker exec -e ROUNDS="${ROUNDS:-3}" -e SKIP_WAIT="${SKIP_WAIT:-}" -e OPS="${OPS:-trash,purge}" -e BACKGROUND="${BACKGROUND:-1000000}" -e PYTHONPATH=/w bench sh -c "cd /w/$d && python $*"; }
case ${1:-} in
  up)
    psql_su -d postgres < "$DIR/sql/01-pg-stat-statements-on.sql" && pg_restart
    psql_su -d file_db -c 'create extension if not exists pg_stat_statements' >/dev/null
    docker rm -f bench >/dev/null 2>&1
    docker run -d --name bench --network modudrive_network -v "$DIR:/w" python:3.13-alpine sleep infinity >/dev/null
    docker exec bench pip install -q --root-user-action=ignore "psycopg[binary]" ;;
  down)
    docker rm -f bench >/dev/null 2>&1
    psql_su -d file_db -c 'drop extension if exists pg_stat_statements' >/dev/null
    psql_su -d postgres < "$DIR/sql/02-pg-stat-statements-off.sql" && pg_restart ;;
  deploy)
    ./gradlew :services:file-service:docker -q || exit 1
    docker tag modu-drive-file-service:0.0.1-SNAPSHOT "modu-drive-file-service:$2"
    docker-compose -f $SERVICE_COMPOSE up -d --force-recreate file-service
    until docker logs modudrive-service-file-service-1 2>&1 | grep -q 'Started .*Application'; do sleep 2; done ;;
  cascade) shift; bench 002-folder-cascade cascade.py "$@" ;;
  contend) shift; bench 002-folder-cascade contend.py "$@" ;;
  index)   shift; bench 002-folder-cascade index.py "$@" ;;
  wait)
    until [ "$(psql_su -d file_db -tA < "$DIR/sql/05-long-transactions.sql" | wc -l)" = 0 ]; do sleep 5; done ;;
  cleanup) psql_su -d file_db < "$DIR/sql/04-cleanup-bench-data.sql" ;;
  *) sed -n 2,11p "$0"; exit 1 ;;
esac
