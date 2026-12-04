-- 测试环境账号覆盖（仅 deploy/docker-compose.test.yml 挂载，不影响生产 seed.sql）。
-- 生产 seed 出于安全考虑禁用了 test 账号并更换了 admin 密码；
-- 后端集成测试依赖 test/test123456 与 admin/Admin@123456，这里在隔离测试库中恢复。
USE `cloud_drive`;

UPDATE `sys_user`
SET `status` = 1
WHERE `username` = 'test';

UPDATE `sys_user`
SET `password` = '$2b$10$jXYZud6pIYli.fTTI9JWtuM9UfGFtuY5LIVHSCGlwqeCpeKKN/qnW',
    `status` = 1
WHERE `username` = 'admin';