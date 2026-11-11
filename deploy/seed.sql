-- ============================================================
-- 个人云盘文件存储与分享系统 - 种子数据（开发/演示用）
-- 可重复执行；不会覆盖已存在用户的密码。
-- 测试账号：
--   admin / Admin@123456   （管理员）
--   test  / test123456     （普通用户）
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
