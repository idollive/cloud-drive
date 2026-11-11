# 个人云盘文件存储与分享系统

> 本科毕业设计（软件工程 · 山西大学）—— 个人云盘文件存储与分享系统设计与实现
> 学生：段焱集（202302811503）　指导教师：待补充
> 当前阶段：概要设计 / 数据库设计（2026-11）

一个面向个人用户的云盘系统，支持文件分片上传、断点续传、秒传（哈希去重）、文件夹管理、外链分享（提取码 / 有效期 / 权限控制）、回收站与版本管理、标签分类与全文检索、存储配额与系统管理。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + Pinia + Vue Router + Axios |
| 后端 | Spring Boot 3.2 + Spring Security + JWT + MyBatis-Plus |
| 数据库 | MySQL 8.0 |
| 缓存 | Redis 7 |
| 对象存储 | SeaweedFS（S3 协议，Docker 容器运行；项目只使用 SeaweedFS） |
| 部署 | Nginx + Docker Compose |
| 文档 | Knife4j（OpenAPI 3） |

## 目录结构

```
cloud-drive/
├─ backend/     Spring Boot 后端
├─ frontend/    Vue 3 前端
├─ deploy/      docker-compose、数据库脚本、Nginx 配置
├─ docs/        需求、数据库、接口、计划等设计文档
├─ scripts/     本地开发脚本（中间件启动、数据库初始化）
└─ CONVENTIONS.md  开发约定（必读）
```

## 快速开始

> **推荐用 Docker 一键部署（含 SeaweedFS）**：见 [docs/06-Docker环境与一键部署手册.md](docs/06-Docker环境与一键部署手册.md)。
> 下面的“本机进程”方式是在没有 Docker 时的兜底方案。

### 0. 先决条件

- JDK 17（本机：`C:\Program Files\Java\jdk-17`）
- Maven 3.9+（`tools\apache-maven-3.9.9`，已加入 PATH 的脚本见 `scripts`）
- Node.js 20+ / pnpm
- 本地中间件：MySQL 8.0、Redis、对象存储（Docker 方式用 SeaweedFS，见 `docs/06-Docker环境与一键部署手册.md`；本机进程方式见 `docs/05-环境搭建.md`）

### 1. 启动中间件

```powershell
# 首次初始化 MySQL 数据目录（只需一次）
scripts\init-db.ps1

# 启动 MySQL / Redis / 对象存储
scripts\start-middleware.ps1
```

端口：MySQL `3307`（本机 3306 被 MySQL84 占用）、Redis `6379`、对象存储 API `8333`、控制台 `8888`。

### 2. 启动后端

```powershell
cd backend
mvn spring-boot:run
# 或先打包：mvn -DskipTests package && java -jar target/cloud-drive-*.jar
```

- 健康检查：`http://localhost:8080/api/v1/health`
- 接口文档：`http://localhost:8080/doc.html`

### 3. 启动前端

```powershell
cd frontend
pnpm install
pnpm dev
```

访问 `http://localhost:5173`。

### 4. 默认账号（开发环境）

| 角色 | 用户名 | 密码 |
| --- | --- | --- |
| 管理员 | admin | admin123 |
| 普通用户 | test | test123 |

> 仅用于本地开发，首次登录后请修改密码；生产环境必须删除种子账号。

## 文档索引

| 文档 | 说明 |
| --- | --- |
| [CONVENTIONS.md](CONVENTIONS.md) | 开发约定：结构、命名、接口、数据库、Git、代码规范 |
| [docs/01-需求规格说明.md](docs/01-需求规格说明.md) | 功能需求、非功能需求、验收标准 |
| [docs/02-数据库设计.md](docs/02-数据库设计.md) | E-R 说明、表结构、索引与设计理由 |
| [docs/03-接口设计.md](docs/03-接口设计.md) | REST 接口清单与出入参 |
| [docs/04-开发计划.md](docs/04-开发计划.md) | 里程碑、任务拆分、风险 |
| [docs/05-环境搭建.md](docs/05-环境搭建.md) | 本机环境、中间件启动、常见问题 |

## 当前进度

- [x] 需求与开题材料梳理
- [x] 开发约定、项目骨架、Git 仓库
- [x] 数据库表结构设计（11 张表）
- [x] 接口清单（v1 草案）
- [ ] 用户与认证模块
- [ ] 文件与文件夹模块
- [ ] 分享模块
- [ ] 回收站 / 版本 / 标签 / 检索
- [ ] 系统管理与部署联调

## 说明

- 对象存储**统一使用 SeaweedFS**（Docker Compose 一键编排，见 `docs/06-Docker环境与一键部署手册.md`），项目不引入任何替代存储实现。SeaweedFS 官方已停止分发 Windows 原生二进制，因此本机也通过 Docker 容器运行；后端使用 SeaweedFS Java SDK（S3 协议）访问。
- 数据库、接口、表结构以 `docs/` 与 `deploy/schema.sql` 为准，代码与文档不一致时先改文档再改代码。
