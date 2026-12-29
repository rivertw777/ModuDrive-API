resource "aws_elasticache_subnet_group" "redis" {
  name       = var.project
  subnet_ids = module.vpc.private_subnets
}

# 이미 있는 클러스터를 지우고 다시 만들면 모두 로그아웃되므로 새 키로 옮긴다
moved {
  from = aws_elasticache_replication_group.redis
  to   = aws_elasticache_replication_group.redis["auth"]
}

moved {
  from = aws_elasticache_replication_group.storage_redis
  to   = aws_elasticache_replication_group.redis["storage"]
}

resource "aws_elasticache_replication_group" "redis" {
  for_each = var.redis_clusters

  # id를 바꾸면 세션이 있는 클러스터가 교체되므로 처음 이름을 유지한다
  replication_group_id = each.key == "auth" ? var.project : "${var.project}-${each.key}"
  description          = "Valkey for ${join(", ", each.value.clients)}"
  engine               = "valkey"
  engine_version       = "8.1"
  node_type            = each.value.node_type
  # 모든 키에 TTL이 있어 기본값(volatile-lru)이면 살아 있는 세션과 인증 코드가 조용히 지워진다
  parameter_group_name = aws_elasticache_parameter_group.noeviction.name

  num_cache_clusters         = each.value.nodes
  automatic_failover_enabled = each.value.nodes > 1
  multi_az_enabled           = each.value.nodes > 1

  subnet_group_name  = aws_elasticache_subnet_group.redis.name
  security_group_ids = [aws_security_group.redis[each.key].id]

  transit_encryption_enabled = true
  at_rest_encryption_enabled = true
  auth_token                 = random_password.redis[each.key].result
  # 태스크가 새 토큰으로 재시작할 때까지 이전 토큰도 함께 쓸 수 있다
  auth_token_update_strategy = "ROTATE"
}

resource "aws_elasticache_parameter_group" "noeviction" {
  name   = "${var.project}-noeviction"
  family = "valkey8"

  parameter {
    name  = "maxmemory-policy"
    value = "noeviction"
  }
}

locals {
  redis_clients = flatten([for cluster in var.redis_clusters : cluster.clients])
  redis_cluster_of = merge([
    for name, cluster in var.redis_clusters : { for client in cluster.clients : client => name }
  ]...)
  redis_host = merge([
    for name, cluster in var.redis_clusters : {
      for client in cluster.clients : client => aws_elasticache_replication_group.redis[name].primary_endpoint_address
    }
  ]...)
}
