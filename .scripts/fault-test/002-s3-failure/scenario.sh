#!/bin/bash
# S3 장애 시나리오(.docs/fault-test/002-s3-failure.md)이며, 인프라와 서비스를 띄운 뒤 저장소 루트에서 실행한다
#   scenario.sh up     : 장애 프록시를 띄우고 storage-service의 S3 호출과 업로드 URL을 프록시로 보낸다
#   scenario.sh down   : 프록시를 지우고 storage-service를 다시 LocalStack에 직접 연결한다
#   scenario.sh <path> <mode> [sec] [ops] [after] [restore-after-seconds]
#     path: upload (커밋의 블록 조회, PUT) | download | purge (SQS 블록 삭제, env WAIT 기본 60)
#           | put (실제 브라우저로 WEB의 업로드 실행, put.mjs, env FILES: 묶음의 4MB 파일 수, 기본 1,
#                 env PUT_CAP: 실행을 기다리는 최대 초, 기본 900)
#           env REPEAT: upload/download를 연달아 반복할 횟수(기본 1), 서킷을 열 만큼 부를 때 쓴다
#           env GAP: 업로드나 다운로드 사이의 초(기본 0), 복구나 알림을 지켜볼 때 쓴다
#           env CLIENT_TIMEOUT: 커밋이나 다운로드를 기다리는 초(기본 60)
#     mode: pass | unavailable | denied | slow | hang | cut | corrupt | lost (처리하고 답하지 않음) | drop (처리하고 연결 끊음)
#     ops:  실패시킬 S3 호출, 쉼표로 구분: get,head,list,put,delete,bucket | all
#           (기본값: upload는 head,list, download는 get, purge는 all)
#   scenario.sh flood <previews> [seconds]: S3의 GetObject가 멈춘 채 미리보기 <previews>개를 동시에 보내며,
#                                             커밋의 블록 조회(HeadObject, 정상)와 업로드 URL 서명(S3 호출 없음)이
#                                             그동안에도 답하는지 1초마다 확인한다
#   env VIA_GATEWAY=1: 다운로드와 flood의 미리보기, 서명을 gateway로 보내(실행용 세션을 만든다)
#                      라우트 서킷과 요청 지표까지 거치게 한다
set -u
DIR=$(cd "$(dirname "$0")" && pwd)
SERVICE_COMPOSE=.docker/docker-compose.service.yml
LS=modudrive-infra-localstack-1
STORAGE=modudrive-service-storage-service-1
restart_storage() {
  STORAGE_S3_ENDPOINT=$1 STORAGE_S3_PUBLIC_ENDPOINT=$2 docker-compose -f $SERVICE_COMPOSE up -d --force-recreate storage-service
  until docker logs $STORAGE 2>&1 | grep -q 'Started .*Application'; do sleep 2; done
}
case ${1:-} in
  up)
    docker rm -f s3-fault >/dev/null 2>&1
    docker run -d --name s3-fault --network modudrive_network -p 127.0.0.1:18082:8081 -p 127.0.0.1:14566:8080 \
      -v "$DIR:/app:ro" python:3.13-alpine python -u /app/s3_fault.py >/dev/null
    restart_storage http://s3-fault:8080 http://localhost:14566
    exit ;;
  down)
    docker rm -f s3-fault >/dev/null 2>&1
    restart_storage http://localstack:4566 http://localhost:4566
    exit ;;
  upload|download|purge|flood|put) ;;
  *) sed -n 2,19p "$0"; exit 1 ;;
esac
if [ "$1" = flood ]; then
  path=flood mode=hang sec=0 ops=get after=0 restore= downloads=$2 seconds=${3:-60}
else
  path=$1 mode=$2 sec=${3:-0} ops=${4:-} after=${5:-0} restore=${6:-}
fi
case $path in upload) ops=${ops:-head,list} ;; put) ops=${ops:-put} ;; download|flood) ops=${ops:-get} ;; purge) ops=${ops:-all} ;; esac
BUCKET=$(docker exec $STORAGE printenv STORAGE_S3_BUCKET)
QUEUE=http://localhost:4566/000000000000/storage-blocks-purge-requested
DLQ=$QUEUE-dlq
fault() { curl -s "localhost:18082/?m=$1&s=$sec&ops=$ops&after=$after" >/dev/null; }
client() { docker exec -e CLIENT_TIMEOUT="${CLIENT_TIMEOUT:-60}" -e GATEWAY_SESSION="${session:-}" \
  -e GATEWAY_ORIGIN="$(docker exec modudrive-service-gateway-service-1 printenv CLIENT_URL)" s3-fault python /app/client.py "$@"; }
field() { python3 -c "import json,sys;print(json.load(sys.stdin)$1)"; }

# 이전 실행의 데이터가 결과에 섞이지 않도록 매번 새 드라이브를 쓴다
user=$(python3 -c 'import uuid;print(uuid.uuid4())')
docker exec modudrive-infra-postgres-1 psql -U modudrive -d file_db -qc \
  "insert into namespace(id,user_id,root_path,quota_bytes,used_bytes,created_at,updated_at,is_deleted)
   values (gen_random_uuid(),'$user','/$user',1000000000000,0,now(),now(),false)" || exit 1

# 이전 시나리오가 file-service의 storage-service 서킷을 열어 둔 채일 수 있다
circuits() {
  docker exec s3-fault python -c "import urllib.request
for svc in ('storage-service', 'file-service', 'gateway-service'):
    for l in urllib.request.urlopen(f'http://{svc}:9464/actuator/prometheus').read().decode().splitlines():
        if l.startswith('resilience4j_circuitbreaker_state') and any(n in l for n in ('s3CircuitBreaker', 's3Lookup', 's3Read', 's3Delete', 'storageServiceCircuitBreaker', 'storageServiceUploadUrlsCircuitBreaker')) and l.endswith(' 1.0'):
            print('  ', svc, l[l.index('{'):])"
}
echo "== circuits before (anything not closed skews the run, so wait and rerun):"
circuits

fault pass
if [ "$path" != upload ] && [ "$path" != put ]; then
  file=$(client upload "$user" 3)
  echo "$file" | grep -q '"fileId": "' || { echo "setup upload failed: $file"; exit 1; }
fi
if [ "$path" = purge ]; then
  # 업로드 일정에 남아 있으면 PurgeBlocksService가 블록을 남기므로 하루가 지난 것처럼 뺀다
  pw=$(docker exec modudrive-infra-redis-1 printenv REDIS_PASSWORD)
  for h in $(echo "$file" | field '["hashes"]' | tr -d "[],'"); do
    docker exec modudrive-infra-redis-1 redis-cli -a "$pw" --no-auth-warning zrem "uploaded-blocks:{${h:0:1}}" "$user:$h" >/dev/null
  done
  sleep 1  # LastModified가 초 단위라서 decidedAt이 그보다 뒤가 되도록 기다린다
fi

if [ "${VIA_GATEWAY:-}" = 1 ]; then
  # gateway를 거치려면 세션이 필요해 RedisSessionStore와 같은 형식으로 직접 넣는다
  session=$(python3 -c 'import secrets;print(secrets.token_urlsafe(32))')
  pw=$(docker exec modudrive-infra-redis-1 printenv REDIS_PASSWORD)
  key=session:$(printf %s "$session" | sha256sum | cut -d' ' -f1)
  docker exec modudrive-infra-redis-1 redis-cli -a "$pw" --no-auth-warning hset "$key" memberId "$user" roles MEMBER \
    createdAt "$(date +%s%3N)" >/dev/null
  docker exec modudrive-infra-redis-1 redis-cli -a "$pw" --no-auth-warning pexpire "$key" 1800000 >/dev/null
  # 막 기동한 gateway는 첫 세션 확인이 3초 제한을 넘길 수 있어 미리 호출해 둔다
  echo "== warm-up through the gateway (status, ms): $(client warm "$user")"
fi

sleep 1; since=$(date -u +%Y-%m-%dT%H:%M:%SZ)  # 준비 단계의 호출이 아래 집계에 들어가지 않게 한다
fault "$mode"
[ -n "$restore" ] && (sleep "$restore"; curl -s "localhost:18082/?m=pass" >/dev/null; echo "-- S3 restored at +${restore}s ($(date +%T.%3N))") &
echo "== $path mode=$mode sec=$sec ops=$ops after=$after"
case $path in
  upload)   for _ in $(seq "${REPEAT:-1}"); do echo "-- upload at $(date +%T.%3N)"; client upload "$user" 2; sleep "${GAP:-0}"; done ;;
  put)      node "$DIR/put.mjs" "$user" "${FILES:-1}" "${PUT_CAP:-900}" ;;
  download) for _ in $(seq "${REPEAT:-1}"); do
              client download "$user" "$(echo "$file" | field '["fileId"]')" "$(echo "$file" | field '["sha256"]')"
              sleep "${GAP:-0}"
            done ;;
  flood)    client flood "$user" "$(echo "$file" | field '["fileId"]')" "$(echo "$file" | field '["hashes"]' | tr -d "[] '")" \
              "$downloads" "$seconds" ;;
  purge)
    body=$(echo "$file" | python3 -c "import json,sys,datetime;f=json.load(sys.stdin);print(json.dumps({'ownerId':'$user','hashes':f['hashes'],'decidedAt':datetime.datetime.now(datetime.UTC).isoformat()}))")
    docker exec $LS awslocal sqs send-message --queue-url $QUEUE --message-body "$body" >/dev/null
    sleep "${WAIT:-60}"
    echo "== blocks left in S3: $(docker exec $LS awslocal s3 ls "s3://$BUCKET/blocks/$user/" | wc -l) of 3" ;;
esac
wait
echo "== S3 calls (proxy):"
docker logs --since "$since" s3-fault 2>&1 | grep ' S3 ' | awk '{print "   " $1, $3, $5}' | uniq -c | tail -20
echo "== S3 calls open at once (peak): $(docker logs --since "$since" s3-fault 2>&1 | grep -o 'inflight=[0-9]*' | cut -d= -f2 | sort -n | tail -1)"
echo "== circuits:"
circuits
echo "== storage-service log:"
docker logs --since "$since" $STORAGE 2>&1 | grep -E '"(WARN|ERROR)"' | python3 -c '
import json, sys
for line in sys.stdin:
    d = json.loads(line); print(d["log"]["level"], d["message"][:200])' | sort | uniq -c | head -8
if [ "$path" = purge ]; then
  echo "== DLQ:"
  docker exec $LS awslocal sqs receive-message --queue-url $DLQ --max-number-of-messages 10 --message-attribute-names All \
    --query 'Messages[].MessageAttributes.DeadLetterReason.StringValue' --output text 2>/dev/null | cut -c1-300
  docker exec $LS awslocal sqs purge-queue --queue-url $DLQ >/dev/null 2>&1
fi
fault pass
