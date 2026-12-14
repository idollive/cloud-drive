# 接口安全回归脚本

## 脚本

- `security-tests.mjs`：阶段 D 的认证、越权、分享、上传与 CORS 基线，以及阶段 E 的 Redis/S3 故障、Header 票据、最小元数据、20MB 流式投递、GC 和回收站自动清理。
- `perf.mjs`：阶段 G3 性能复测。输出文件列表 / 关键词检索 / 10 并发列表的 p50/p95/p99，以及 10 并发小文件上传成功率；造数会自动删除。
- 安全脚本当前共 **49 个检查点**。结果默认写入 `.tmp/security/security-results.json`，可用 `RESULTS_FILE` 覆盖。

## 性能复测（G3）

```powershell
# 默认 http://127.0.0.1:8080，登录 demo/Demo@123456（需先运行 node scripts/seed-demo.mjs）
node scripts/tests/perf.mjs

# 自定义账号、地址与样本量
$env:BASE = "http://127.0.0.1:8080"
$env:CD_USERNAME = "你注册的账号"
$env:CD_PASSWORD = "对应密码"
$env:ITER = "200"
$env:CONC = "10"
node scripts/tests/perf.mjs
Remove-Item Env:BASE, Env:USERNAME, Env:PASSWORD, Env:ITER, Env:CONC
```

结论口径：绝对目标 P95 < 500ms；阶段 D 基线为列表 6.15ms，G3 要求同拓扑不劣化 20%。

## 前置条件

1. 在仓库根目录启动完整环境：

   ```powershell
   docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --build
   ```

2. 后端健康检查返回 `code=0`，MySQL、Redis、SeaweedFS 均正常。
3. 本机可执行 Node.js（支持原生 fetch/FormData/Blob）和 Docker CLI。

## 执行

PowerShell（默认后端端口 8080）：

```powershell
node scripts/tests/security-tests.mjs
```

自定义后端地址：

```powershell
$env:BASE = "http://127.0.0.1:8080/api/v1"
node scripts/tests/security-tests.mjs
Remove-Item Env:BASE
```

期望输出：

```text
SEC SUMMARY {"total":49,"pass":49,"fail":0}
```

## 可选环境变量

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `BASE` | `http://127.0.0.1:8080/api/v1` | 后端 API 基址 |
| `RESULTS_FILE` | `.tmp/security/security-results.json` | JSON 结果路径 |
| `REDIS_PASSWORD` | 项目开发默认值 | Redis 恢复探活 |
| `MYSQL_PASSWORD` | 项目开发默认值 | 构造/检查回收站到期记录 |
| `S3_ACCESS_KEY` / `S3_SECRET_KEY` | 项目开发默认值 | 构造并检查孤儿对象 |

## 安全注意事项

- **仅用于本地/测试环境，不要在生产运行。** 脚本会注册随机测试账号、上传文件，并短暂停止 `cloud-drive-redis`、`cloud-drive-seaweedfs`。
- GC/回收站测试会临时重建 `cloud-drive-backend`，将两项任务设为每 5 秒执行并把 GC 宽限期设为 0；结束后重建回 `deploy/.env` 的默认配置。
- 所有故障操作均使用 `try/finally` 恢复服务。若人工强制中断进程，应检查并执行：

  ```powershell
  docker start cloud-drive-redis cloud-drive-seaweedfs
  docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --no-deps backend
  ```

- 不输出 Token 或密码；日志中只记录用例、状态和必要的非敏感对象键。
