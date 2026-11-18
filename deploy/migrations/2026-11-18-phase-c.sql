-- ============================================================
-- 增量迁移：阶段 C 基础设施 + 技术债 TD1/TD4
-- 适用库：cloud_drive（MySQL 8.0）；可重复执行。
-- ============================================================

-- TD1：sys_user 增加认证代次（改密/禁用后自增，旧 Token 立即失效）
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'token_version');
SET @ddl := IF(@has_col = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `token_version` INT NOT NULL DEFAULT 0 COMMENT ''认证代次：改密/禁用后自增'' AFTER `role`',
  'SELECT 1');
PREPARE stmt_tv FROM @ddl; EXECUTE stmt_tv; DEALLOCATE PREPARE stmt_tv;

-- TD4：file_info.object_key 索引（版本/分享/回收站按对象键清理时避免全表扫描）
SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'file_info' AND INDEX_NAME = 'idx_file_object_key');
SET @ddl2 := IF(@has_idx = 0,
  'ALTER TABLE `file_info` ADD KEY `idx_file_object_key` (`object_key`)',
  'SELECT 1');
PREPARE stmt_ok FROM @ddl2; EXECUTE stmt_ok; DEALLOCATE PREPARE stmt_ok;

-- 分享访问日志按分享统计（已有 idx_share_access_share，无需新增）
-- 版本表 uk_file_version + idx_file_version_object 已满足 C4
