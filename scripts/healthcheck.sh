#!/usr/bin/env bash
# HTTP 健康检查 + 异常判定 + 告警触发 + 告警通知。
#
# 设计目标：不依赖云拨测/付费服务，cron 每 5 分钟执行一次。
# 状态机：
#   UNKNOWN -> UP       首次成功
#   UP -> DOWN          连续失败 >= FAIL_THRESHOLD，发送 DOWN 告警
#   DOWN -> DOWN        冷却期内不重复；超过 ALERT_INTERVAL_SECONDS 重复告警
#   DOWN -> UP          连续成功 >= RECOVER_THRESHOLD，发送 RECOVERED 通知
#
# 用法：
#   /opt/cloud-drive/scripts/healthcheck.sh [URL]
#   HEALTH_CONFIG=/tmp/test.env /opt/cloud-drive/scripts/healthcheck.sh http://127.0.0.1:18080/fail
set -uo pipefail

CONFIG_FILE="${HEALTH_CONFIG:-/opt/cloud-drive/deploy/health-alert.env}"
if [ -f "$CONFIG_FILE" ]; then
  # shellcheck disable=SC1090
  . "$CONFIG_FILE"
fi

HEALTH_URL="${HEALTH_URL:-http://127.0.0.1:8090/api/v1/health}"
HEALTH_EXPECT_STATUS="${HEALTH_EXPECT_STATUS:-200}"
HEALTH_EXPECT_BODY="${HEALTH_EXPECT_BODY:-}"
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-5}"

FAIL_THRESHOLD="${FAIL_THRESHOLD:-3}"
RECOVER_THRESHOLD="${RECOVER_THRESHOLD:-2}"
ALERT_INTERVAL_SECONDS="${ALERT_INTERVAL_SECONDS:-1800}"

ALERT_PROVIDER="${ALERT_PROVIDER:-none}"
ALERT_WEBHOOK="${ALERT_WEBHOOK:-}"
ALERT_COMMAND="${ALERT_COMMAND:-}"

STATE_FILE="${STATE_FILE:-/opt/cloud-drive/backup/health-alert.state}"
LOG_FILE="${LOG_FILE:-/opt/cloud-drive/backup/health-alert.log}"
LOCK_FILE="${LOCK_FILE:-${STATE_FILE}.lock}"

# 可选：命令行参数覆盖 URL，便于手工/测试
if [ "$#" -ge 1 ] && [ -n "${1:-}" ]; then
  HEALTH_URL="$1"
fi

mkdir -p "$(dirname "$STATE_FILE")" "$(dirname "$LOG_FILE")" 2>/dev/null || true
touch "$LOG_FILE" 2>/dev/null || true

log() {
  printf '[%s] %s\n' "$(date '+%F %T')" "$*" >> "$LOG_FILE"
}

# 防止 cron 重叠执行
if command -v flock > /dev/null 2>&1; then
  exec 9>"$LOCK_FILE"
  if ! flock -n 9; then
    log "skip: another healthcheck is still running"
    exit 0
  fi
fi

STATE=UNKNOWN
FAIL_COUNT=0
OK_COUNT=0
LAST_ALERT_TS=0
LAST_CHECK_TS=0
if [ -f "$STATE_FILE" ]; then
  # shellcheck disable=SC1090
  . "$STATE_FILE"
fi

BODY_FILE=$(mktemp)
trap 'rm -f "$BODY_FILE"' EXIT

HTTP_CODE=$(curl -sS -o "$BODY_FILE" -w '%{http_code}' --max-time "$HEALTH_TIMEOUT" "$HEALTH_URL" 2>/dev/null)
CURL_RC=$?
[ -n "$HTTP_CODE" ] || HTTP_CODE=000

BODY_OK=1
if [ -n "$HEALTH_EXPECT_BODY" ]; then
  if grep -qF -- "$HEALTH_EXPECT_BODY" "$BODY_FILE" 2>/dev/null; then
    BODY_OK=0
  fi
else
  BODY_OK=0
fi

if [ "$CURL_RC" -eq 0 ] && [ "$HTTP_CODE" = "$HEALTH_EXPECT_STATUS" ] && [ "$BODY_OK" -eq 0 ]; then
  HEALTHY=1
else
  HEALTHY=0
fi

NOW=$(date +%s)
LAST_CHECK_TS=$NOW

json_escape() {
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g'
}

send_notification() {
  local kind="$1"
  local message="$2"

  log "NOTIFY $kind: $message"

  if [ -n "$ALERT_COMMAND" ]; then
    if ! printf '%s\n' "$message" | sh -c "$ALERT_COMMAND" >> "$LOG_FILE" 2>&1; then
      log "ALERT_COMMAND failed"
    fi
  fi

  if [ "$ALERT_PROVIDER" = "none" ]; then
    log "ALERT_PROVIDER=none, webhook skipped"
    return 0
  fi
  if [ -z "$ALERT_WEBHOOK" ]; then
    log "ALERT_WEBHOOK empty, webhook skipped"
    return 0
  fi

  local esc payload
  esc=$(json_escape "$message")
  case "$ALERT_PROVIDER" in
    wecom|dingtalk)
      payload="{\"msgtype\":\"text\",\"text\":{\"content\":\"$esc\"}}"
      ;;
    feishu)
      payload="{\"msg_type\":\"text\",\"content\":{\"text\":\"$esc\"}}"
      ;;
    slack)
      payload="{\"text\":\"$esc\"}"
      ;;
    generic)
      payload="{\"text\":\"$esc\",\"kind\":\"$kind\",\"url\":\"$HEALTH_URL\"}"
      ;;
    ntfy)
      payload="$message"
      ;;
    *)
      log "unknown ALERT_PROVIDER=$ALERT_PROVIDER, webhook skipped"
      return 1
      ;;
  esac

  if [ "$ALERT_PROVIDER" = "ntfy" ]; then
    if ! curl -sS -m 10 -X POST -H 'Title: cloud-drive health' \
      --data-binary "$payload" "$ALERT_WEBHOOK" >> "$LOG_FILE" 2>&1; then
      log "webhook failed (ntfy)"
    fi
  else
    if ! curl -sS -m 10 -X POST -H 'Content-Type: application/json' \
      --data-binary "$payload" "$ALERT_WEBHOOK" >> "$LOG_FILE" 2>&1; then
      log "webhook failed ($ALERT_PROVIDER)"
    fi
  fi
  printf '\n' >> "$LOG_FILE"
}

BASE_MSG="[cloud-drive] HTTP health | url=$HEALTH_URL | http=$HTTP_CODE | host=$(hostname) | time=$(date '+%F %T')"

if [ "$HEALTHY" -eq 1 ]; then
  OK_COUNT=$((OK_COUNT + 1))
  FAIL_COUNT=0

  if [ "$STATE" = "DOWN" ] && [ "$OK_COUNT" -ge "$RECOVER_THRESHOLD" ]; then
    STATE=UP
    LAST_ALERT_TS=$NOW
    send_notification "RECOVERED" "$BASE_MSG | state=RECOVERED | ok=$OK_COUNT/$RECOVER_THRESHOLD"
  elif [ "$STATE" = "UNKNOWN" ]; then
    STATE=UP
    log "initial check OK, state=UP"
  else
    log "check OK, state=$STATE, ok=$OK_COUNT, fail=$FAIL_COUNT"
  fi
else
  FAIL_COUNT=$((FAIL_COUNT + 1))
  OK_COUNT=0

  if [ "$FAIL_COUNT" -ge "$FAIL_THRESHOLD" ]; then
    if [ "$STATE" != "DOWN" ]; then
      STATE=DOWN
      LAST_ALERT_TS=$NOW
      send_notification "DOWN" "$BASE_MSG | state=DOWN | fail=$FAIL_COUNT/$FAIL_THRESHOLD"
    elif [ $((NOW - LAST_ALERT_TS)) -ge "$ALERT_INTERVAL_SECONDS" ]; then
      LAST_ALERT_TS=$NOW
      send_notification "DOWN_REPEAT" "$BASE_MSG | state=DOWN | fail=$FAIL_COUNT | repeat_after=${ALERT_INTERVAL_SECONDS}s"
    else
      log "still DOWN, cooldown=$((ALERT_INTERVAL_SECONDS - (NOW - LAST_ALERT_TS)))s"
    fi
  else
    log "check failed, state=$STATE, fail=$FAIL_COUNT/$FAIL_THRESHOLD, http=$HTTP_CODE"
  fi
fi

STATE_TMP="${STATE_FILE}.tmp.$$"
cat > "$STATE_TMP" <<EOF
STATE='$STATE'
FAIL_COUNT=$FAIL_COUNT
OK_COUNT=$OK_COUNT
LAST_ALERT_TS=$LAST_ALERT_TS
LAST_CHECK_TS=$LAST_CHECK_TS
EOF
mv "$STATE_TMP" "$STATE_FILE"

echo "[$(date '+%F %T')] state=$STATE http=$HTTP_CODE fail=$FAIL_COUNT ok=$OK_COUNT url=$HEALTH_URL"