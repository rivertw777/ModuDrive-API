# 비용을 아끼려고 이중화를 포기해 NAT 인스턴스 하나, Spot, 서비스당 태스크 하나로 둔다
# terraform plan -var-file=envs/demo.tfvars

environment = "demo"
domain_name = "modudrive.help"
account_id  = "569854554527" # 다른 계정의 자격 증명은 거부된다

fargate_spot        = true
deletion_protection = false # demo는 스택을 지우는 일이 있어 끈다
az_count            = 2     # AZ를 늘리면 ALB의 공인 IPv4 비용만 늘어난다

db_backup_retention_days = 1 # AWS 무료 플랜의 한도다
# 기본 10개씩이면 1GB 인스턴스의 메모리가 부족해 스왑이 생긴다
db_pool_size = 5
db_instances = {
  file = { instance_class = "db.t4g.micro", nodes = 1, clients = ["member", "file", "notification", "auth"] }
}

# 업로드가 몰리면 세션과 메모리를 나눠 쓰고, Redis가 꽉 차면 로그인도 실패한다
redis_clusters = {
  auth = { node_type = "cache.t4g.micro", nodes = 1, clients = ["auth", "member", "mail", "storage"] }
}

# 최대 두 개로 묶어 부하가 비용 대신 속도에 나타나게 한다
# 업로드 경로(gateway, auth, file, storage)는 측정하는 동안만 1 vCPU, 2GB로 두고 끝나면 512/1024로 되돌린다
services = {
  gateway      = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  member       = { cpu = 512, memory = 1024, min = 1, max = 2 }
  auth         = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  file         = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  storage      = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  mail         = { cpu = 512, memory = 1024, min = 1, max = 2 }
  notification = { cpu = 512, memory = 1024, min = 1, max = 2 }
}

# demo에서는 배포 중 다운로드가 끊겨도 되므로 교체를 1분 줄인다
alb_deregistration_delay = 15

monthly_budget_usd = 150

night_stop = true

otel_collector = { cpu = 256, memory = 1024, scrape_interval = "60s" }

grafana_cloud = {
  otlp_url          = "https://otlp-gateway-prod-ap-northeast-0.grafana.net/otlp"
  otlp_user         = "1890952"
  prometheus_url    = "https://prometheus-prod-49-prod-ap-northeast-0.grafana.net"
  prometheus_user   = "3706127"
  alertmanager_url  = "https://alertmanager-prod-ap-northeast-0.grafana.net"
  alertmanager_user = "1850999"
  grafana_url       = "https://shortsunflower2583.grafana.net"
}
