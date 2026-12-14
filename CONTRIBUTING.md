# 贡献指南（CONTRIBUTING）

谢谢关注本仓库。本项目是个人云盘项目，代码与文档以「可运行、可复现、可审查」为第一目标。提交前请先阅读 [CONVENTIONS.md](CONVENTIONS.md) 与 [AGENTS.md](AGENTS.md)。

## 1. 分支模型

| 分支 | 用途 | 规则 |
| --- | --- | --- |
| `main` | 稳定、可演示版本 | 受保护，禁止直接 push；只接受来自 `dev` 的 PR，且本地验证通过 |
| `dev` | 日常集成分支 | 功能与修复先合入 `dev` |
| `feature/<模块>-<说明>` | 功能开发 | 从 `dev` 切出，完成后 PR 回 `dev` |
| `fix/<说明>` | 缺陷修复 | 从 `dev` 切出，完成后 PR 回 `dev` |
| `docs/<说明>` | 纯文档变更 | 可小步合并，仍需本地验证 |

一次 PR 只做一件事；不要把格式化、功能、文档混在一个 PR 里。

## 2. 提交信息

格式：`<type>(<scope>): <中文描述>`（Conventional Commits）。

- type：`feat`、`fix`、`docs`、`style`、`refactor`、`test`、`chore`、`build`
- scope：`auth`、`file`、`folder`、`share`、`upload`、`admin`、`tag`、`recycle`、`test`、`docs`、`deploy`、`security`
- 示例：
  - `feat(share): 支持按下载次数限制分享`
  - `fix(file): 修复回收站还原后父目录不存在`
  - `docs(deploy): 补充生产密钥轮换步骤`

多行提交信息请使用文件：`git commit -F .tmp/msg.txt`（`-m` 中的 `\n` 会变成字面量）。

## 3. 本地验证（提交前必须通过）

```powershell
# 后端：85 个测试（自动拉起独立测试中间件）
powershell -ExecutionPolicy Bypass -File scripts\test-backend.ps1

# 前端：生产构建
cd frontend
pnpm install --frozen-lockfile
pnpm build

# 仓库卫生：gitleaks 全历史扫描 + 敏感文件/大对象检查
powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1
```

涉及接口、表结构、部署配置的改动，必须同步修改 `docs/` 对应文档：

- 表结构：`docs/02-数据库设计.md` + `deploy/schema.sql`
- 接口与错误码：`docs/03-接口设计.md`
- 部署与环境变量：`docs/快速使用.md`、`deploy/.env.example`
- 测试结论：由 `scripts/release-check.ps1` 在本地生成并保留输出，不随公开仓库发布

## 4. 代码规范摘要

- 后端：Controller 只做校验与调用；Service 不返回 Entity；业务异常抛 `BusinessException(ResultCode.XXX)`；日志用 Slf4j，禁止打印密码、Token、提取码。
- 前端：组合式 API；请求统一走 `src/api/request.js`；页面必须处理加载中、空数据、错误三态；样式使用设计 token。
- 数据库：InnoDB + utf8mb4；不用外键但必须有索引；审计字段按 `docs/02` §3 逐表定义；DDL/DML 必须写入 `deploy/`。

## 5. Pull Request 检查清单

- [ ] 目标分支是 `dev`（`main` 只接受 `dev` 的发布 PR）
- [ ] 提交信息符合 Conventional Commits
- [ ] 后端测试 / 前端构建 / 仓库扫描通过（`scripts\release-check.ps1`）
- [ ] 新增或修改行为有对应测试，且没有删除/跳过用例来「变绿」
- [ ] 相关文档已同步
- [ ] 没有提交 `.env`、证书、日志、`target/`、`node_modules/`、`.tmp/`
- [ ] PR 描述写清楚「改了什么、为什么、怎么验证、回滚方式」

## 6. Issue

- 缺陷请使用 Bug 模板，附复现步骤、期望/实际结果、脱敏后的日志与 `traceId`。
- 功能建议请使用 Feature 模板，说明使用场景与验收标准。
- 安全漏洞**不要**公开提 Issue；请按 [SECURITY.md](SECURITY.md) 使用 GitHub 私有漏洞报告，并附最小复现。
- 禁止在 Issue/PR 中粘贴真实密码、Token、AK/SK、生产 `.env`、内网 IP 或用户文件内容。

## 7. 许可证

贡献即表示同意以 [MIT License](LICENSE) 授权。新增第三方代码或素材必须在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 登记来源与许可证。
