#!/usr/bin/env bash
# K4：恢复演练。只恢复到临时库/临时卷，不触碰生产数据。
# 用法：/opt/cloud-drive/scripts/restore-drill.sh [YYYY-MM-DD]
set -euo pipefail

DATE="${1:-$(date +%F)}"
ENV_FILE=/opt/cloud-drive/deploy/.env
BACKUP_DIR=/opt/cloud-drive/backup
MYSQL_DUMP="$BACKUP_DIR/mysql/cloud_drive-$DATE.sql.gz"
SEAWEED_TAR="$BACKUP_DIR/files/seaweedfs-$DATE.tar.gz"

[ -f "$MYSQL_DUMP" ] || { echo "missing $MYSQL_DUMP"; exit 1; }

ROOTPW=$(grep '^MYSQL_ROOT_PASSWORD=' "$ENV_FILE" | cut -d= -f2-)
T0=$(date +%s)

docker exec -i cloud-drive-mysql mysql -uroot -p"$ROOTPW" \
  -e "DROP DATABASE IF EXISTS cloud_drive_restore; CREATE DATABASE cloud_drive_restore;"
zcat "$MYSQL_DUMP" | docker exec -i cloud-drive-mysql mysql -uroot -p"$ROOTPW" cloud_drive_restore

docker exec -i cloud-drive-mysql mysql -uroot -p"$ROOTPW" -e "
SELECT 'prod' src, COUNT(*) AS files FROM cloud_drive.file_info
UNION ALL
SELECT 'bak', COUNT(*) FROM cloud_drive_restore.file_info;
SELECT 'prod' src, COUNT(*) AS users FROM cloud_drive.sys_user
UNION ALL
SELECT 'bak', COUNT(*) FROM cloud_drive_restore.sys_user;
"

if [ -f "$SEAWEED_TAR" ]; then
  docker volume create seaweedfs-restore > /dev/null
  docker run --rm -v seaweedfs-restore:/data -v "$BACKUP_DIR/files:/backup" \
    alpine:3.20 tar xzf "/backup/seaweedfs-$DATE.tar.gz" -C /data
  echo "restored files: $(docker run --rm -v seaweedfs-restore:/data alpine:3.20 sh -c 'find /data -type f | wc -l')"
  docker volume rm seaweedfs-restore > /dev/null
fi

docker exec -i cloud-drive-mysql mysql -uroot -p"$ROOTPW" \
  -e "DROP DATABASE cloud_drive_restore;"

T1=$(date +%s)
echo "[$(date '+%F %T')] restore drill ok: $((T1 - T0))s"