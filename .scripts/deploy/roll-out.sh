#!/usr/bin/env bash
# 사용법: PROJECT=modudrive roll-out.sh <서비스>=<태스크 정의 ARN> ...
# 서비스를 그 리비전으로 바꾸고, 모두 그 리비전으로 안정될 때까지 기다린다
set -euo pipefail

names=()
for target in "$@"; do
  svc=${target%%=*}
  aws ecs update-service --cluster "$PROJECT" --service "$svc-service" --task-definition "${target#*=}" >/dev/null \
    && echo "$svc-service → ${target#*=}" \
    || echo "::error::could not update $svc-service" # 멈추지 않아야 되돌릴 때 나머지 서비스도 되돌아가며, 실패는 아래 비교에서 잡힌다
  names+=("$svc-service")
done

# services-stable은 10분 뒤 포기하는데 demo의 0.5 vCPU에서는 기동이 더 걸릴 수 있다
for attempt in 1 2 3; do
  aws ecs wait services-stable --cluster "$PROJECT" --services "${names[@]}" && break
  [ "$attempt" = 3 ] && { echo "::error::services did not settle"; exit 1; }
done

# 배포 서킷 브레이커가 이전 리비전으로 되돌려도 stable로 끝난다
failed=0
for target in "$@"; do
  svc=${target%%=*}
  running=$(aws ecs describe-services --cluster "$PROJECT" --services "$svc-service" \
    --query 'services[0].taskDefinition' --output text)
  if [ "$running" != "${target#*=}" ]; then
    echo "::error::$svc-service is running $running, not ${target#*=}"
    failed=1
  fi
done
exit $failed
