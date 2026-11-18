-- ============================================================
-- 修复：sys_config.remark 中文说明乱码
-- 原因：早期 schema.sql 未显式 SET NAMES utf8mb4，Docker 初始化时按默认
--       客户端字符集写入，中文被二次编码（UTF-8 字节被当作 latin1）。
-- 处理：按 config_key 覆盖为正确中文说明；幂等，可重复执行。
-- 适用：已有数据卷（新数据卷由 schema.sql 直接写入正确值）。
-- ============================================================

UPDATE `sys_config` SET `remark` = '是否开放注册' WHERE `config_key` = 'register_enabled';
UPDATE `sys_config` SET `remark` = '默认配额 5GB' WHERE `config_key` = 'default_quota_bytes';
UPDATE `sys_config` SET `remark` = '单文件上限 2GB' WHERE `config_key` = 'max_file_size';
UPDATE `sys_config` SET `remark` = '回收站保留天数' WHERE `config_key` = 'recycle_retention_days';
UPDATE `sys_config` SET `remark` = '分享最大有效期天数（0 表示不限）' WHERE `config_key` = 'share_max_expire_days';
