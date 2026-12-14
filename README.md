# 个人云盘文件存储与分享系统

[![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/17/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3-4FC08D?logo=vuedotjs&logoColor=white)](https://vuejs.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![Redis](https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white)](https://redis.io/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)](https://docs.docker.com/compose/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

一个可自托管的个人云盘：文件与文件夹管理、分片上传与断点续传、秒传与存储去重、分享链接与提取码、回收站、文件版本、标签检索、在线预览与 Markdown/TXT/CSV 在线编辑，以及管理端用户、配额、日志与统计。

前端 Vue 3 + Vite + Element Plus，后端 Spring Boot 3.2 + MyBatis-Plus，数据层 MySQL 8 + Redis 7，对象存储 SeaweedFS（S3 兼容），部署使用 Docker Compose + Nginx。

![登录页](docs/assets/frontend/login-1440.png)

## 目录

- [快速使用](#快速使用)
- [默认账户与修改位置](#默认账户与修改位置)
- [使用手册](#使用手册)
- [项目接口](#项目接口)
- [项目组成](#项目组成)
- [文档导航](#文档导航)
- [参与贡献](#参与贡献)
- [许可证](#许可证)

## 快速使用

### 1. 环境要求

| 项目 | 要求 |
| --- | --- |
| 操作系统 | Windows 10 21H2+ / Windows 11（需开启虚拟化）；Linux/macOS 可直接使用 Docker Compose |
| Docker | Docker Desktop（Windows 使用 WSL2 后端）或 Docker Engine + Compose v2 |
| Node.js | Node 18+（仅 `scripts/seed-demo.mjs` 创建演示数据时需要） |
| 磁盘 | 至少 20 GB 可用空间 |
| 端口 | `8080`、`8090`、`3307`、`6379`、`8333`、`8888` 未被占用 |

完整环境说明（WSL2、Docker Desktop 安装与常见问题）见 [快速使用](docs/快速使用.md)。

### 2. 准备配置

在仓库根目录执行：

```powershell
Copy-Item deploy\.env.example deploy\.env
```

编辑 `deploy\.env`，至少把以下四项从 `CHANGE_ME` 改成自己的强口令：

```dotenv
MYSQL_ROOT_PASSWORD=改成你的MySQL-root口令
MYSQL_PASSWORD=改成你的MySQL-cloud用户口令
REDIS_PASSWORD=改成你的Redis口令
S3_SECRET_KEY=改成你的SeaweedFS密钥
```

`JWT_SECRET` 留空或保持占位时，`scripts/start-all.ps1` 会自动生成随机值并写回 `deploy\.env`。`deploy\.env` 已被 `.gitignore` 忽略，不要提交。

### 3. 启动

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
```

首次启动会构建前后端镜像，耗时取决于本机性能与镜像缓存；之后可加 `-NoBuild` 跳过重建。脚本会依次启动 MySQL、Redis、SeaweedFS、后端、前端，并轮询等待健康检查通过。

### 4. 验证

```powershell
# 后端健康检查，应返回 HTTP 200 且 code=0、data.status=UP
curl.exe -s http://127.0.0.1:8080/api/v1/health
```

浏览器打开：

- 前端：http://localhost:8090
- 后端接口文档（Knife4j，仅 dev profile）：http://localhost:8080/doc.html（Compose 默认 prod 关闭，详见「项目接口」）
- SeaweedFS Filer：http://localhost:8888

### 5. 创建演示账号与数据

```powershell
node scripts\seed-demo.mjs
```

脚本会创建 `demo`、`demo2` 两个演示账号（口令 `Demo@123456`），并生成目录、文件、标签与一条分享。脚本可重复执行，已存在的账号与文件不会重复创建。

### 6. 停止与查看日志

```powershell
# 停止全部容器（保留数据卷）
powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1

# 查看后端/前端日志
cd deploy
docker compose logs -f backend frontend
```

更完整的启动参数、端口调整、重置数据与故障排查见 [快速使用](docs/快速使用.md)。

## 默认账户与修改位置

首次初始化 MySQL 数据卷时，`deploy/seed.sql` 会创建以下两个可直接登录的初始账号。初始口令仅用于首次登录，**登录后必须立即修改**。

| 角色 | 账号 | 初始口令 | 初始状态 | 修改位置 |
| --- | --- | --- | --- | --- |
| 管理员 | `admin` | `Admin@123456` | 启用（`role=ADMIN`） | 登录后「系统管理 → 用户管理」选中 `admin` →「重置密码」；或 MySQL `UPDATE` 写入新的 BCrypt 哈希 |
| 普通用户 | `test` | `test123456` | 启用（`status=1`、`role=USER`） | 登录后「个人设置 → 修改密码」；管理员可在「系统管理 → 用户管理」重置；或 MySQL `UPDATE` 写入新的 BCrypt 哈希 |
| 演示用户 | `demo`、`demo2` | `Demo@123456` | 需运行 `scripts/seed-demo.mjs` 创建，均为普通用户 | `scripts/seed-demo.mjs` 第 15 行 `PASSWORD`（仅影响新建）；已建用户由管理员重置 |
| 数据库账号 | `root`、`cloud` | 见 `deploy/.env`（模板为 `CHANGE_ME`） | — | 修改 `deploy/.env` 的 `MYSQL_ROOT_PASSWORD` / `MYSQL_PASSWORD`；已初始化的数据卷需同步执行 `ALTER USER` 或重建数据卷 |
| Redis | 默认用户 | 见 `deploy/.env` 的 `REDIS_PASSWORD` | — | 修改 `deploy/.env`；已初始化后需同步修改 Redis 配置或重建数据卷 |
| 对象存储 | `S3_ACCESS_KEY` / `S3_SECRET_KEY` | 见 `deploy/.env` | — | 修改 `deploy/.env`；已有对象数据需同步更新 SeaweedFS 配置 |

### 口令来源

- `admin` / `Admin@123456` 与 `test` / `test123456` 的 BCrypt 哈希在 `deploy/seed.sql` 第 14–15 行，已用 `BCryptPasswordEncoder` 实测匹配；两个账号默认都启用。
- `deploy/.env` 只保存 MySQL、Redis、SeaweedFS 等基础设施口令，不保存应用账号口令；应用账号的初始哈希以 `deploy/seed.sql` 为准。
- `scripts/seed-demo.mjs` 只创建 `demo` / `demo2` 两个普通用户，不会创建、启用或提权 `admin` / `test`。
- `seed.sql` 只在 MySQL 数据卷首次初始化时执行；已存在的数据卷不会因重跑而修改密码，请用下方改密方式处理。

### 修改口令

**方式 A（推荐，使用系统改密功能）**：登录后进入「系统管理 → 用户管理」选择目标账号 →「重置密码」；普通用户也可在「个人资料 → 修改密码」自助修改。管理员重置密码会同时提升 `token_version`，旧令牌立即失效。

**方式 B（MySQL 直接更新）**：`sys_user.password` 只接受 BCrypt 哈希，禁止写入明文；哈希需由应用或受控工具生成。

```sql
UPDATE sys_user
SET password = '<新口令的 BCrypt 哈希>', token_version = token_version + 1
WHERE username = 'admin';
```

**方式 C（生产环境）**：生产环境必须为所有账号设置独立强口令，并在首次登录后立即修改或禁用 `test`、`demo` 等演示账号；不要沿用仓库中的示例口令。

> 默认口令只用于首次登录和本地开发/演示；请在首次登录后立即改为独立强口令，不要沿用仓库中的示例口令。

## 使用手册

按功能逐项说明操作步骤、可见状态与常见问题，见 [使用手册](docs/使用手册.md)。

| 功能 | 能做什么 |
| --- | --- |
| 登录与账号 | 注册、登录、退出、个人资料、修改密码 |
| 文件与文件夹 | 新建文件夹/文件、重命名、移动、复制、下载、打包下载、批量操作 |
| 上传 | 选择文件、分片上传、断点续传、秒传、覆盖上传生成新版本 |
| 预览与编辑 | 图片/视频/音频/PDF/Markdown/TXT/CSV/DOCX 预览；Markdown/TXT/CSV 在线编辑 |
| 分享 | 创建分享链接、提取码、有效期、预览/下载/上传权限、公开分享页、访问统计 |
| 我的分享 | 复制链接、查看详情、取消分享；已取消/已过期分享可删除进回收站 |
| 回收站 | 恢复文件/文件夹/分享、彻底删除、清空回收站 |
| 版本 | 查看历史版本、回滚、下载/删除版本 |
| 标签与搜索 | 标签管理、文件打标签、按关键词/类型/时间/大小/标签搜索 |
| 空间概览 | 容量使用、文件类型、上传与分享趋势、最近动态、大文件建议 |
| 系统管理 | 用户与配额、分享管理、操作日志、数据统计、系统配置 |

## 项目接口

- 完整接口定义（路径、请求/响应字段、状态码与错误码）：[docs/03-接口设计.md](docs/03-接口设计.md)
- 接口文档（doc.html）：当前 Docker Compose 全栈**默认关闭**。`deploy/docker-compose.yml` 为 backend 设置 `SPRING_PROFILES_ACTIVE: prod`，而 `backend/src/main/resources/application-prod.yml` 显式设置 `springdoc.api-docs.enabled=false`、`springdoc.swagger-ui.enabled=false`、`knife4j.enable=false`，所以 `http://localhost:8080/doc.html` 的静态页面虽可能返回 200，但 `/v3/api-docs` 返回 404，页面无法加载接口列表，实际不可用。
- 需要查看时，用默认 `dev` profile 启动后端（`backend/src/main/resources/application.yml` 的 `spring.profiles.active: dev`，`knife4j.enable: true`，springdoc 未关闭）：在 IDE 运行 `CloudDriveApplication`，或在 `backend/` 下执行 `mvn spring-boot:run`，然后直接访问后端端口：
  - Knife4j 页面：http://localhost:8080/doc.html
  - OpenAPI JSON：http://localhost:8080/v3/api-docs
  若后端端口已调整，把 URL 中的 8080 换成实际 `server.port`/`BACKEND_HOST_PORT`。
- 端口与反向代理：`doc.html` 由后端提供；前端 Nginx 只代理 `/api/`（`frontend/nginx.conf`），Vite dev server 也只代理 `/api`（`frontend/vite.config.js`）。因此 `http://localhost:8090/doc.html` 和 `http://localhost:5173/doc.html` 都只会落到前端应用入口，不是接口文档，必须访问后端端口。
- 如确需在 Compose 环境临时开启（仅内网/临时使用），可为 backend 覆盖 `SPRINGDOC_API_DOCS_ENABLED=true`、`SPRINGDOC_SWAGGER_UI_ENABLED=true`、`KNIFE4J_ENABLE=true`；默认生产配置保持关闭。
- 统一返回格式：`{ "code": 0, "message": "success", "data": ... }`；分页数据为 `{ "records": [], "total": 0, "page": 1, "size": 20 }`
- 鉴权：除登录、注册、公开分享访问与健康检查外，均需 `Authorization: Bearer <token>`

接口分组：认证与用户、文件管理、文件夹管理、分享（公开访问与管理）、回收站、版本管理、标签与检索、系统管理、健康检查。详见 [项目接口](docs/03-接口设计.md)。

## 项目组成

| 部分 | 技术 | 职责 |
| --- | --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + Pinia + Vue Router | 页面渲染、上传/预览/编辑交互、登录态与路由守卫 |
| 后端 | Spring Boot 3.2 + Spring Security + MyBatis-Plus + Knife4j | REST API、鉴权、业务规则、事务与审计 |
| 数据库 | MySQL 8.0 | 用户、文件元数据、文件夹、分享、标签、日志等 12 张表 |
| 缓存 | Redis 7 | 登录令牌、限流、分享提取码失败计数、缓存 |
| 对象存储 | SeaweedFS（S3 兼容） | 文件内容存储、分片临时对象、签名 URL |
| 运行支撑 | Nginx + Docker Compose | 静态资源与反向代理、服务编排、健康检查 |

目录结构：

```text
backend/        Spring Boot 后端（controller/service/mapper/entity/dto/vo/security/config）
frontend/       Vue 3 前端（views/components/api/router/stores/styles）
deploy/         docker-compose*.yml、schema.sql、seed.sql、.env.example
scripts/        启动/停止/测试/发布检查/演示数据脚本
docs/           快速使用、使用手册、项目接口、项目组成、数据库设计
```

模块职责、目录说明、服务端口与数据表清单见 [项目组成](docs/项目组成.md)；数据库字段级定义见 [数据库设计](docs/02-数据库设计.md)。

## 文档导航

| 文档 | 内容 |
| --- | --- |
| [快速使用](docs/快速使用.md) | 从零安装、配置、启动、验证、演示数据、常见问题 |
| [使用手册](docs/使用手册.md) | 每个功能的操作步骤与预期结果 |
| [项目接口](docs/03-接口设计.md) | 全部 REST 接口、字段、状态码与错误码 |
| [项目组成](docs/项目组成.md) | 模块、目录、服务职责与数据表清单 |
| [数据库设计](docs/02-数据库设计.md) | 12 张表的字段、索引与约束 |
| [CHANGELOG](CHANGELOG.md) | 版本变更记录 |
| [CONTRIBUTING](CONTRIBUTING.md) | 分支、提交、验证与 PR 约定 |
| [CODE_OF_CONDUCT](CODE_OF_CONDUCT.md) | 社区行为准则 |

## 参与贡献

欢迎提交 Issue 与 Pull Request。开始前请阅读 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)。安全漏洞请不要公开提 Issue，请按 [SECURITY.md](SECURITY.md) 使用 GitHub 私有漏洞报告。

## 许可证

本项目使用 [MIT License](LICENSE)。
