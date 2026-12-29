#!/bin/bash
# GitHub Actions gọi file này qua SSH: deploy.sh <backend|web> <tài khoản GitHub>, token đọc từ stdin
set -euo pipefail
cd "$(dirname "$0")"
service=$1
[ -f .env ] || { echo "Chưa có file $PWD/.env (xem README.md cùng thư mục)"; exit 1; }

# Thư mục riêng để hai repo deploy cùng lúc không đăng xuất lẫn nhau, và không lưu token lại máy chủ
DOCKER_CONFIG=$(mktemp -d)
export DOCKER_CONFIG
trap 'rm -rf "$DOCKER_CONFIG"' EXIT

docker login ghcr.io -u "$2" --password-stdin
docker compose pull "$service"
docker compose up -d --wait --wait-timeout 240 "$service" || { docker compose logs --tail 80 "$service"; exit 1; }
docker image prune -f
