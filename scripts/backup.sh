#!/usr/bin/env bash
# K4：MySQL + SeaweedFS + .env 每日备份；本地保留 3 天，异地副本由 rclone 另行同步。
# 用法：/opt/cloud-drive/scripts/backup.sh
set -euo pipefail

BACKUP_DIR=/opt/cloud-drive/backup
DATE=$(date +%F)
KEEP_DAYS=3
ENV_FILE=/opt/cloud-drive/deploy/.env

mkdir -p "$BACKUP_DIR/mysql" "$BACKUP_DIR/files"

# 1. MySQL（--single-transaction 保证不锁表）
docker exec cloud-drive-mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --quick --routines cloud_drive' \
  | gzip > "$BACKUP_DIR/mysql/cloud_drive-$DATE.sql.gz"

# 2. SeaweedFS 卷目录（只读挂载，不影响写入）
docker run --rm \
  -v cloud-drive_seaweedfs-data:/data:ro \
  -v "$BACKUP_DIR/files:/backup" \
  alpine:3.20 tar czf "/backup/seaweedfs-$DATE.tar.gz" -C /data .

# 3. 密钥
cp "$ENV_FILE" "$BACKUP_DIR/cloud-drive-env-$DATE.bak"
chmod 600 "$BACKUP_DIR/cloud-drive-env-$DATE.bak"

# 4. 就地校验（备份出来打不开等于没备份）
gzip -t "$BACKUP_DIR/mysql/cloud_drive-$DATE.sql.gz"
tar tzf "$BACKUP_DIR/files/seaweedfs-$DATE.tar.gz" > /dev/null

# 5. 本地保留 3 天；长期副本靠异地同步
find "$BACKUP_DIR" -type f -mtime +"$KEEP_DAYS" -delete

echo "[$(date '+%F %T')] backup ok: $(du -sh "$BACKUP_DIR" | cut -f1)"