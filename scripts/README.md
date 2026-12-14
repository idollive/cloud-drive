# scripts 脚本索引

> 面向本地开发、测试与 GitCode 发布。Windows 下同时提供 `.bat`（双击/CMD）与 `.ps1`（PowerShell，支持参数）；`.bat` 是 `.ps1` 的薄包装，实际逻辑在 `.ps1`。

## 目录结构

```
scripts/
├─ README.md                 本索引
├─ demo-assets/              seed-demo.mjs 使用的 6 个演示素材（docx/xlsx/zip/png/csv/md）
├─ tests/                    回归脚本
│  ├─ security-tests.mjs
│  ├─ perf.mjs
│  └─ README.md
├─ start-all.bat/.ps1        一键启动全栈（自动补 .env/JWT_SECRET、端口预检、等待健康）
├─ stop-all.bat/.ps1         停止全栈，保留数据卷
├─ start-middleware.bat/.ps1 只启动 MySQL/Redis/SeaweedFS
├─ stop-middleware.bat/.ps1  只停止中间件
├─ stop-dev.bat/.ps1         按命令行停本机 dev 后端/Vite，避免 8080 冲突
├─ build-backend.bat/.ps1    本机 JDK17 + Maven 构建后端 jar
├─ test-backend.ps1/.sh      独立测试中间件 + 后端测试（本地）
├─ healthcheck.sh            HTTP 健康检查 + 告警状态机（生产，cron 每 5 分钟）
├─ healthcheck.env.example   健康告警配置模板（不含真实 Webhook）
├─ backup.sh                 生产备份：MySQL + SeaweedFS + .env
├─ restore-drill.sh          恢复演练：临时库 + 临时卷，不影响生产
├─ rollback.sh               回滚 backend/frontend 到指定镜像 tag
├─ security/                 仓库安全扫描
│  └─ scan-repo.ps1          gitleaks 全历史 + 敏感文件/大对象/仓库体积
└─ seed-demo.mjs             幂等创建 demo/demo2 账号、目录、文件、标签、分享
```

## 启停与构建

| 场景 | 命令 |
| --- | --- |
| 一键启动全栈 | `scripts\start-all.bat` |
| 停止全栈（保留数据） | `scripts\stop-all.bat` |
| 只启动中间件 | `scripts\start-middleware.bat` |
| 只停止中间件 | `scripts\stop-middleware.bat` |
| 启动前清理 dev 进程 | `scripts\stop-dev.bat` |
| 一键启动并清理 dev | `scripts\start-all.bat -StopDev` |
| 本机构建后端 | `scripts\build-backend.bat` |
| 只看会停哪些进程 | `scripts\stop-dev.ps1 -DryRun` |

## 测试与本地验证

| 脚本 | 用途 |
| --- | --- |
| `test-backend.ps1` | Windows：拉起 `deploy/docker-compose.test.yml`（MySQL 3407 / Redis 6380 / S3 9333）→ 等建桶 → `mvn test` → 清理 |
| `test-backend.sh` | Linux/macOS 同上 |
| `tests/security-tests.mjs` | 认证、越权、分享、上传、Redis/S3 故障、GC、回收站回归；默认 49 个检查点 |
| `tests/perf.mjs` | 列表/检索/并发列表 P50/P95/P99 与并发上传；默认账号 `demo/Demo@123456`（先运行 `node scripts\seed-demo.mjs`） |

提交与发布前统一运行 `scripts\release-check.ps1`：后端测试 → 前端 `pnpm build` → 仓库密钥扫描。`test-backend.ps1` 使用 `deploy/docker-compose.test.yml`（MySQL 3407 / Redis 6380 / S3 9333），结束后自动清理。

## 生产运维（服务器）

| 脚本 | 用途 |
| --- | --- |
| `healthcheck.sh` | HTTP 健康检查 + 状态机 + Webhook 通知；cron 每 5 分钟；配置见 `healthcheck.env.example` 与 `docs/14` |
| `backup.sh` | 每日 03:00：MySQL `mysqldump` + SeaweedFS tar + `.env`，本地保留 3 天 |
| `restore-drill.sh` | 恢复到临时库/临时卷并核对行数/文件数，不影响生产 |
| `rollback.sh <tag>` | 切回上一版本镜像 tag，健康检查失败返回非 0 |

健康告警的完整配置、状态机、ntfy/企业微信/飞书/钉钉示例见 [docs/14-HTTP健康告警使用说明.md](../docs/14-HTTP%E5%81%A5%E5%BA%B7%E5%91%8A%E8%AD%A6%E4%BD%BF%E7%94%A8%E8%AF%B4%E6%98%8E.md)。

仓库卫生检查：`powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1`（gitleaks 官方镜像扫描全部历史；0 泄露、无 >5MB 对象、仓库 <20MB 时退出码 0）。

## 演示数据

```powershell
node scripts/seed-demo.mjs
```

素材已内置在 `scripts/demo-assets/`，无需 Python/Pillow；默认请求 `http://127.0.0.1:8090/api/v1`，可用 `BASE` 覆盖。

## 托管与发布说明

- 生产/服务器发布使用生产版 `deploy/docker-compose.prod.yml`（K1 产出；本地 dev 用 `deploy/docker-compose.yml`）；代码托管使用 GitCode，镜像推 TCR，部署目标腾讯云轻量应用服务器（Ubuntu 24.04 LTS），通过控制台「遨驰终端」/ 手动 SSH 操作。本仓库没有 `scripts/start-all.sh`，Linux 服务器直接使用 `docker compose`（见 docs/10）。
- 备份/回滚/健康告警脚本见 `docs/10`、`docs/11`、`docs/14`；`health-alert.env` 不入库。
- 提交前请确保 `.env`、`target/`、`node_modules/`、`.tmp/` 不入库。
