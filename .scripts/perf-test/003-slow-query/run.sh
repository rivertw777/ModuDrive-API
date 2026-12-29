#!/bin/bash
# 느린 쿼리 격리 측정(.docs/perf-test/003)이며, 저장소 루트에서 인프라와 `scenario.sh up`을 띄우고
# 작업 트리로 이미지를 만든 뒤(`scenario.sh deploy <label>`) 실행한다. 이미지 하나로 설정만 바꾼다.
#   run.sh off      [n]: 문장과 잠금 제한, 검색 bulkhead 모두 없음
#   run.sh timeout  [n]: 제한만 있음
#   run.sh bulkhead [n]: 제한과 검색 bulkhead 모두 있음(배포 설정, SEATS=5로 자리 수 변경)
# 해당 설정으로 file-service를 재시작한 뒤 isolate.py를 n번(기본 3) 실행한다.
set -eu
DIR=$(cd "$(dirname "$0")" && pwd)
state=$1; rounds=${2:-3}
quiet='"jpa":{"properties":{"hibernate":{"show_sql":false}}}'
no_bulkhead='"resilience4j":{"bulkhead":{"instances":{"fileSearch":{"max-concurrent-calls":1000}}}}'
no_limits='"datasource":{"hikari":{"data-source-properties":{"options":"-c statement_timeout=0 -c lock_timeout=0 -c idle_in_transaction_session_timeout=0"}}}'
case $state in
  off)      json="{\"spring\":{$quiet,$no_limits},$no_bulkhead}" ;;
  timeout)  json="{\"spring\":{$quiet},$no_bulkhead}" ;;
  bulkhead)
    json="{\"spring\":{$quiet}}"
    if [ -n "${SEATS:-}" ]; then
      json="{\"spring\":{$quiet},\"resilience4j\":{\"bulkhead\":{\"instances\":{\"fileSearch\":{\"max-concurrent-calls\":$SEATS}}}}}"
    fi ;;
  *) sed -n 2,7p "$0"; exit 1 ;;
esac
override=$(mktemp --suffix=.yml)
trap 'rm -f "$override"' EXIT
printf 'services:\n  file-service:\n    environment:\n      SPRING_APPLICATION_JSON: %s\n' "'$json'" > "$override"
docker-compose -f .docker/docker-compose.service.yml -f "$override" up -d --force-recreate file-service
until docker logs modudrive-service-file-service-1 2>&1 | grep -q 'Started .*Application'; do sleep 2; done
# JIT과 캐시가 데워지기 전의 결과는 버린다
if [ "${WARMUP:-30}" -gt 0 ]; then
  docker exec -e PYTHONPATH=/w -e SECONDS="${WARMUP:-30}" -w /w/003-slow-query bench python isolate.py warmup >/dev/null
  rm -f "$DIR/results/isolate-warmup.json"
fi
for r in $(seq 1 "$rounds"); do
  docker exec -e PYTHONPATH=/w bench sh -c "cd /w/003-slow-query && python isolate.py $state${SEATS:-}-$r"
done
