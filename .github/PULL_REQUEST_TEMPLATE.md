## 改了什么

<!-- 一句话说明变更；关联 Issue 用 #编号。 -->

## 为什么

## 怎么验证

- [ ] 后端：`powershell -ExecutionPolicy Bypass -File scripts\test-backend.ps1` → 85/85
- [ ] 前端：`cd frontend; pnpm build` → 成功
- [ ] 仓库扫描：`powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1` → 0 泄露
- [ ] 手工路径（登录/上传/分享/回收站等）：

## 检查清单

- [ ] 目标分支为 `dev`
- [ ] 提交信息符合 Conventional Commits
- [ ] 新增/修改行为有测试，未删除或跳过用例
- [ ] 相关文档已同步（docs/02、03 与 docs/快速使用 等）
- [ ] 未提交 `.env`、证书、日志、构建产物
- [ ] 已说明回滚方式

## 风险与回滚

<!-- 兼容性、数据迁移、配置变更；回滚步骤。 -->
