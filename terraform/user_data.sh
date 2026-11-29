#!/bin/bash
# Runs once when the EC2 server first starts. Log: /var/log/cloud-init-output.log
set -eu

# 2 GB swap so building 7 Java images does not run out of memory
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

# Docker Engine + Compose plugin (official install script)
apt-get update -y
apt-get install -y git curl ca-certificates
curl -fsSL https://get.docker.com | sh
systemctl enable --now docker
usermod -aG docker ubuntu

# Get the code
rm -rf /opt/cravedash
git clone --branch "${repo_branch}" "${repo_url}" /opt/cravedash
cd /opt/cravedash

# Secrets for docker compose
cat > .env <<ENVFILE
POSTGRES_DB=project
POSTGRES_USER=postgres
POSTGRES_PASSWORD=${postgres_password}
JWT_SECRET=${jwt_secret}
ENVFILE
chmod 600 .env

# Build one image at a time (less memory), then start everything
COMPOSE_PARALLEL_LIMIT=1 docker compose build
docker compose up -d
