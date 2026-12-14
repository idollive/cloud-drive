# AGENTS.md — 给 AI agent 的仓库须知

> 本文件面向在本仓库上工作的 AI agent。人类开发规范见 [CONVENTIONS.md](CONVENTIONS.md)（开发契约，优先级更高）；本文件只补充「环境事实 + 禁区 + 命令 + 交付纪律」。
> 任务入口：`docs-internal/agents/README.md`（仅本地保留，不随公开仓库发布）。一次只做一张任务卡，不要并行铺开。

## 1. 项目是什么

个人云盘文件存储与分享系统。
Spring Boot 3.2 + Vue 3 + MySQL 8 + Redis 7 + SeaweedFS（S3）+ Nginx + Docker Compose。
单人开发、文档先行；公开文档见 `docs/快速使用.md`、`docs/使用手册.md`、`docs/03-接口设计.md`、`docs/项目组成.md`、`docs/02-数据库设计.md`。

## 2. 环境事实（Windows + MSYS Bash）

| 项 | 事实 |
| --- | --- |
| Shell | MSYS bash。路径可写 `C:/...` 或 `/c/...`；**不要**用 PowerShell 语法 |
| JDK | `C:/Program Files/Java/jdk-17`（默认 `java` 是 25，必须显式用 17） |
| Maven | 未独立安装，用 IntelliJ 自带：见下方 `.tmp/mvn17.bat` 重建说明 |
| Docker | Docker Desktop 必须已启动；docker 命令在沙箱下需要提权（danger-full-access） |
| 端口 | dev：后端 8080、Vite 5173；compose：后端 8080、前端 8090（`BACKEND_HOST_PORT`/`FRONTEND_HOST_PORT`） |
| 8080 冲突 | 8080 既可能是本机 dev 后端，也可能是 compose 后端；二者不能同时运行。不要盲 kill，先用 `Get-CimInstance Win32_Process -Filter "ProcessId=<pid>"` 核对命令行 |
| 容器名 | `cloud-drive-mysql`（宿主 3307）、`cloud-drive-redis`（6379）、`cloud-drive-seaweedfs`（8333/8888） |
| 数据库 | 库 `cloud_drive`，账号 `cloud`（密码见 `deploy/.env`，模板 `CHANGE_ME`）；schema 与 seed 在 `deploy/` |
| 应用账号 | 种子内置 `admin`（初始口令 `Admin@123456`）、`test`（初始口令 `test123456`，均默认启用，首次登录后必须修改）；`demo/Demo@123456`、`demo2/Demo@123456` 由 `scripts/seed-demo.mjs` 可选创建，均为普通用户 |

`.tmp/mvn17.bat` 重建（含本机绝对路径，未入库；`.tmp/` 被清空时按下面重建，不要提交此脚本）：

```bat
@echo off
set "JAVA_HOME=C:\Program Files\Java\jdk-17"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "MVN=C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
call "%MVN%" %*
```

运行方式（MSYS 下必须用 `MSYS_NO_PATHCONV=1 cmd.exe /c`，否则 `//c` 会掉进交互式 cmd）：

```bash
cd backend && MSYS_NO_PATHCONV=1 cmd.exe /c "..\.tmp\mvn17.bat -o test"
```

## 3. 常用命令（验收就靠这几条）

```bash
# 后端全量单测 + 打包（当前基线：Tests run: 85, Failures: 0, Errors: 0）
cd backend && MSYS_NO_PATHCONV=1 cmd.exe /c "..\.tmp\mvn17.bat -o package"

# 前端构建（依赖由 pnpm-lock.yaml 锁定；当前基线：vite build 成功）
cd frontend && pnpm build

# 全栈启动（compose 默认已是 8080/8090，无需再给环境变量）
cd deploy && docker compose up -d --build
# 或在仓库根：powershell -ExecutionPolicy Bypass -File scripts/start-all.ps1

# 先停本机 dev 后端(8080)/Vite(5173)，再起容器（-DryRun 只看不杀）
scripts\stop-dev.bat
powershell -ExecutionPolicy Bypass -File scripts/start-all.ps1 -StopDev

# 健康检查
curl -s http://127.0.0.1:8080/api/v1/health

# 仓库卫生（gitleaks 全历史 + 敏感文件/大对象/体积）
powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1
```

已知构建坑：后端进程运行中会锁住 `backend/target/cloud-drive-1.1.0.jar`，`spring-boot:repackage` 报 `Unable to rename ... to ...jar.original`。先停后端，或在隔离副本目录构建。

## 4. 禁区（硬约束）

1. **不盲杀端口占用进程**：8080 既可能是本机 dev 后端，也可能是 compose 后端；先用 `Get-CimInstance Win32_Process -Filter "ProcessId=<pid>"` 核对命令行再处理；**禁止盲目 kill 8080**。
2. **不提交** `.env`、`backend/target/`、`frontend/node_modules/`、`frontend/dist/`、日志、`.tmp/`、IDE 配置。
3. **不擅自改已冻结契约**：docs/02 表结构、docs/03 接口与错误码；确需改时同步文档并在提交信息里说明。
4. **不为变绿而改测试**：测试变红先定位根因；禁止删除/跳过用例、放宽断言来「通过」。
5. **不拆 `ShareServiceImpl`（1059 行）**：STD-01 已明确评估后不做，维护成本高、回归风险大。
6. **不引入新中间件/新框架**：技术栈已定稿；新增依赖需先说明理由并获人工确认。
7. 不在 `main` 上直接开发；工作分支 `dev`。

## 5. 提交纪律

- Conventional Commits + 中文描述：`fix(share): 下载计数改为成功后再计`。
- scope：`auth/file/folder/share/upload/admin/tag/recycle/test/docs/deploy/security`。
- 一次提交只做一件事；文档与代码可分两个提交。
- 提交前 `git status` + `git diff` 自查，确认无密钥、无构建产物。
- 多行提交信息用 `git commit -F .tmp/msg.txt`（`-m` 里的 `\n` 会变成字面量）。

## 6. 工作方式与交付定义

1. 从 `docs-internal/agents/README.md` 选**一张**卡，读卡即开工，不要跨卡并行。
2. 改代码前先读相关文件与 `CONVENTIONS.md`；改接口前先读 `docs/03`。
3. 一张卡完成 = 卡内「验收命令」全绿 + 相关文档回填 + 一次提交 + 卡内状态改为「已完成（commit）」。四项缺一不算完成。
4. 卡里标 `[HUMAN]` 的步骤必须停下来问人，不要自行决策（上线、密钥、DNS、备案、删数据）。
5. 卡外发现的问题：不要顺手改，记到卡内「发现」区或新建一张卡。
