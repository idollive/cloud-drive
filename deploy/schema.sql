-- ============================================================
-- 个人云盘文件存储与分享系统 - 数据库初始化脚本
-- MySQL 8.0 / InnoDB / utf8mb4
-- 说明：本脚本可重复执行（IF NOT EXISTS），不会删除已有数据。
-- 注意：Docker entrypoint 以默认字符集连接执行本文件，必须显式 SET NAMES，
--       否则种子中文说明会被按 latin1 二次编码写入（历史乱码问题的根因）。
-- ============================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `cloud_drive`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

-- Docker entrypoint 会先按 --collation-server 建库，使上面的 CREATE 成为 no-op；
-- 这里显式改写库默认排序规则，保证与 CONVENTIONS 的 utf8mb4_general_ci 一致（幂等）。
ALTER DATABASE `cloud_drive`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

USE `cloud_drive`;

-- ------------------------------------------------------------
-- 1. 用户表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`        VARCHAR(32)     NOT NULL                COMMENT '登录名',
  `password`        VARCHAR(100)    NOT NULL                COMMENT 'BCrypt 密码哈希',
  `nickname`        VARCHAR(32)     DEFAULT NULL            COMMENT '昵称',
  `email`           VARCHAR(64)     DEFAULT NULL            COMMENT '邮箱',
  `phone`           VARCHAR(20)     DEFAULT NULL            COMMENT '手机号',
  `avatar`          VARCHAR(255)    DEFAULT NULL            COMMENT '头像',
  `role`            VARCHAR(16)     NOT NULL DEFAULT 'USER' COMMENT 'USER/ADMIN',
  `token_version`   INT             NOT NULL DEFAULT 0      COMMENT '认证代次：改密/禁用后自增',
  `status`          TINYINT         NOT NULL DEFAULT 1      COMMENT '1 正常 0 禁用',
  `quota_bytes`     BIGINT UNSIGNED NOT NULL DEFAULT 5368709120 COMMENT '总配额（字节）',
  `used_bytes`      BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '已用容量（字节）',
  `last_login_time` DATETIME        DEFAULT NULL            COMMENT '最近登录时间',
  `create_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  KEY `idx_sys_user_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户表';

-- ------------------------------------------------------------
-- 2. 文件夹表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `folder` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`      BIGINT UNSIGNED NOT NULL                COMMENT '所属用户',
  `parent_id`    BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '父目录，0 为根',
  `name`         VARCHAR(128)    NOT NULL                COMMENT '目录名',
  `path`         VARCHAR(1000)   NOT NULL DEFAULT '/'    COMMENT '物化路径，如 /1/5/',
  `depth`        INT             NOT NULL DEFAULT 1      COMMENT '层级',
  `create_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`   TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除',
  `deleted_time` DATETIME        DEFAULT NULL            COMMENT '删除时间',
  PRIMARY KEY (`id`),
  KEY `idx_folder_user_parent` (`user_id`, `parent_id`, `is_deleted`),
  KEY `idx_folder_path` (`user_id`, `path`(255))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件夹表';

-- ------------------------------------------------------------
-- 3. 文件元数据表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `file_info` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`         BIGINT UNSIGNED NOT NULL                COMMENT '所属用户',
  `folder_id`       BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '所在目录，0 为根',
  `name`            VARCHAR(255)    NOT NULL                COMMENT '文件名',
  `ext`             VARCHAR(32)     DEFAULT NULL            COMMENT '扩展名（小写）',
  `size`            BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '字节数',
  `sha256`          CHAR(64)        NOT NULL                COMMENT '内容指纹',
  `object_key`      VARCHAR(255)    NOT NULL                COMMENT '对象存储键',
  `mime_type`       VARCHAR(128)    DEFAULT NULL            COMMENT 'MIME 类型',
  `current_version` INT             NOT NULL DEFAULT 1      COMMENT '当前版本号',
  `create_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除',
  `deleted_time`    DATETIME        DEFAULT NULL            COMMENT '删除时间',
  PRIMARY KEY (`id`),
  KEY `idx_file_user_folder` (`user_id`, `folder_id`, `is_deleted`),
  KEY `idx_file_sha256` (`sha256`),
  KEY `idx_file_name` (`user_id`, `name`),
  KEY `idx_file_deleted` (`user_id`, `is_deleted`, `deleted_time`),
  KEY `idx_file_object_key` (`object_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件元数据表';

-- ------------------------------------------------------------
-- 4. 上传会话表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `upload_task` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `upload_id`        CHAR(36)        NOT NULL                COMMENT '会话 UUID',
  `user_id`          BIGINT UNSIGNED NOT NULL                COMMENT '上传用户',
  `file_name`        VARCHAR(255)    NOT NULL                COMMENT '文件名',
  `file_sha256`      CHAR(64)        NOT NULL                COMMENT '完整文件哈希',
  `file_size`        BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '文件大小',
  `chunk_size`       INT UNSIGNED    NOT NULL DEFAULT 5242880 COMMENT '分片大小',
  `total_chunks`     INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '分片总数',
  `uploaded_chunks`  INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '已上传分片数',
  `target_folder_id` BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '目标目录',
  `status`           TINYINT         NOT NULL DEFAULT 0      COMMENT '0 上传中 1 完成 2 过期',
  `expire_time`      DATETIME        NOT NULL                COMMENT '过期时间',
  `create_time`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upload_task_upload_id` (`upload_id`),
  KEY `idx_upload_task_user` (`user_id`, `status`),
  KEY `idx_upload_task_expire` (`expire_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='上传会话表';

-- ------------------------------------------------------------
-- 5. 分片表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `upload_chunk` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `upload_id`       CHAR(36)        NOT NULL                COMMENT '会话 UUID',
  `chunk_index`     INT UNSIGNED    NOT NULL                COMMENT '分片序号（从 0 开始）',
  `chunk_size`      INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '分片大小',
  `chunk_sha256`    CHAR(64)        DEFAULT NULL            COMMENT '分片哈希',
  `temp_object_key` VARCHAR(255)    NOT NULL                COMMENT '分片临时对象键',
  `status`          TINYINT         NOT NULL DEFAULT 1      COMMENT '1 有效 0 失效',
  `create_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upload_chunk` (`upload_id`, `chunk_index`),
  KEY `idx_upload_chunk_upload` (`upload_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='分片表';

-- ------------------------------------------------------------
-- 6. 文件版本表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `file_version` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `file_id`     BIGINT UNSIGNED NOT NULL                COMMENT '文件 ID',
  `version_no`  INT             NOT NULL                COMMENT '版本号',
  `object_key`  VARCHAR(255)    NOT NULL                COMMENT '该版本对象键',
  `size`        BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '版本大小',
  `sha256`      CHAR(64)        NOT NULL                COMMENT '版本指纹',
  `remark`      VARCHAR(255)    DEFAULT NULL            COMMENT '备注',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_version` (`file_id`, `version_no`),
  KEY `idx_file_version_object` (`object_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件版本表';

-- ------------------------------------------------------------
-- 7. 分享表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `share_link` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`        BIGINT UNSIGNED NOT NULL                COMMENT '分享者',
  `target_type`    TINYINT         NOT NULL DEFAULT 1      COMMENT '1 文件 2 文件夹',
  `target_id`      BIGINT UNSIGNED NOT NULL                COMMENT '目标 ID',
  `share_code`     CHAR(8)         NOT NULL                COMMENT '8 位分享码',
  `extract_code`   VARCHAR(100)    DEFAULT NULL            COMMENT '提取码 BCrypt 哈希',
  `permission`     VARCHAR(16)     NOT NULL DEFAULT 'DOWNLOAD' COMMENT 'PREVIEW/DOWNLOAD/UPLOAD',
  `expire_time`    DATETIME        DEFAULT NULL            COMMENT '过期时间，NULL 永久',
  `max_downloads`  INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '最大下载次数，0 不限',
  `download_count` INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '已下载次数',
  `visit_count`    INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '访问次数',
  `status`         TINYINT         NOT NULL DEFAULT 1      COMMENT '1 有效 0 取消 2 过期',
  `create_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`     TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_share_link_code` (`share_code`),
  KEY `idx_share_link_user` (`user_id`, `status`),
  KEY `idx_share_link_expire` (`expire_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='分享表';

-- ------------------------------------------------------------
-- 8. 分享访问日志表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `share_access_log` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `share_id`   BIGINT UNSIGNED NOT NULL                COMMENT '分享 ID',
  `visitor_ip` VARCHAR(45)     DEFAULT NULL            COMMENT '访问 IP',
  `user_agent` VARCHAR(255)    DEFAULT NULL            COMMENT '浏览器 UA',
  `action`     VARCHAR(16)     NOT NULL                COMMENT 'VIEW/DOWNLOAD/UPLOAD',
  `success`    TINYINT         NOT NULL DEFAULT 1      COMMENT '1 成功 0 失败',
  `detail`     VARCHAR(255)    DEFAULT NULL            COMMENT '失败原因/文件名',
  `create_time` DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '访问时间',
  PRIMARY KEY (`id`),
  KEY `idx_share_access_share` (`share_id`, `create_time`),
  KEY `idx_share_access_ip` (`visitor_ip`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='分享访问日志表';

-- ------------------------------------------------------------
-- 9. 标签表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `file_tag` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL                COMMENT '所属用户',
  `name`        VARCHAR(32)     NOT NULL                COMMENT '标签名',
  `color`       VARCHAR(16)     DEFAULT NULL            COMMENT '颜色',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_tag` (`user_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标签表';

-- ------------------------------------------------------------
-- 10. 文件-标签关联表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `file_tag_rel` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `file_id`     BIGINT UNSIGNED NOT NULL                COMMENT '文件 ID',
  `tag_id`      BIGINT UNSIGNED NOT NULL                COMMENT '标签 ID',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '打标签时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_tag_rel` (`file_id`, `tag_id`),
  KEY `idx_file_tag_rel_tag` (`tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件-标签关联表';

-- ------------------------------------------------------------
-- 11. 操作日志表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `operation_log` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED DEFAULT NULL            COMMENT '操作人',
  `module`      VARCHAR(32)     NOT NULL                COMMENT '模块',
  `action`      VARCHAR(32)     NOT NULL                COMMENT '动作',
  `target_type` VARCHAR(16)     DEFAULT NULL            COMMENT '目标类型',
  `target_id`   BIGINT UNSIGNED DEFAULT NULL            COMMENT '目标 ID',
  `detail`      VARCHAR(500)    DEFAULT NULL            COMMENT '描述',
  `ip`          VARCHAR(45)     DEFAULT NULL            COMMENT '来源 IP',
  `user_agent`  VARCHAR(255)    DEFAULT NULL            COMMENT 'UA',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '时间',
  PRIMARY KEY (`id`),
  KEY `idx_op_log_user` (`user_id`, `create_time`),
  KEY `idx_op_log_module` (`module`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='操作日志表';

-- ------------------------------------------------------------
-- 12. 系统配置表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_config` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key`   VARCHAR(64)     NOT NULL                COMMENT '配置键',
  `config_value` VARCHAR(500)    NOT NULL                COMMENT '配置值',
  `remark`       VARCHAR(255)    DEFAULT NULL            COMMENT '说明',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统配置表';

-- ------------------------------------------------------------
-- 初始配置
-- ------------------------------------------------------------
INSERT INTO `sys_config` (`config_key`, `config_value`, `remark`) VALUES
  ('register_enabled',        'true',        '是否开放注册'),
  ('default_quota_bytes',     '5368709120',  '默认配额 5GB'),
  ('max_file_size',           '2147483648',  '单文件上限 2GB'),
  ('recycle_retention_days',  '30',          '回收站保留天数'),
  ('share_max_expire_days',   '30',          '分享最大有效期天数（0 表示不限）')
ON DUPLICATE KEY UPDATE `config_key` = `config_key`;
