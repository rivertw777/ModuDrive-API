data "aws_availability_zones" "available" {
  state = "available"
}

locals {
  azs = slice(data.aws_availability_zones.available.names, 0, var.az_count)
}

# Public subnets hold the ALB and the NAT instance; ECS tasks, RDS and
# ElastiCache are always in private subnets.
module "vpc" {
  source  = "terraform-aws-modules/vpc/aws"
  version = "~> 6.7"

  name = var.project
  cidr = "10.0.0.0/16"
  azs  = local.azs

  # One of each per AZ in use (var.az_count); the third goes unused at two.
  public_subnets   = slice(["10.0.0.0/24", "10.0.1.0/24", "10.0.2.0/24"], 0, var.az_count)
  private_subnets  = slice(["10.0.10.0/23", "10.0.12.0/23", "10.0.14.0/23"], 0, var.az_count)
  database_subnets = slice(["10.0.20.0/24", "10.0.21.0/24", "10.0.22.0/24"], 0, var.az_count)

  # The module still makes a private route table per AZ, routed below to the NAT instance.
  enable_nat_gateway = false

  enable_dns_hostnames = true
  enable_dns_support   = true

  create_database_subnet_group = true
}

# Free, unlike the interface endpoints for the other AWS APIs, which go out the NAT instance.
resource "aws_vpc_endpoint" "s3" {
  vpc_id            = module.vpc.vpc_id
  service_name      = "com.amazonaws.${var.region}.s3"
  vpc_endpoint_type = "Gateway"
  # Both, so S3 traffic (blocks) never goes through the NAT instance.
  route_table_ids = concat(module.vpc.private_route_table_ids, module.vpc.public_route_table_ids)
}

# The NAT is one fck-nat instance instead of a managed gateway per AZ (~$8/month against ~$26 for public IPv4s).
# Only outbound control traffic passes here, so if it stops the services keep serving while events, mail and new
# tasks wait for EC2 auto-recovery.
data "aws_ami" "fck_nat" {
  most_recent = true
  owners      = ["568608671756"] # fck-nat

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
  # It forwards packets addressed to others.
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
  # Tasks never get a public IP: their way out is the NAT instance.
  task_subnets          = module.vpc.private_subnets
  task_assign_public_ip = false
}
