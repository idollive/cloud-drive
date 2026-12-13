# 个人云盘文件存储与分享系统

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Java 17](https://img.shields.io/badge/Java-17-007396)](backend/pom.xml)
[![Vue 3](https://img.shields.io/badge/Vue-3-42b883)](frontend/package.json)
[![GitHub](https://img.shields.io/badge/GitHub-cloud--drive-181717?logo=github)](https://github.com/idollive/cloud-drive)

> 个人云盘文件存储与分享系统设计与实现
> 当前阶段：F 验收闭环 + G 工程化 + H 可选增强 + J1–J2、J4–J6 发布工程完成；GitHub 私有仓已建并推送；生产部署目标腾讯云轻量应用服务器（Ubuntu 24.04 LTS，控制台「遨驰终端」/ 手动 SSH）
> AI agent 入口：[AGENTS.md](AGENTS.md)（环境事实与禁区）+ [docs/agents/](docs/agents/README.md)（任务卡）；人类开发契约见 [CONVENTIONS.md](CONVENTIONS.md)

一个面向个人用户的云盘系统：文件分片上传、断点续传、秒传（哈希去重）、文件夹管理、外链分享（提取码 / 有效期 / 权限控制）、回收站与版本管理、标签分类与全文检索、存储配额与系统管理。

![登录页](docs/assets/frontend/login-1440.png)

## 功能一览

| 模块         | 能力                                                                              |
| ------------ | --------------------------------------------------------------------------------- |
| 认证与用户   | 注册、登录、JWT、登录锁定、Token 版本失效、管理员重置密码                         |
| 文件与文件夹 | 目录树、面包屑、重命名、移动、复制、分片上传、断点续传、秒传、配额、签名 URL 下载 |
| 分享         | 公开/提取码/登录可见三种权限、有效期、下载次数限制、访问统计与限流、游客上传投递  |
| 回收站与版本 | 软删除、还原、彻底删除、覆盖上传留版本、版本回滚、定时清理                        |
| 标签与检索   | 标签管理、按名称/类型/时间/大小组合检索                                           |
| 系统管理     | 用户与配额、操作日志、存储统计、运行配置、对象存储 GC                             |
| 体验增强     | 文件夹 ZIP 打包、批量下载/移动/删除、在线预览、暗色模式、响应式与无障碍           |

## 技术栈

| 层       | 选型                                                                      |
| -------- | ------------------------------------------------------------------------- |
| 前端     | Vue 3 + Vite + Element Plus + Pinia + Vue Router + Axios                  |
| 后端     | Spring Boot 3.2 + Spring Security + JWT + MyBatis-Plus                    |
| 数据库   | MySQL 8.0                                                                 |
| 缓存     | Redis 7                                                                   |
| 对象存储 | SeaweedFS（S3 协议，Docker 容器运行；项目只使用 SeaweedFS）               |
| 部署     | Nginx + Docker Compose；生产目标腾讯云轻量应用服务器（Ubuntu 24.04 LTS，控制台 / 手动 SSH） |
| 代码托管 | GitHub                                                                    |
| 接口文档 | Knife4j（OpenAPI 3）                                                      |

## 快速开始

### 方式一：Windows 一键启动（推荐）

```powershell
git clone https://github.com/idollive/cloud-drive.git
cd cloud-drive
copy deploy\.env.example deploy\.env
# 打开 deploy\.env，把下面 4 个 CHANGE_ME 替换为你自己的强密码后再启动：
#   MYSQL_ROOT_PASSWORD / MYSQL_PASSWORD / REDIS_PASSWORD / S3_SECRET_KEY
scripts\start-all.bat
```

`start-all.bat` 在 `deploy\.env` 不存在时会自动复制模板，并补全随机 `JWT_SECRET`、构建并启动全部容器，等到后端健康检查与前端页面就绪后才打印地址；失败时输出容器日志并返回非零退出码。首次启动会自动建库建表、导入种子账号、创建 `cloud-drive` 桶，约 3–10 分钟。

### 方式二：任意平台 Docker Compose

```bash
git clone https://github.com/idollive/cloud-drive.git
cd cloud-drive
cp deploy/.env.example deploy/.env
# 1) 编辑 deploy/.env，把 4 个 CHANGE_ME 替换为自定义强密码：
#    MYSQL_ROOT_PASSWORD、MYSQL_PASSWORD、REDIS_PASSWORD、S3_SECRET_KEY
# 2) 生成并写入 JWT_SECRET（至少 32 字节），例如：openssl rand -base64 48
docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --build
```

> `deploy/.env.example` 中的 `CHANGE_ME` 只是占位符，必须替换；同一组密码会在 MySQL / Redis / SeaweedFS 与后端之间自动复用，保持一致即可。`S3_ACCESS_KEY` 可保留默认 `clouddrive`。生产环境完整步骤见 [docs/06](docs/06-Docker环境与一键部署手册.md)。

| 用途             | 地址                                  |
| ---------------- | ------------------------------------- |
| 前端             | <http://localhost:8090/>              |
| 后端健康检查     | <http://localhost:8080/api/v1/health> |
| 接口文档 Knife4j | <http://localhost:8080/doc.html>      |
| SeaweedFS Filer  | <http://localhost:8888>               |

本地开发模式为前端 Vite `http://localhost:5173/`、后端 `http://localhost:8080/`。本地 dev 后端与 compose 后端都使用 8080，不能同时运行；启动容器前先执行 `scripts\stop-dev.bat`，或使用 `scripts\start-all.bat -StopDev`。

只启动中间件：`scripts\start-middleware.bat`；停止全栈：`scripts\stop-all.bat`；只停中间件：`scripts\stop-middleware.bat`。更多脚本见 [scripts/README.md](scripts/README.md)。

### 演示账号（仅开发环境）

| 角色     | 用户名 | 密码         |
| -------- | ------ | ------------ |
| 管理员   | admin  | Admin@123456 |
| 普通用户 | test   | test123456   |

> 仅用于本机开发/演示；上线前必须删除或改密。需要演示数据时运行 `node scripts\seed-demo.mjs`，会额外创建 `demo` / `demo2` 账号（密码 `Demo@123456`）。

## 目录结构

```
cloud-drive/
├─ backend/       Spring Boot 后端（Controller / Service / Mapper / Security）
├─ frontend/      Vue 3 前端（页面、组件、API、Store、设计 token）
├─ deploy/        docker-compose、数据库 schema/seed、Nginx 与 SeaweedFS 配置
├─ docs/          需求、数据库、接口、计划、测试、上线、合规文档与截图
├─ scripts/       一键启停、构建、测试、演示数据与仓库安全扫描
├─ .gitcode/      Issue / PR 模板
├─ CONVENTIONS.md 开发约定（必读）
└─ AGENTS.md      AI agent 环境事实与禁区
```

## 文档索引

| 文档                                                                       | 说明                                              |
| -------------------------------------------------------------------------- | ------------------------------------------------- |
| [CONVENTIONS.md](CONVENTIONS.md)                                           | 开发约定：结构、命名、接口、数据库、Git、代码规范 |
| [docs/01-需求规格说明.md](docs/01-需求规格说明.md)                         | 功能需求、非功能需求、验收标准                    |
| [docs/02-数据库设计.md](docs/02-数据库设计.md)                             | E-R 说明、表结构、索引与设计理由                  |
| [docs/03-接口设计.md](docs/03-接口设计.md)                                 | REST 接口清单与出入参                             |
| [docs/04-开发计划.md](docs/04-开发计划.md)                                 | 里程碑、任务拆分、风险与当前执行指针              |
| [docs/05-环境搭建.md](docs/05-环境搭建.md)                                 | 环境总览、Docker 中间件、账号密码、常见问题       |
| [docs/06-Docker环境与一键部署手册.md](docs/06-Docker环境与一键部署手册.md) | Docker Desktop/WSL2 安装、一键部署、验收与排错    |
| [docs/07-概要设计说明书.md](docs/07-概要设计说明书.md)                     | 总体架构、模块划分、关键流程、数据与接口规范      |
| [docs/08-测试报告.md](docs/08-测试报告.md)                                 | 功能、性能、安全、部署测试与阶段 E–H 验收记录     |
| [docs/09-代码审查报告.md](docs/09-代码审查报告.md)                         | 代码审查问题、修复状态与后续顺序                  |
| [docs/10-生产上线部署指南.md](docs/10-生产上线部署指南.md)                 | 生产上线、安全收口、备份回滚                      |
| [docs/11-生产上线检查表.md](docs/11-生产上线检查表.md)                     | 上线前逐项检查清单                                |
| [docs/12-前端设计规范.md](docs/12-前端设计规范.md)                         | 设计 token、组件、页面结构、状态与响应式规范      |
| [docs/13-GitCode代码托管与发布.md](docs/13-GitCode代码托管与发布.md)       | 密钥扫描、Release、分支保护与开源合规             |
| [docs/14-HTTP健康告警使用说明.md](docs/14-HTTP健康告警使用说明.md)         | HTTP 健康检查、异常判定、告警/恢复通知与配置      |
| [docs/使用手册/README.md](docs/使用手册/README.md)                         | 服务器/数据库登录、健康告警、运维发布、安全与 HTTPS 后续 |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)                           | 第三方依赖与素材许可证清单                        |

## 本地验证

| 命令                                                                      | 说明                                           |
| ------------------------------------------------------------------------- | ---------------------------------------------- |
| `powershell -ExecutionPolicy Bypass -File scripts\test-backend.ps1`       | 启独立测试中间件并跑后端测试（当前 78/78）     |
| `cd frontend; pnpm build`                                                 | 前端生产构建（当前 1749 modules）              |
| `powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1` | gitleaks 全历史扫描 + 敏感文件/大对象/体积检查 |
| `node scripts\tests\security-tests.mjs`                                   | 49 项安全检查（需运行中的服务）                |
| `node scripts\tests\perf.mjs`                                             | 列表/检索/并发上传性能复测                     |

提交与发布前统一运行 `scripts\release-check.ps1`，依次执行后端 78 个测试、前端生产构建与仓库密钥扫描；无需额外配置即可复现。

## 安全与隐私

- 文件默认保存在自建 SeaweedFS 中，不经过第三方网盘；只有创建分享后才会生成公开访问链接。
- 密码与提取码使用 BCrypt 加盐哈希；JWT 密钥、数据库与对象存储凭证全部通过环境变量注入。
- 仓库不包含 `deploy/.env`、证书、日志与构建产物；全历史密钥扫描见 [docs/13](docs/13-GitCode代码托管与发布.md)。
- 生产上线前按 [docs/11](docs/11-生产上线检查表.md) 完成密钥轮换、备份恢复演练与最小端口暴露。

## 当前进度

- [x] 需求与参考资料梳理；数据库表结构（12 张表）与接口契约冻结
- [x] 阶段 A–C：骨架、认证、文件/文件夹、分享、回收站/版本/标签/检索、系统管理
- [x] 阶段 D：功能、性能、安全测试与 compose 部署演练
- [x] 阶段 E：安全与稳定性收口（74 个后端测试、89 项端到端、49 项安全检查）
- [x] 阶段 F：前端设计与体验升级（Lighthouse 100/100/98/99/98、375/768/1440 截图）
- [x] 阶段 G：工程化与可观测性（独立测试中间件、traceId、性能复测、上线检查表；78 个后端测试）
- [x] 阶段 H：文件夹 ZIP、批量操作、在线预览、暗色模式
- [x] 阶段 J：仓库卫生与密钥扫描、对外文档、v1.0.0 发布材料、开源合规、分支保护方案

## 许可证

本项目使用 [MIT License](LICENSE)。第三方依赖与素材许可证见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
