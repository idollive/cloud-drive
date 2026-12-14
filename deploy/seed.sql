-- ============================================================
-- 个人云盘文件存储与分享系统 - 种子数据（开发/演示用）
-- 仅在 MySQL 数据卷首次初始化时执行；可重复执行，但不会覆盖已存在用户的密码。
-- 默认账号（首次登录后请立即修改口令）：
--   admin / Admin@123456 （管理员，启用）
--   test  / test123456   （普通用户，启用）
-- ============================================================

USE `cloud_drive`;
SET NAMES utf8mb4;

INSERT INTO `sys_user` (`username`, `password`, `nickname`, `email`, `role`, `status`, `quota_bytes`)
VALUES
  ('admin', '$2b$10$jXYZud6pIYli.fTTI9JWtuM9UfGFtuY5LIVHSCGlwqeCpeKKN/qnW', '系统管理员', 'admin@cloud-drive.local', 'ADMIN', 1, 5368709120),
  ('test',  '$2b$10$LmIUhNZyZv6551bRYBgvqubHH7Rg3CdxxIdtq4iYwOUHP8Vn9BmRG', '测试用户',   'test@cloud-drive.local',  'USER',  1, 5368709120)
ON DUPLICATE KEY UPDATE
  `nickname` = VALUES(`nickname`),
  `email`    = VALUES(`email`),
  `role`     = VALUES(`role`),
  `status`   = VALUES(`status`);
