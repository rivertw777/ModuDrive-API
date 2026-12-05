# prod, how this would run at the MAU 5M target: three AZs, a NAT per AZ, two or more tasks per service and an
# Aurora cluster per service (~$5,800/month before traffic). The sizes are a starting point to tune from a load test.
# terraform plan -var-file=envs/prod.tfvars

environment = "prod"
account_id  = null # this environment's AWS account; other accounts' credentials are refused

nat                 = "gateway"
interface_endpoints = true
fargate_spot        = false
container_insights  = true
deletion_protection = true
hardened            = true
az_count            = 3

# One Aurora cluster per service, so file-service's load never slows the login path. One reader is enough:
# storage already keeps six copies across three AZs, so the reader only buys a fast failover, and the
# services read from the writer only.
db_engine = "aurora"
db_instances = {
  file         = { instance_class = "db.r7g.xlarge", nodes = 2, clients = ["file"] }
  auth         = { instance_class = "db.r7g.large", nodes = 2, clients = ["auth"] }
  member       = { instance_class = "db.r7g.large", nodes = 2, clients = ["member"] }
  notification = { instance_class = "db.r7g.large", nodes = 2, clients = ["notification"] }
}

# One MemoryDB cluster per purpose, so a spike or a full memory in one never reaches the others.
# member and mail hold little and run on t4g; storage's upload records spread over two shards.
redis_engine = "memorydb"
redis_clusters = {
  auth    = { node_type = "db.r7g.large", nodes = 2, clients = ["auth"] }
  member  = { node_type = "db.t4g.medium", nodes = 2, clients = ["member"] }
  mail    = { node_type = "db.t4g.medium", nodes = 2, clients = ["mail"] }
  storage = { node_type = "db.r7g.xlarge", nodes = 2, shards = 2, clients = ["storage"] }
}

services = {
  gateway      = { cpu = 1024, memory = 2048, min = 3, max = 30 }
  member       = { cpu = 512, memory = 1024, min = 2, max = 12 }
  auth         = { cpu = 1024, memory = 2048, min = 3, max = 30 }
  file         = { cpu = 1024, memory = 2048, min = 3, max = 30 }
  storage      = { cpu = 2048, memory = 4096, min = 3, max = 30 }
  mail         = { cpu = 512, memory = 1024, min = 2, max = 6 }
  notification = { cpu = 512, memory = 1024, min = 2, max = 9 }
}

monthly_budget_usd = 8000

night_stop = false

# Streaming uploads and downloads finish before a stopping task is cut off.
alb_deregistration_delay = 60

otel_collector = { cpu = 1024, memory = 2048, scrape_interval = "30s" }
grafana        = true

# Copies to the backup account (backup.tf), which must be set up there first.
backup_copy_vault_arn     = null # arn:aws:backup:ap-northeast-2:<backup-account>:backup-vault:modudrive-prod
backup_bucket_arn         = null # arn:aws:s3:::modudrive-prod-blocks-<backup-account>
backup_bucket_kms_key_arn = null # arn:aws:kms:ap-northeast-2:<backup-account>:key/...

terraform_in_ci = false # apply by hand, no admin role trusts GitHub here
