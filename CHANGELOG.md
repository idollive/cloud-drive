# Changelog

本文件记录项目的用户可见变更，格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [Unreleased]

### 变更

- 生产部署环境完成迁移，补充预构建镜像、端口收口与 2C2G 限额方案；具体实例、网络与域名信息仅保存在本地运维资料，不随公开仓库发布。
- 2026-12-03 IP 临时模式上线：新增 `deploy/docker-compose.prod.yml`（预构建镜像、2C2G 限额、端口收口）、`scripts/backup.sh`、`restore-drill.sh`、`rollback.sh`、`healthcheck.sh`；生产关闭 springdoc/knife4j；前端 Nginx 透传 `X-Forwarded-For`；`seed.sql` 当时回填生产管理员哈希、test 默认禁用（该历史状态已由当前 `seed.sql` 的默认启用取代）。验收记录仅保存在本地，不随公开仓库发布。
- 2026-12-14 默认账户口径调整：`deploy/seed.sql` 初始创建 `admin/Admin@123456` 与 `test/test123456`（均默认启用，首次登录后必须改密）；README、快速使用与部署文档同步该口径，移除 `demo` 提权管理员等替代路径。
- HTTP 健康告警：`scripts/healthcheck.sh` 支持 HTTP 状态码/响应体校验、连续失败 DOWN、连续成功 RECOVERED、30 分钟重复告警冷却、状态文件；通知支持 ntfy / 企业微信 / 钉钉 / 飞书 / Slack / generic / 自定义命令；新增 `scripts/healthcheck.env.example`（完整说明见脚本注释）。
- 公开化准备：新增 `CODE_OF_CONDUCT.md` 与 GitHub Issue/PR 模板；`README`/`CONTRIBUTING` 测试基线更新为 85 个后端测试。
- 公开化脱敏：编排与 `application*.yml` 的口令变量改为 `.env` 必填（`${VAR:?}` / `CHANGE_ME` 模板）；应用账号口径统一为 `admin/Admin@123456`、`test/test123456`（初始口令，首次登录后必须修改）与 `demo/demo2` 演示账号（`Demo@123456`，普通用户）；移除个人绝对路径与个人材料引用；`.gitignore` 忽略本地部署执行记录与工具目录。
- 文档重组：`README` 作为唯一入口，公开文档按「快速使用 → 使用手册 → 项目接口 → 项目组成」组织；开发计划、任务卡、审查/测试报告、发布过程与个人材料移入本地 `docs-internal/`，不随公开仓库发布。

### 安全

- 公开化前已重写本地历史，清理内部文档、旧 Lighthouse 报告与早期提交中的示例凭据；当前公开历史与工作树均不含内部资料（隔离测试夹具 `seed-test.sql` 除外）。

## [1.1.0] - 2026-12-13

### 修复

- 分享在线预览中文乱码：`presignInlineUrl` 对 `text/*`（含 Markdown/txt/csv）及 json/xml/js 在预签名 URL 上通过 `response-content-type` 补 `; charset=UTF-8`；非文本文件保持对象原元数据，不影响图片、PDF 等。
- 我的分享删除入口：已取消（`status`=0）、已过期（`status`=2）及有效但已过 `expireTime` 的分享可删除，软删除（置 `is_deleted=1`，不改 `status`）移入回收站；新增 `DELETE /api/v1/shares/{id}/recycle`，其余状态返回 `SHARE_PERMISSION_DENIED(40005)`。

### 变更

- 后端版本号升级至 1.1.0（`pom.xml`）。
- 回收站新增 `share` 类型，复用现有恢复、彻底删除、清空机制。

## [1.0.0] - 2026-11-30

正式版交付：功能闭环、安全收口、前端体验升级、工程化与发布工程建设完成。

### 新增

- 用户与认证：注册、登录、JWT、登录锁定、Token 版本失效、管理员重置密码。
- 文件与文件夹：目录树、面包屑、重命名、移动、复制、分片上传、断点续传、秒传（哈希去重）、配额与签名 URL 下载。
- 分享：公开/提取码/登录可见三种权限、有效期、下载次数限制、访问统计与限流、游客上传投递、我的分享。
- 回收站与版本：软删除、还原、彻底删除、覆盖上传留版本、版本回滚、定时清理。
- 标签与检索：标签管理、按名称/类型/时间/大小组合检索。
- 系统管理：用户与配额、操作日志、存储统计、运行配置、对象存储 GC。
- 体验增强：文件夹 ZIP 打包、批量下载/移动/删除、在线预览、暗色模式。
- 工程化：独立测试中间件与一键测试、traceId 贯穿日志、性能复测脚本、发布检查脚本。
- 发布工程：gitleaks 全历史密钥扫描、MIT 许可证、贡献指南、Issue/PR 模板、第三方许可证清单。

### 变更

- 前端重构为设计 token + 基础组件层，统一加载/空/错误三态、响应式布局与可访问性。
- 生产基线调整为华为 Flexus 2 vCPU / 2GB / 40GiB 系统盘 / 3Mbps；部署通过「华为云插件」操作。
- 代码托管由 GitHub 调整为 GitCode。

### 修复

- 修复分享下载次数超限时页面直接显示原始 JSON（真实后端 40004 回归）。
- 修复空目录渲染空 `role="tree"`、表头对比度不足、分页 select 缺少 `aria-label` 等无障碍问题。
- 修复 Redis/S3 故障时上传与下载的降级与错误提示。

### 安全

- 练习与生产密钥分离；生产环境拒绝默认 `JWT_SECRET` 启动。
- 对象存储 GC 带宽限期；回收站与版本按保留期清理；上传类型白名单。
- 全历史扫描 66 个提交、0 密钥泄露；仓库体积 3.78 MiB；无超过 5 MiB 的历史对象。

### 已知问题

- 2C2G 生产环境的大文件并发上传受 3Mbps 带宽限制，不作为并发验收项。
- 性能复测在容器拓扑下相对基线劣化超过 20%，绝对目标（P95 < 500ms）已达成，待 K 阶段同拓扑复测。
- WebDAV 仅完成设计，未实现。

### 升级说明

1. 备份数据库与对象存储。
2. 对比 `deploy/.env.example` 更新生产 `.env`：`JWT_SECRET`、MySQL/S3 凭证、`CORS_ALLOWED_ORIGINS`、`SHARE_PUBLIC_BASE_URL`。
3. `docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --build`。
4. 验证 `GET /api/v1/health`、登录、上传、分享下载与回收站还原。
5. 回滚：切回上一镜像 tag 并恢复备份。

[1.0.0]: https://github.com/idollive/cloud-drive/releases/tag/v1.0.0
[1.1.0]: https://github.com/idollive/cloud-drive/releases/tag/v1.1.0
