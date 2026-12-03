#!/usr/bin/env bash
# K6：回滚 backend/frontend 到指定镜像 tag。
# 用法：/opt/cloud-drive/scripts/rollback.sh v1.0.0
set -euo pipefail

TARGET="${1:-}"
if [ -z "$TARGET" ]; then
  echo "用法: rollback.sh <image-tag>"
  exit 1
fi

ENV_FILE=/opt/cloud-drive/deploy/.env
COMPOSE_FILE=/opt/cloud-drive/deploy/docker-compose.prod.yml

docker image inspect "cloud-drive-backend:$TARGET" > /dev/null
docker image inspect "cloud-drive-frontend:$TARGET" > /dev/null

echo ">>> 回滚 backend/frontend 到 $TARGET"
IMAGE_TAG="$TARGET" docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" \
  up -d --no-build backend frontend

echo ">>> 等待健康检查"
for i in $(seq 1 30); do
  if curl -sf http://127.0.0.1:8080/api/v1/health > /dev/null; then
    echo ">>> health ok"
    exit 0
  fi
  sleep 2
done

echo ">>> 回滚后健康检查失败"
exit 1