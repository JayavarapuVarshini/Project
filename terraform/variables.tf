variable "aws_region" {
  description = "AWS region (ap-south-1 = Mumbai)"
  type        = string
  default     = "ap-south-1"
}

variable "instance_type" {
  description = "EC2 size. 7 Java services + PostgreSQL need about 4 GB RAM (t3.medium)."
  type        = string
  default     = "t3.medium"
}

variable "key_name" {
  description = "Name of an existing EC2 key pair for SSH (leave empty to skip SSH)"
  type        = string
  default     = ""
}

variable "ssh_cidr" {
  description = "Who may SSH in. Put your own IP like 49.37.10.20/32"
  type        = string
  default     = "0.0.0.0/0"
}

variable "repo_url" {
  description = "PUBLIC GitHub repo URL that has docker-compose.yml in its root"
  type        = string
}

variable "repo_branch" {
  description = "Branch to deploy"
  type        = string
  default     = "main"
}

variable "postgres_password" {
  description = "Database password used on the server"
  type        = string
  sensitive   = true
}

variable "jwt_secret" {
  description = "JWT signing secret (32+ characters)"
  type        = string
  sensitive   = true

  validation {
    condition     = length(var.jwt_secret) >= 32
    error_message = "jwt_secret must be at least 32 characters."
  }
}
