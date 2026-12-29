data "aws_availability_zones" "available" {
  state = "available"
}

locals {
  azs = slice(data.aws_availability_zones.available.names, 0, var.az_count)
}

module "vpc" {
  source  = "terraform-aws-modules/vpc/aws"
  version = "~> 6.7"

  name = var.project
  cidr = "10.0.0.0/16"
  azs  = local.azs

  public_subnets   = slice(["10.0.0.0/24", "10.0.1.0/24", "10.0.2.0/24"], 0, var.az_count)
  private_subnets  = slice(["10.0.10.0/23", "10.0.12.0/23", "10.0.14.0/23"], 0, var.az_count)
  database_subnets = slice(["10.0.20.0/24", "10.0.21.0/24", "10.0.22.0/24"], 0, var.az_count)

  # 모듈이 AZ마다 만드는 사설 라우트 테이블을 아래에서 NAT 인스턴스로 보낸다
  enable_nat_gateway = false

  enable_dns_hostnames = true
  enable_dns_support   = true

  create_database_subnet_group = true
}

# S3 게이트웨이 엔드포인트는 다른 AWS API의 인터페이스 엔드포인트와 달리 무료다
resource "aws_vpc_endpoint" "s3" {
  vpc_id            = module.vpc.vpc_id
  service_name      = "com.amazonaws.${var.region}.s3"
  vpc_endpoint_type = "Gateway"
  # S3 트래픽이 NAT 인스턴스를 지나지 않도록 양쪽 라우트 테이블에 모두 건다
  route_table_ids = concat(module.vpc.private_route_table_ids, module.vpc.public_route_table_ids)
}

# 관리형 NAT보다 싸며, 멈춰도 서비스는 응답하고 이벤트, 메일, 새 태스크만 EC2가 복구할 때까지 기다린다
data "aws_ami" "fck_nat" {
  most_recent = true
  owners      = ["568608671756"] # fck-nat의 AWS 계정이다

  filter {
    name   = "name"
    values = ["fck-nat-al2023-*-arm64-ebs"]
  }
}

resource "aws_security_group" "nat" {
  name        = "${var.project}-nat"
  description = "NAT instance: forwards outbound traffic for the VPC"
  vpc_id      = module.vpc.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "nat" {
  security_group_id = aws_security_group.nat.id
  cidr_ipv4         = module.vpc.vpc_cidr_block
  ip_protocol       = "-1"
}

resource "aws_vpc_security_group_egress_rule" "nat" {
  security_group_id = aws_security_group.nat.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_instance" "nat" {
  ami                         = data.aws_ami.fck_nat.id
  instance_type               = "t4g.micro"
  subnet_id                   = module.vpc.public_subnets[0]
  vpc_security_group_ids      = [aws_security_group.nat.id]
  associate_public_ip_address = true
  # 다른 주소로 가는 패킷을 전달해야 하므로 끈다
  source_dest_check = false

  metadata_options {
    http_tokens = "required"
  }

  tags = { Name = "${var.project}-nat" }
}

resource "aws_route" "private_nat_instance" {
  count = length(module.vpc.private_route_table_ids)

  route_table_id         = module.vpc.private_route_table_ids[count.index]
  destination_cidr_block = "0.0.0.0/0"
  network_interface_id   = aws_instance.nat.primary_network_interface_id
}

locals {
  task_subnets          = module.vpc.private_subnets
  task_assign_public_ip = false
}
