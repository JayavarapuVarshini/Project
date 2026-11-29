terraform {
  required_version = ">= 1.5.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

# Latest Ubuntu 24.04 LTS image
data "aws_ami" "ubuntu" {
  most_recent = true
  owners      = ["099720109477"] # Canonical

  filter {
    name   = "name"
    values = ["ubuntu/images/hvm-ssd-gp3/ubuntu-noble-24.04-amd64-server-*"]
  }
  filter {
    name   = "virtualization-type"
    values = ["hvm"]
  }
}

# Default VPC of the region
data "aws_vpc" "default" {
  default = true
}

# Firewall: only the gateway (8000), Eureka dashboard (9000) and SSH are open
resource "aws_security_group" "cravedash" {
  name        = "cravedash-sg"
  description = "CraveDash microservices"
  vpc_id      = data.aws_vpc.default.id

  ingress {
    description = "API gateway"
    from_port   = 8000
    to_port     = 8000
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  ingress {
    description = "Eureka dashboard"
    from_port   = 9000
    to_port     = 9000
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  ingress {
    description = "SSH"
    from_port   = 22
    to_port     = 22
    protocol    = "tcp"
    cidr_blocks = [var.ssh_cidr]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name    = "cravedash-sg"
    Project = "cravedash"
  }
}

# The server: installs Docker, clones the GitHub repo and runs docker compose
resource "aws_instance" "cravedash" {
  ami                    = data.aws_ami.ubuntu.id
  instance_type          = var.instance_type
  key_name               = var.key_name == "" ? null : var.key_name
  vpc_security_group_ids = [aws_security_group.cravedash.id]

  root_block_device {
    volume_size = 30
    volume_type = "gp3"
  }

  user_data = templatefile("${path.module}/user_data.sh", {
    repo_url          = var.repo_url
    repo_branch       = var.repo_branch
    postgres_password = var.postgres_password
    jwt_secret        = var.jwt_secret
  })
  user_data_replace_on_change = true

  tags = {
    Name    = "cravedash-server"
    Project = "cravedash"
  }
}

# Fixed public IP, so the URL does not change if the server restarts
resource "aws_eip" "cravedash" {
  instance = aws_instance.cravedash.id
  domain   = "vpc"

  tags = {
    Name    = "cravedash-eip"
    Project = "cravedash"
  }
}
