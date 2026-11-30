# scripts 脚本索引

> 面向本地开发、CI 与 GitCode 发布。Windows 下同时提供 `.bat`（双击/CMD）与 `.ps1`（PowerShell，支持参数）；`.bat` 是 `.ps1` 的薄包装，实际逻辑在 `.ps1`。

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
├─ test-backend.ps1/.sh      独立测试中间件 + 后端测试（CI/本地）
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

## 测试与 CI

| 脚本 | 用途 |
| --- | --- |
| `test-backend.ps1` | Windows：拉起 `deploy/docker-compose.test.yml`（MySQL 3407 / Redis 6380 / S3 9333）→ 等建桶 → `mvn test` → 清理 |
| `test-backend.sh` | Linux/macOS 同上 |
| `tests/security-tests.mjs` | 认证、越权、分享、上传、Redis/S3 故障、GC、回收站回归；默认 49 个检查点 |
| `tests/perf.mjs` | 列表/检索/并发列表 P50/P95/P99 与并发上传；默认账号 `test/test123456` |

GitCode Action 配置在 `.gitcode/workflows/ci.yml`：push `main`/`dev` 与 PR 触发，后端直接复用 `deploy/docker-compose.test.yml`（MySQL 3407 / Redis 6380 / S3 9333），前端 `pnpm install --frozen-lockfile && pnpm build`；Maven 与 pnpm store 使用 `cache` 插件。`.github/workflows/ci.yml` 仅保留为 GitHub Actions 兼容参考，GitCode 不读取。

仓库卫生检查：`powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1`（gitleaks 官方镜像扫描全部历史；0 泄露、无 >5MB 对象、仓库 <20MB 时退出码 0）。

## 演示数据

```powershell
node scripts/seed-demo.mjs
```

素材已内置在 `scripts/demo-assets/`，无需 Python/Pillow；默认请求 `http://127.0.0.1:8090/api/v1`，可用 `BASE` 覆盖。

## 托管与发布说明

- 生产/服务器发布使用生产版 `deploy/docker-compose.prod.yml`（K1 产出；本地 dev 用 `deploy/docker-compose.yml`）；代码托管使用 GitCode，镜像推 SWR，部署通过智能体连接器「华为云插件」操作华为 Flexus ECS。本仓库没有 `scripts/start-all.sh`，Linux 服务器直接使用 `docker compose`（见 docs/10）。
- 备份/回滚脚本属于阶段 K，见 `docs/10`、`docs/11`；当前未提供。
- 提交前请确保 `.env`、`target/`、`node_modules/`、`.tmp/` 不入库。