variable "region" {
  type    = string
  default = "ap-northeast-2"
}

variable "project" {
  type    = string
  default = "modudrive"
}

# 배포 역할이 신뢰하는 GitHub environment의 이름이기도 하다(github.tf)
variable "environment" {
  type = string
}

# provider가 다른 계정의 자격 증명을 거부한다
variable "account_id" {
  type    = string
  default = null
}

# 세션 쿠키가 SameSite=Strict라서 WEB과 API가 같은 등록 도메인을 써야 한다
# null이면 Route 53, SES처럼 도메인이 필요한 리소스를 만들지 않는다
variable "domain_name" {
  type    = string
  default = null
}

# 첫 apply에만 실제 태그가 필요하며, CI는 plan에 변경으로 나오지 않도록 template을 넣는다
variable "image_tag" {
  type = string
}

# 크기를 빠뜨리지 않도록 기본값을 두지 않으며 -var-file=envs/demo.tfvars로 넘긴다

variable "fargate_spot" {
  type = bool
}

variable "az_count" {
  type = number

  validation {
    condition     = contains([2, 3], var.az_count)
    error_message = "az_count is 2 or 3."
  }
}

# AWS 무료 플랜은 최대 1이다
variable "db_backup_retention_days" {
  type    = number
  default = 7
}

# null이면 Hikari 기본값(10)을 쓴다
variable "db_pool_size" {
  type    = number
  default = null
}

# nodes가 2면 Multi-AZ 대기 인스턴스를 더하며, 서비스는 한 인스턴스에만 속해야 한다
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

# 켜면 DB를 지울 때 마지막 스냅샷도 남긴다
variable "deletion_protection" {
  type = bool
}

# 서비스는 한 클러스터에만 속해야 한다
variable "redis_clusters" {
  type = map(object({
    node_type = string
    # 프라이머리 하나와 nodes - 1개의 복제본이다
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

# 배포가 태스크 정의의 아키텍처에 맞춰 이미지를 빌드한다(.github/workflows/deploy.yml)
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

# 배포마다 이 시간을 기다리므로, 짧으면 진행 중인 전송이 끊기는 대신 교체가 빠르다
variable "alb_deregistration_delay" {
  type = number
}

# 예상액이 이 값을 넘거나 실제 사용액이 80%를 넘으면 알린다
variable "monthly_budget_usd" {
  type = number
}

# 00:00~08:00 KST에 정지한다(night_stop.tf)
variable "night_stop" {
  type = bool
}

# tail sampling은 한 trace의 span이 한 프로세스에 모여야 하므로 태스크 수는 설정하지 않는다
variable "otel_collector" {
  type = object({
    cpu             = number
    memory          = number
    scrape_interval = string
  })
}

# 토큰은 여기에 넣지 않고 SSM의 /<project>/GRAFANA_CLOUD_TOKEN에서 읽는다
variable "grafana_cloud" {
  type = object({
    otlp_url          = string # grafana.com의 OpenTelemetry, Configure 화면에 있다
    otlp_user         = string
    prometheus_url    = string # grafana.com의 Prometheus, Details 화면에 있으며 호스트만 넣는다
    prometheus_user   = string
    alertmanager_url  = string # grafana.com/api/instances/<stack>의 amInstanceUrl, amInstanceId다
    alertmanager_user = string
    grafana_url       = string # https://<stack>.grafana.net 형식이다
  })
}

# 이름을 바꿔도 유지되는 GitHub의 immutable subject(owner@owner-id/repo@repo-id)를 쓴다
# gh api repos/{owner}/{repo}/actions/oidc/customization/sub로 확인한다
variable "github_repository" {
  type    = string
  default = "rivertw777@105557972/ModuDrive-API@1257948532"
}

# github_repository와 같은 immutable subject 형식이다
variable "web_github_repository" {
  type    = string
  default = "rivertw777@105557972/ModuDrive-WEB@1305591929"
}
