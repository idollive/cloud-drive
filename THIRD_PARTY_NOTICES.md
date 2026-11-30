# 第三方软件与素材许可证清单（THIRD PARTY NOTICES）

本文件对应阶段 J5，覆盖仓库直接依赖、运行时基础设施、构建/测试工具与演示素材。基准日期：2026-11-30。

> 说明：本项目源码以 [MIT License](LICENSE) 授权。下列第三方组件仍受各自许可证约束；本文件不改变其许可证，也不构成法律意见。发布前如新增依赖或素材，必须在本文件登记。

## 1. 后端直接依赖

版本以 `backend/pom.xml` 与本地 Maven 元数据为准；许可证取自上游 POM 的 `<licenses>` 声明。

| 组件 | 版本 | 许可证 | 用途 |
| --- | --- | --- | --- |
| Spring Boot Starter Web / Validation / Security / Data Redis | 3.2.12 | Apache-2.0 | Web、校验、安全、Redis |
| Spring Boot Starter Test | 3.2.12 | Apache-2.0 | 测试 |
| Spring Security Test | 6.2.x（随 Boot） | Apache-2.0 | 测试 |
| JJWT（jjwt-api / jjwt-impl / jjwt-jackson） | 0.12.6 | Apache-2.0 | JWT 签发与校验 |
| MyBatis-Plus（spring-boot3-starter / jsqlparser） | 3.5.9 | Apache-2.0 | ORM、分页 |
| MySQL Connector/J | 8.3.0 | **GPL-2.0 + Universal FOSS Exception** | JDBC 驱动（见 §6 风险 1） |
| AWS SDK for Java v2（s3 / apache-client） | 2.29.52 | Apache-2.0 | S3 协议客户端 |
| springdoc-openapi-starter-webmvc-ui | 2.3.0 | Apache-2.0 | OpenAPI 3 |
| Knife4j OpenAPI3 Jakarta Starter | 4.5.0 | Apache-2.0 | 接口文档 UI |
| Lombok | 1.18.36 | MIT | 编译期代码生成 |

主要测试传递依赖：JUnit 5（EPL-2.0）、Mockito（MIT）、AssertJ（Apache-2.0）、Hamcrest（BSD-3-Clause）。均为测试范围，不进入运行时镜像。

## 2. 前端依赖

`frontend/package.json` 直接依赖：

| 组件 | 版本范围 | 许可证 |
| --- | --- | --- |
| vue | ^3.5.13 | MIT |
| vue-router | ^4.5.0 | MIT |
| pinia | ^2.3.0 | MIT |
| axios | ^1.7.9 | MIT |
| element-plus | ^2.9.1 | MIT |
| @element-plus/icons-vue | ^2.3.1 | MIT |
| @vitejs/plugin-vue | ^5.2.1 | MIT |
| vite | ^6.0.7 | MIT |

`pnpm licenses list --json` 实测（含传递依赖）：MIT 82 个、BSD-2-Clause 1 个（`entities`）、BSD-3-Clause 2 个（`normalize-wheel-es`、`source-map-js`）、ISC 1 个（`picocolors`）。**无 GPL/AGPL/SSPL 前端依赖。**

## 3. 运行时基础设施

| 组件 | 镜像/版本 | 许可证 | 使用方式 |
| --- | --- | --- | --- |
| MySQL | `mysql:8.0` | GPL-2.0（服务端） | 独立容器，仅本机/内网访问，不随源码分发 |
| Redis | `redis:7-alpine` | 7.2 及更早 BSD-3-Clause；7.4+ RSALv2 / SSPLv1 | 独立容器，仅作缓存，不修改、不分发二进制 |
| SeaweedFS | `chrislusf/seaweedfs:latest`（项目 Dockerfile 仅加 `tzdata`） | Apache-2.0 | 独立容器，S3 网关与 Filer |
| Nginx | 官方镜像 | BSD-2-Clause | 反向代理与静态资源 |
| Eclipse Temurin JDK/JRE | 17 | GPL-2.0 + Classpath Exception | 构建与运行 |
| Node.js | 22（Docker 前端构建阶段） | MIT | 仅构建阶段 |
| Debian/Alpine 基础镜像 | 随官方镜像 | 各自发行版许可证 | 基础运行环境 |

## 4. 构建、测试与文档工具

| 工具 | 许可证 | 用途 |
| --- | --- | --- |
| Maven | Apache-2.0 | 后端构建 |
| pnpm | MIT | 前端包管理 |
| Vite | MIT | 前端构建 |
| gitleaks（Docker 官方镜像） | MIT | 全历史密钥扫描 |
| Knife4j / springdoc | Apache-2.0 | 接口文档 |
| Lighthouse / Puppeteer（一次性截图与审计） | Apache-2.0 | 前端质量报告（产物在 `docs/assets/frontend/`） |

## 5. 素材与文档

| 素材 | 来源 | 授权/处理 |
| --- | --- | --- |
| `docs/assets/frontend/*.png` | 本项目页面，Puppeteer + Edge 本地截图 | 项目自有，随 MIT 授权 |
| `docs/assets/frontend/lighthouse/*` | Lighthouse 本地生成 | 工具输出，随项目文档使用 |
| `scripts/demo-assets/*` | `gen-assets.py` 生成的示例 docx/xlsx/zip/png/csv/md | 项目自有，无第三方版权内容 |
| `docs/materials/**`（任务书、开题报告、学校模板、答辩词） | 学校/个人材料 | **不在 MIT 授权范围**，含个人信息；公开仓库前必须移除或保持仓库私有（见 §6 风险 3） |
| 字体 | 使用系统字体，无内置字体文件 | 不涉及再分发 |

## 6. 需要人工确认的合规风险

1. **MySQL Connector/J 为 GPL-2.0 + Universal FOSS Exception**。本项目通过 Maven 以运行时依赖使用官方驱动，未修改、未单独分发其源码；Universal FOSS Exception 允许在开源项目中使用。若学校/导师要求「全部依赖必须为 MIT/Apache」，需改为 MariaDB Connector/J（LGPL-2.1）或获取 Oracle 商业授权。**发布前由人工确认。**
2. **Redis 7.4+ 改为 RSALv2/SSPLv1**。当前使用未固定补丁的 `redis:7-alpine`，可能被拉取到 7.4+。本项目仅将其作为独立缓存服务，不修改、不分发；如需完全宽松许可，将镜像固定为 `redis:7.2-alpine`（BSD-3-Clause）。**K 阶段固定镜像 digest 时一并处理。**
3. **`docs/materials/` 含学校任务书、开题报告、答辩词等个人材料**，不属于 MIT 授权范围。若 GitCode 仓库转为公开，必须先决定：
   - 保持仓库私有（推荐，零历史改写风险）；或
   - 备份裸仓库后用 `git filter-repo` 移除该目录并重写历史（需人工确认与备份，见 docs/13 §8）。
4. **`chrislusf/seaweedfs:latest` 与 `redis:7-alpine` 未固定 digest**，存在供应链漂移风险；K 阶段发布流程应固定版本与 digest，并记录 SBOM/校验和。
5. 本项目未引入 GPL/AGPL 前端库；如后续新增，必须在 PR 中说明并更新本清单。

## 7. 复核命令

```powershell
# 前端依赖许可证汇总
cd frontend
pnpm licenses list --json

# 后端依赖版本与 POM 许可证（需本地 Maven 仓库）
cd backend
mvn -o dependency:list

# 仓库密钥与体积
powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1
```

## 8. 变更记录

| 日期 | 变更 |
| --- | --- |
| 2026-11-30 | 初版：覆盖后端 11 组直接依赖、前端 8 个直接依赖、6 类基础设施、素材来源与 5 项风险 |