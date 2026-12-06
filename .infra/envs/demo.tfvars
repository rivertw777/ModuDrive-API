# demo, the stack that actually runs, with the whole system up for the least money (~$130/month before traffic).
# It trades redundancy for cost: one NAT instance, Spot tasks, one task per service, no Multi-AZ.
# terraform plan -var-file=envs/demo.tfvars

environment = "demo"
domain_name = "modudrive.help"
account_id  = "569854554527" # this environment's AWS account; other accounts' credentials are refused

nat                 = "instance"
interface_endpoints = false # ~$110/month for six endpoints in two AZs; traffic goes out the NAT instance
fargate_spot        = true
container_insights  = false
deletion_protection = false # a demo stack gets torn down
hardened            = false
az_count            = 2 # a third AZ would add an ALB public IPv4 and buys nothing for a trial

# One instance for every service's database (each still its own database and login).
db_engine                = "rds"
db_backup_retention_days = 1 # the account is on the AWS free plan, which caps it at 1
# 4 services x Hikari's default 10 kept 40 backends open on a 1 GB micro: ~60 MB free and swapping.
# 5 each, always open: 20 with one task per service, 40 if all four scale to two.
db_pool_size = 5
db_instances = {
  file = { instance_class = "db.t4g.micro", nodes = 1, clients = ["member", "file", "notification", "auth"] }
}

# One cluster for everything, like local. Accepted for a demo: a burst of uploads shares memory with
# the sessions, and a full Redis (noeviction) fails logins too. prod splits it by purpose.
redis_engine = "elasticache"
redis_clusters = {
  auth = { node_type = "cache.t4g.micro", nodes = 1, clients = ["auth", "member", "mail", "storage"] }
}

# 0.5 vCPU, 1 GB, one task each and at most two, so a burst slows the demo down instead of raising the bill.
# The upload path (gateway, auth, file, storage) runs at 1 vCPU, 2 GB for the upload measurements and goes
# back to 512/1024 afterwards.
services = {
  gateway      = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  member       = { cpu = 512, memory = 1024, min = 1, max = 2 }
  auth         = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  file         = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  storage      = { cpu = 1024, memory = 2048, min = 1, max = 2 }
  mail         = { cpu = 512, memory = 1024, min = 1, max = 2 }
  notification = { cpu = 512, memory = 1024, min = 1, max = 2 }
}

# A download cut off mid-deploy is acceptable on a trial stack; the rollout waits a minute less.
alb_deregistration_delay = 15

# An ordinary account with a file in it, so the startup warmup's queries return rows.
warmup_member_id = "01a249c1-9b48-7562-a8c3-11133a23b241"

# A trial account's first alarm. ~$130 of infrastructure + logs, with headroom.
monthly_budget_usd = 150

# Asleep 00:00–08:00 KST: tasks and RDS stop, about a third off what they cost.
night_stop = true

# The smallest collector, scraping once a minute.
otel_collector = { cpu = 256, memory = 1024, scrape_interval = "60s" }
grafana        = false # $9/user/month and IAM Identity Center, so Grafana Cloud's free tier below instead

# Grafana Cloud free tier (10k metric series, 50 GB logs and traces a month, 14 days kept) in place of
# AMP, X-Ray and Managed Grafana: one Grafana with metrics, logs and traces linked, like local.
grafana_cloud = {
  otlp_url          = "https://otlp-gateway-prod-ap-northeast-0.grafana.net/otlp"
  otlp_user         = "1890952"
  prometheus_url    = "https://prometheus-prod-49-prod-ap-northeast-0.grafana.net"
  prometheus_user   = "3706127"
  alertmanager_url  = "https://alertmanager-prod-ap-northeast-0.grafana.net"
  alertmanager_user = "1850999"
  grafana_url       = "https://shortsunflower2583.grafana.net"
}

terraform_in_ci = true # a merge into the demo branch applies .infra/ (deploy.yml)
