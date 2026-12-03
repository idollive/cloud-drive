#!/usr/bin/env bash
# K5：接口级健康检查。失败写日志；配置 ALERT_WEBHOOK 后可推送告警。
set -euo pipefail

URL=${HEALTH_URL:-http://127.0.0.1:8080/api/v1/health}
LOG=${HEALTH_LOG:-/opt/cloud-drive/backup/health.log}
CODE=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$URL" || true)

if [ "$CODE" != "200" ]; then
  echo "[$(date '+%F %T')] health failed: $CODE" >> "$LOG"
  if [ -n "${ALERT_WEBHOOK:-}" ]; then
    curl -s -X POST -H 'Content-Type: application/json' \
      -d "{\"text\":\"cloud-drive health failed: $CODE\"}" "$ALERT_WEBHOOK" > /dev/null || true
  fi
  exit 1
fi