#!/usr/bin/env bash
set -euo pipefail

# 阶段 G1：CI / Linux 下的一条命令后端测试。
# 前置：Docker、Maven 可用。
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE="$ROOT/deploy/docker-compose.test.yml"

echo "[test-backend] 启动测试中间件..."
docker compose -f "$COMPOSE" up -d --build

echo "[test-backend] 等待 S3 建桶完成..."
for _ in $(seq 1 90); do
  status="$(docker inspect --format '{{.State.Status}}' cloud-drive-test-seaweedfs-init 2>/dev/null || true)"
  if [ "$status" = "exited" ]; then
    code="$(docker inspect --format '{{.State.ExitCode}}' cloud-drive-test-seaweedfs-init)"
    if [ "$code" != "0" ]; then
      echo "[test-backend] S3 初始化失败，exit code=$code" >&2
      exit 1
    fi
    break
  fi
  sleep 2
done

export SPRING_PROFILES_ACTIVE=test
export MYSQL_HOST=127.0.0.1 MYSQL_PORT=3407 MYSQL_DATABASE=cloud_drive
export MYSQL_USERNAME=cloud MYSQL_PASSWORD=cloud123456
export REDIS_HOST=127.0.0.1 REDIS_PORT=6380 REDIS_PASSWORD=clouddrive123
export S3_ENDPOINT=http://127.0.0.1:9333 S3_PUBLIC_ENDPOINT=http://127.0.0.1:9333
export S3_ACCESS_KEY=clouddrive S3_SECRET_KEY=clouddrive123 S3_BUCKET=cloud-drive

trap 'docker compose -f "$COMPOSE" down -v --remove-orphans' EXIT

cd "$ROOT/backend"
mvn -B test