#!/usr/bin/env bash
# 사용법: PROJECT=modudrive find-revision.sh <서비스> <demo 커밋>
# 그 커밋이 배포됐을 때 서비스가 돌리던 태스크 정의 ARN을 출력한다
set -euo pipefail

svc=$1 commit=$2
# 바뀐 서비스만 새로 배포되므로 이미지 태그가 그 커밋이 아니라 조상 커밋일 수 있다
for arn in $(aws ecs list-task-definitions --family-prefix "$PROJECT-$svc" --sort DESC --no-paginate \
  --query 'taskDefinitionArns[]' --output text); do
  image=$(aws ecs describe-task-definition --task-definition "$arn" \
    --query 'taskDefinition.containerDefinitions[0].image' --output text)
  tag=${image##*:}
  # Terraform이 등록한 틀(template)은 커밋이 아니라서 여기서 걸러진다
  git merge-base --is-ancestor "$tag" "$commit" 2>/dev/null || continue
  if ! aws ecr describe-images --repository-name "$PROJECT/$svc-service" --image-ids imageTag="$tag" >/dev/null 2>&1; then
    echo "::error::$svc-service image $tag is no longer in ECR" >&2
    exit 1
  fi
  echo "$arn"
  exit 0
done
echo "::error::$svc-service has no revision deployed at or before $commit" >&2
exit 1
