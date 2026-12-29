variable "region" {
  type    = string
  default = "ap-northeast-2"
}

variable "project" {
  type    = string
  default = "modudrive"
}

# Tags resources and names the GitHub environment the deploy role trusts (github.tf).
variable "environment" {
  type = string
}

# The AWS account the stack lives in. The provider refuses any other account's credentials.
variable "account_id" {
  type    = string
  default = null
}

# WEB and API must share one registrable domain (app.<domain>, api.<domain>) for the SameSite=Strict session cookie.
# Null until a domain is bought, and everything domain-bound (Route 53 zone, SES identity) is skipped until then.
variable "domain_name" {
  type    = string
  default = null
}

# The image the task definitions Terraform registers point at. Only the first apply needs a real one, since the
# deploy workflow registers new revisions after that and the services ignore Terraform's (ecs.tf).
# CI applies pass image_tag=template so the tag never shows up as a change.
variable "image_tag" {
  type = string
}

# Sizing. There are no defaults, so every plan names its whole set with -var-file=envs/demo.tfvars.

variable "fargate_spot" {
  type = bool
}

# Availability Zones the stack spreads over.
variable "az_count" {
  type = number

  validation {
    condition     = contains([2, 3], var.az_count)
    error_message = "az_count is 2 or 3."
  }
}

# Days of automated RDS backups. An AWS free-plan account allows at most 1.
variable "db_backup_retention_days" {
  type    = number
  default = 7
}

# Hikari pool per service task. null keeps Hikari's default (10).
variable "db_pool_size" {
  type    = number
  default = null
}

# PostgreSQL instances (nodes = 2 adds a Multi-AZ standby), and the services whose database each one holds (rds.tf).
# Each service's database (member_db, file_db ...) lives on exactly one.
variable "db_instances" {
  type = map(object({
    instance_class = string
    nodes          = number
    clients        = list(string)
  }))

  validation {
    condition     = alltrue([for i in var.db_instances : i.nodes >= 1 && i.nodes <= 2])
    error_message = "nodes is 1 or 2 (2 = Multi-AZ)."
  }

  validation {
    condition = (
      length(flatten([for i in var.db_instances : i.clients])) == length(distinct(flatten([for i in var.db_instances : i.clients])))
      && toset(flatten([for i in var.db_instances : i.clients])) == toset(["member", "file", "notification", "auth"])
    )
    error_message = "member, file, notification and auth each belong to exactly one instance."
  }
}

# RDS deletion protection, and a final snapshot when the database is destroyed anyway.
variable "deletion_protection" {
  type = bool
}

# Valkey clusters by purpose and the services that use each (redis.tf). A service uses exactly one cluster.
variable "redis_clusters" {
  type = map(object({
    node_type = string
    # A primary and nodes - 1 replicas, each in a different AZ.
    nodes   = number
    clients = list(string)
  }))

  validation {
    condition = (
      length(flatten([for c in var.redis_clusters : c.clients])) == length(distinct(flatten([for c in var.redis_clusters : c.clients])))
      && toset(flatten([for c in var.redis_clusters : c.clients])) == toset(["auth", "member", "mail", "storage"])
    )
    error_message = "auth, member, mail and storage each belong to exactly one cluster."
  }
}

# Every service's task size, autoscaling bounds and CPU architecture: Graviton ARM64 (~20% cheaper, same
# or better per vCPU) unless a service needs X86_64. The deploy builds each image for its task definition's
# architecture (.github/workflows/deploy.yml).
variable "services" {
  type = map(object({
    cpu    = number
    memory = number
    min    = number
    max    = number
    arch   = optional(string, "ARM64")
  }))
  validation {
    condition     = alltrue([for s in var.services : contains(["X86_64", "ARM64"], s.arch)])
    error_message = "arch is X86_64 or ARM64."
  }
}

# Seconds the ALB keeps sending a stopping gateway task's in-flight requests before cutting them. Every
# deploy waits it out, so a short one trades a cut-off stream mid-deploy for a faster rollout.
variable "alb_deregistration_delay" {
  type = number
}

# Monthly AWS budget in USD for this account. Forecast past it or actual past 80% → the alerts topic
# (monitoring.tf), and the alert mail if set (ALERT_EMAIL in SSM).
variable "monthly_budget_usd" {
  type = number
}

# Stop the stack 00:00–08:00 KST (night_stop.tf).
variable "night_stop" {
  type = bool
}

# Central collector (monitoring.tf). Always one task, because tail sampling needs every span of a
# trace in one process. scrape_interval is how often it reads each task's /actuator/prometheus.
variable "otel_collector" {
  type = object({
    cpu             = number
    memory          = number
    scrape_interval = string
  })
}

# Grafana Cloud stack (monitoring.tf), where telemetry and alerting go.
# The token is the SSM parameter /<project>/GRAFANA_CLOUD_TOKEN, put by hand before the first apply.
variable "grafana_cloud" {
  type = object({
    otlp_url          = string # OpenTelemetry → Configure
    otlp_user         = string
    prometheus_url    = string # Prometheus → Details, host only: remote write and the rules API hang off it
    prometheus_user   = string
    alertmanager_url  = string # grafana.com/api/instances/<stack>: amInstanceUrl, amInstanceId
    alertmanager_user = string
    grafana_url       = string # https://<stack>.grafana.net, dashboards go up through its API
  })
}

# The repository whose deploy workflow may assume the deploy role (github.tf), as its OIDC token
# names it. This repository uses GitHub's immutable subject, owner@owner-id/repo@repo-id, which
# survives a rename (gh api repos/{owner}/{repo}/actions/oidc/customization/sub).
variable "github_repository" {
  type    = string
  default = "rivertw777@105557972/ModuDrive-API@1257948532"
}

# ModuDrive-WEB, as its OIDC token names it (immutable subject, like github_repository). Its deploy
# workflow may assume the web deploy role (web.tf).
variable "web_github_repository" {
  type    = string
  default = "rivertw777@105557972/ModuDrive-WEB@1305591929"
}
