# 个人云盘文件存储与分享系统

<!-- CI 徽章：公开到 GitCode 后把 OWNER/REPO 替换为实际仓库地址；流水线状态见 GitCode Action -->
[![GitCode](https://img.shields.io/badge/GitCode-cloud--drive-1677ff)](https://gitcode.com/OWNER/cloud-drive)

> 本科毕业设计（软件工程 · 山西大学）—— 个人云盘文件存储与分享系统设计与实现
> 学生：段焱集（202302811503）　指导教师：待补充
> 当前阶段：F 验收闭环 + G 工程化 + H 可选增强完成；代码托管计划 GitCode，生产部署通过智能体连接器「华为云插件」操作华为 Flexus ECS
> AI agent 入口：[AGENTS.md](AGENTS.md)（环境事实与禁区）+ [docs/agents/](docs/agents/README.md)（任务卡）；人类开发契约见 [CONVENTIONS.md](CONVENTIONS.md)

一个面向个人用户的云盘系统，支持文件分片上传、断点续传、秒传（哈希去重）、文件夹管理、外链分享（提取码 / 有效期 / 权限控制）、回收站与版本管理、标签分类与全文检索、存储配额与系统管理。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + Pinia + Vue Router + Axios |
| 后端 | Spring Boot 3.2 + Spring Security + JWT + MyBatis-Plus |
| 数据库 | MySQL 8.0 |
| 缓存 | Redis 7 |
| 对象存储 | SeaweedFS（S3 协议，Docker 容器运行；项目只使用 SeaweedFS） |
| 部署 | Nginx + Docker Compose；生产目标华为 Flexus ECS（通过「华为云插件」操作） |
| 代码托管 | GitCode（GitCode Action） |
| 文档 | Knife4j（OpenAPI 3） |

## 目录结构

```
cloud-drive/
├─ backend/     Spring Boot 后端
├─ frontend/    Vue 3 前端
├─ deploy/      docker-compose、数据库脚本、Nginx 配置
├─ docs/        需求、数据库、接口、计划等设计文档
├─ scripts/     一键启停脚本（内部调用 docker compose）
└─ CONVENTIONS.md  开发约定（必读）
```

## 快速开始

> **全部服务用 Docker Compose 运行**（MySQL / Redis / SeaweedFS / 后端 / 前端）。
> 第一次使用先按 [docs/06-Docker环境与一键部署手册.md](docs/06-Docker环境与一键部署手册.md) 装好 Docker Desktop 与 WSL2；环境细节与账号见 [docs/05-环境搭建.md](docs/05-环境搭建.md)。

### 0. 先决条件

- Docker Desktop（WSL2 后端）
- 可选：JDK 17 + Maven（本地调试后端）、Node 22+ / pnpm（本地调试前端；Docker 构建镜像固定 Node 22）——日常启动用不到

### 1. 准备配置（可跳过）

```powershell
copy deploy\.env.example deploy\.env
```

直接跳到下一步即可：`scripts\start-all.bat` 发现 `deploy\.env` 不存在时会自动从模板复制。

### 2. 一键启动

```powershell
scripts\start-all.bat
```

脚本会自动补全随机 `JWT_SECRET`（生产环境拒绝默认密钥启动）、构建并启动全部容器，并**等到后端健康检查与前端页面都就绪**才打印地址；中途失败会输出容器日志并返回非零退出码。首次启动会自动建库建表、导入种子账号、创建 `cloud-drive` 桶，约 3–10 分钟。

等价的裸命令（不做补全与就绪等待）：

```powershell
docker compose --env-file deploy\.env -f deploy\docker-compose.yml up -d --build
```

| 用途 | 地址 |
| --- | --- |
| 前端 | <http://localhost:8090/> |
| 后端健康检查 | <http://localhost:8080/api/v1/health> |
| 接口文档 Knife4j | <http://localhost:8080/doc.html> |
| SeaweedFS Filer | <http://localhost:8888> |

> 上表是当前 `deploy\.env` 与模板使用的端口。若修改过 `BACKEND_HOST_PORT` 或 `FRONTEND_HOST_PORT`，请以实际配置为准。本地开发模式为前端 Vite `http://localhost:5173/`、后端 `http://localhost:8080/`；本地 dev 后端与 compose 后端都使用 8080，不能同时运行，启动容器前先执行 `scripts\stop-dev.bat` 或使用 `scripts\start-all.bat -StopDev`。

只启动中间件：`scripts\start-middleware.bat`；停止全栈：`scripts\stop-all.bat`；只停中间件：`scripts\stop-middleware.bat`。

### 3. 默认账号（开发环境）

| 角色 | 用户名 | 密码 |
| --- | --- | --- |
| 管理员 | admin | Admin@123456 |
| 普通用户 | test | test123456 |

> 仅用于本机开发/答辩演示；上线前必须删除或改密。`JWT_SECRET` 首次启动会自动生成随机值写入 `deploy\.env`（不会提交到 git），无需手动填写。需要演示数据时运行 `node scripts\seed-demo.mjs`（素材已内置在 `scripts\demo-assets\`），会另外创建 `demo` / `demo2` 账号（密码 `Demo@123456`）。

## 文档索引

| 文档 | 说明 |
| --- | --- |
| [CONVENTIONS.md](CONVENTIONS.md) | 开发约定：结构、命名、接口、数据库、Git、代码规范 |
| [docs/01-需求规格说明.md](docs/01-需求规格说明.md) | 功能需求、非功能需求、验收标准 |
| [docs/02-数据库设计.md](docs/02-数据库设计.md) | E-R 说明、表结构、索引与设计理由 |
| [docs/03-接口设计.md](docs/03-接口设计.md) | REST 接口清单与出入参 |
| [docs/04-开发计划.md](docs/04-开发计划.md) | 里程碑、任务拆分、风险 |
| [docs/05-环境搭建.md](docs/05-环境搭建.md) | 环境总览、Docker 中间件、账号密码、常见问题 |
| [docs/06-Docker环境与一键部署手册.md](docs/06-Docker环境与一键部署手册.md) | Docker Desktop/WSL2 安装、一键部署、验收与排错 |
| [docs/07-概要设计说明书.md](docs/07-概要设计说明书.md) | 总体架构、模块划分、关键流程、数据与接口规范、阶段 A 自检（M2 交付物） |
| [docs/08-测试报告.md](docs/08-测试报告.md) | 功能、性能、安全、部署测试与阶段 E 验收记录 |
| [docs/09-代码审查报告.md](docs/09-代码审查报告.md) | 代码审查问题、修复状态与后续顺序 |
| [docs/10-生产上线部署指南.md](docs/10-生产上线部署指南.md) | 生产上线、安全收口、备份回滚与检查表 |
| [docs/12-前端设计规范.md](docs/12-前端设计规范.md) | F0 审计、设计 token、组件、页面结构、状态与响应式规范 |

## 当前进度

- [x] 需求与开题材料梳理
- [x] 开发约定、项目骨架、Git 仓库
- [x] 数据库表结构设计（12 张表）
- [x] 接口清单（v1.1，契约冻结）
- [x] 概要设计说明书（`docs/07`）、数据库定稿（`docs/02` v1.1）
- [x] 阶段 A（M1+M2）文档自检与骨架收尾
- [x] 用户与认证模块（阶段 B：注册/登录/JWT/登录锁定；阶段 C：Token 版本失效、管理员重置密码）
- [x] 文件与文件夹模块（阶段 B：目录树/面包屑/重命名/移动/回收站/分片上传与续传/秒传/配额/签名 URL 下载）
- [x] 分享模块（阶段 C：三种权限、提取码、有效期、访问统计与限流、游客上传投递、我的分享）
- [x] 回收站 / 版本 / 标签 / 检索（阶段 B 回收站；阶段 C 版本覆盖上传与回滚、标签与高级检索）
- [x] 系统管理与部署联调（阶段 C：用户/配额/日志/统计/配置管理；Docker Compose 一键部署与迁移脚本）
- [x] 阶段 D：功能、性能、安全测试与 compose 部署演练（50 个后端测试、89 项端到端、29 项安全检查）
- [x] 阶段 E：安全与稳定性收口（Redis 故障策略、流式投递、对象 GC、回收站清理、上传白名单；最终 74 个后端测试、89 项端到端、49 项安全检查）
- [x] 阶段 F：前端设计与体验升级（token、组件层、五页面重构、空/错/加载三态、响应式与可访问性；Lighthouse 100/100/98/99/98、真实 40004 回归通过、375/768/1440 截图）
- [x] 阶段 G：工程化与可观测性（CI + 独立测试中间件、traceId、性能复测脚本、docs/11 上线检查表；后端 78 个测试）
- [x] 阶段 H：可选增强（文件夹 ZIP 打包、批量下载/移动/删除、在线预览扩展、暗色模式；WebDAV 仅设计）

## 说明

- 对象存储**统一使用 SeaweedFS**（Docker Compose 一键编排，见 `docs/06-Docker环境与一键部署手册.md`），项目不引入任何替代存储实现。SeaweedFS 官方已停止分发 Windows 原生二进制，因此本机也通过 Docker 容器运行；后端使用 AWS SDK for Java v2（S3 协议）访问。
- 数据库、接口、表结构以 `docs/` 与 `deploy/schema.sql` 为准，代码与文档不一致时先改文档再改代码。
