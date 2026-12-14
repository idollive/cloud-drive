# 开发约定（CONVENTIONS）

> 本文件是《个人云盘文件存储与分享系统》的开发契约。所有代码、SQL、接口、提交都必须遵守本文件。
> 修改约定需在提交信息中说明理由，并同步更新本文件。

版本：v1.0（2026-11-11 建立）

---

## 1. 项目结构

```
cloud-drive/
├─ backend/                 Spring Boot 3.2 后端（Maven）
│  └─ src/main/java/com/duan/clouddrive/
│     ├─ common/            统一返回体、错误码、业务异常、全局异常处理
│     ├─ config/            Spring 配置（MyBatis-Plus、Redis、OpenAPI、Security）
│     ├─ controller/        REST 接口层，只做参数校验与调用 Service
│     ├─ service/           业务逻辑（接口 + impl）
│     ├─ mapper/            MyBatis-Plus Mapper
│     ├─ entity/            数据库实体（与表一一对应）
│     ├─ dto/               入参对象（请求体）
│     ├─ vo/                出参对象（响应体，禁止直接返回 entity）
│     ├─ security/          JWT、过滤器、UserDetails
│     └─ util/              工具类
├─ frontend/                Vue 3 + Vite 前端
│  └─ src/
│     ├─ api/               接口封装（一个模块一个文件）
│     ├─ router/            路由与守卫
│     ├─ stores/            Pinia 状态
│     ├─ views/             页面
│     ├─ components/        可复用组件
│     ├─ styles/            全局样式
│     └─ utils/             工具函数
├─ deploy/                  部署与数据库脚本（docker-compose、schema.sql、seed.sql）
├─ docs/                    公开设计文档
│  └─ assets/frontend/      页面截图（README 引用）
├─ scripts/                 本地开发脚本（启动/停止中间件、初始化数据库）
└─ deploy/.env.example      环境变量模板（真实 deploy/.env 不入库；根目录 .env.example 仅为参考）
```

### 1.1 系统架构（四层）

| 层 | 职责 | 技术 |
| --- | --- | --- |
| 表现层 | 页面展示与交互 | Vue 3 组合式 API + Element Plus 组件库，通过 Axios 调用后端接口 |
| 接口层 | RESTful 接口、无状态鉴权 | Spring Boot 提供 RESTful 服务，Spring Security + JWT 完成鉴权 |
| 业务层 | 业务逻辑拆分 | 用户服务、文件服务、分享服务、回收站与版本服务、存储服务（另含检索与系统管理） |
| 数据层 | 数据持久化 | MySQL 保存元数据；Redis 保存登录态与分享缓存；SeaweedFS 保存文件实体 |

对应代码结构：`controller/`=接口层，`service/`=业务层，`mapper/`+`entity/`=数据层，`frontend/`=表现层。

## 2. 命名规范

| 对象 | 规范 | 示例 |
| --- | --- | --- |
| Java 包 | 全小写，反域名 | `com.duan.clouddrive` |
| Java 类 | 大驼峰 | `FileServiceImpl` |
| 方法 / 变量 | 小驼峰 | `uploadChunk`、`shareToken` |
| 常量 | 全大写 + 下划线 | `MAX_CHUNK_SIZE` |
| 数据库表 | 小写下划线，模块前缀 | `file_info`、`share_link` |
| 数据库字段 | 小写下划线 | `create_time`、`is_deleted` |
| 索引 | `idx_表_字段`、`uk_表_字段` | `idx_file_info_user_id` |
| REST 路径 | 小写复数、连字符 | `/api/v1/shares` |
| 前端组件 | 大驼峰文件 | `FileUploader.vue` |
| 前端变量/函数 | 小驼峰，常量全大写 | `fetchFileList` |
| 分支 | `feature/模块-说明` | `feature/share-create` |
| 提交 | Conventional Commits + 中文描述 | `feat(share): 支持提取码校验` |

## 3. 接口规范

### 3.1 基础约定

- 统一前缀：`/api/v1`
- 请求/响应：`application/json; charset=UTF-8`（上传接口用 `multipart/form-data`）
- 时间格式：`yyyy-MM-dd HH:mm:ss`（Jackson 全局配置，时区 `Asia/Shanghai`）
- 鉴权：请求头 `Authorization: Bearer <token>`
- 分页参数：`page`（从 1 开始）、`size`（默认 10，最大 100）
- 排序参数：`sort=create_time,desc`

### 3.2 统一返回体

```json
{
  "code": 0,
  "message": "success",
  "data": {}
}
```

- `code = 0` 表示成功，非 0 表示失败；业务错误 HTTP 状态码统一 200。例外：鉴权失败 401、无权限 403、资源不存在 404、方法不支持 405（对应 code 20002 / 20003 / 10002 / 10003），便于前端区分与排障。
- 分页数据统一为：

```json
{
  "records": [],
  "total": 0,
  "page": 1,
  "size": 10
}
```

### 3.3 错误码分段

| 区间 | 含义 | 示例 |
| --- | --- | --- |
| 0 | 成功 | — |
| 10000–19999 | 通用/参数 | 10001 参数校验失败，10002 资源不存在（HTTP 404），10003 请求方法不支持（HTTP 405） |
| 20000–29999 | 用户与认证 | 20001 用户名或密码错误，20002 Token 失效 |
| 30000–39999 | 文件与文件夹 | 30001 文件不存在，30002 超出配额 |
| 40000–49999 | 分享 | 40001 分享不存在，40002 提取码错误，40003 分享已过期，40007 操作过于频繁 |
| 50000–59999 | 系统/存储 | 50001 存储服务不可用 |

错误码统一定义在 `common/ResultCode.java`，禁止在业务代码里硬编码数字。

### 3.4 接口文档

- 使用 Knife4j（OpenAPI 3），启动后访问 `http://localhost:8080/doc.html`。
- 每个 Controller 方法必须有 `@Operation(summary = "...")`，每个 DTO 字段必须有 `@Schema(description = "...")`。
- 接口先写文档（`docs/03-接口设计.md`）再写代码，前后端以文档为准。

## 4. 数据库规范

- 引擎 `InnoDB`，字符集 `utf8mb4`，排序规则 `utf8mb4_general_ci`。
- 主键统一 `id BIGINT`，业务表使用自增；后续如需分布式可切换雪花 ID。
- 审计字段：业务主表（`sys_user`、`folder`、`file_info`、`share_link` 等）必备 `create_time`、`update_time`、`is_deleted`（逻辑删除，MyBatis-Plus `@TableLogic`）；日志/明细/关联类表按 `docs/02` §3 逐表定义，例如 `upload_chunk`、`share_access_log`、`operation_log` 只保留 `create_time`，`upload_task` 无 `is_deleted`，`sys_config` 仅有 `update_time`。新增表必须在 `docs/02` 明确列出其审计字段，不默认套用三字段。
- 不使用数据库外键，关联关系由应用层保证；但必须有对应索引。
- 金额/大小字段用 `BIGINT`（字节），禁止浮点。
- 密码、提取码一律加盐哈希存储（BCrypt），禁止明文。
- 所有 DDL/DML 变更写入 `deploy/schema.sql` 或 `deploy/seed.sql`，禁止只改本地库不入库。

## 5. 后端代码规范

- 使用 Lombok（`@Data`、`@RequiredArgsConstructor`），禁止手写 getter/setter。
- 分层职责：Controller 不写业务、不直接调 Mapper；Service 不返回 Entity 给 Controller。
- 参数校验用 `jakarta.validation` 注解（`@NotBlank`、`@Size`、`@Pattern`），Controller 加 `@Validated`。
- 业务失败抛 `BusinessException(ResultCode.XXX)`，由 `GlobalExceptionHandler` 统一转换。
- 日志使用 Slf4j，禁止 `System.out.println`；敏感信息（密码、Token、提取码）禁止打印。
- 文件、分享等核心操作必须写 `operation_log`。
- 单元测试放 `src/test/java`，核心 Service 至少覆盖正常/异常分支。

## 6. 前端代码规范

- 组合式 API（`<script setup>`），禁止 Options API 新代码。
- 请求统一走 `src/api/request.js` 的 axios 实例：自动带 Token、统一处理 `code != 0`、401 跳登录。
- 全局状态用 Pinia，禁止用事件总线传业务状态。
- 样式使用 Element Plus 变量 + 局部 scoped；禁止行内样式堆砌。
- 页面必须处理加载中、空数据、错误三种状态。
- 路由守卫：未登录访问业务页跳 `/login`；已登录访问 `/login` 跳首页。

## 7. Git 规范

### 7.1 分支模型

- `main`：可运行、可演示的稳定版本，只接受来自 `dev` 的合并。
- `dev`：日常集成分支。
- `feature/<模块>-<说明>`：功能分支，从 `dev` 切出，完成后合并回 `dev`。
- `fix/<说明>`：缺陷修复分支。
- 合并前必须本地启动通过、`mvn test` / `pnpm build` 通过。

### 7.2 提交信息

格式：`<type>(<scope>): <中文描述>`

- type：`feat`、`fix`、`docs`、`style`、`refactor`、`test`、`chore`、`build`
- scope：模块名，如 `auth`、`file`、`share`、`db`、`deploy`
- 示例：
  - `feat(auth): 实现 JWT 登录与刷新`
  - `fix(share): 修复提取码错误时未记录访问日志`
  - `docs(db): 补充 file_info 表索引说明`

### 7.3 提交纪律

- 一次提交只做一件事；禁止把格式化、功能、文档混在一个提交里。
- 提交前检查 `git status`，禁止提交 `.env`、`target/`、`node_modules/`、日志、IDE 配置。
- 重要节点打标签：`v0.1.0`（骨架）、`v0.2.0`（核心功能）、`v1.0.0`（正式版）。

## 8. 环境与配置

- 本地开发端口：后端 8080、前端 5173、MySQL 3307（本机 3306 被已装 MySQL84 服务占用）、Redis 6379、对象存储 8333（Filer 控制台 8888）。compose 使用后端 8080、前端 8090；compose 后端与本地 dev 后端不能同时占用 8080。
- 配置分环境：`application.yml`（公共）+ `application-dev.yml`（本地）+ `application-prod.yml`（部署）。
- 敏感配置（数据库密码、JWT 密钥、S3 密钥）通过环境变量注入，模板见 `deploy/.env.example`（根目录 `.env.example` 为同内容参考副本，实际部署只用 `deploy/.env`）。
- JWT 密钥开发环境可用固定值，生产环境必须更换且长度 ≥ 32 字节。

## 9. 文档规范

- 公开设计文档（快速使用、使用手册、接口、数据库、项目组成）放在 `docs/`，与代码同步更新；过程文档与个人材料放在本地 `docs-internal/`，不随公开仓库发布。
- 数据库设计文档必须包含 E-R 说明、每张表的字段/类型/索引/设计理由。
- 接口文档必须包含：路径、方法、鉴权、入参、出参、错误码、示例。
- 文档中的图表与表结构保持单一来源，避免二次维护。
