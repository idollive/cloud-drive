# GitCode 自托管 Runner（Linux + Docker）

> 适用阶段：J3。GitCode 托管 Runner 只有 Docker CLI，没有 Docker 引擎（`/var/run/docker.sock` 不存在），无法运行 `deploy/docker-compose.test.yml`。后端 78 个测试依赖 MySQL/Redis/SeaweedFS，因此后端 job 改到带 Docker 的自托管 Runner；前端仍在托管 Runner 上跑。

## 1. 目标架构

```text
GitCode CI
├─ backend  → [self-hosted, cloud-drive-ci]  Linux x64 + Docker Engine + Compose
└─ frontend → [ubuntu-latest, x64, small]     GitCode 托管 Runner
```

后端仍复用仓库内 `deploy/docker-compose.test.yml`（MySQL 3407 / Redis 6380 / SeaweedFS S3 9333），不引入第二套测试环境。

## 2. 主机要求

| 项 | 要求 |
| --- | --- |
| OS | Linux x64（Ubuntu 22.04/24.04 或 WSL2 Ubuntu） |
| 内存/磁盘 | ≥ 4GB 可用内存；≥ 10GB 空闲磁盘（镜像与 Maven 缓存） |
| 软件 | Git、Java 8（Runner 自身需要）、Docker Engine、Docker Compose v2、Maven 3.9、curl |
| 网络 | 能访问 `gitcode.com`、Docker Hub / 镜像加速、Maven Central |
| 端口 | 3407、6380、9333、9888 未被占用 |
| 权限 | Runner 用户可直接执行 `docker`（加入 `docker` 组），不要用 root 跑业务容器 |

自检：

```bash
docker info
docker compose version
java -version
mvn -v
git --version
```

`mvn` 必须是 3.9.x；GitCode 官方没有 `setup-maven` 插件，后端 job 直接调用主机上的 `mvn`。

### WSL2 说明

1. Docker Desktop → Settings → Resources → WSL Integration，为 Ubuntu 发行版开启集成。
2. 在 WSL 内执行 `docker info`、`docker compose version`，确认能连到 Docker Desktop。
3. 若 Runner 以服务方式运行失败，可直接用 `nohup ./run.sh &` 前台常驻，或启用 WSL 的 systemd 后注册服务。
4. Runner 工作目录放在 WSL 文件系统（如 `~/actions-runner`），不要放在 `/mnt/c`，避免大小写与权限问题。

## 3. 在 GitCode 注册 Runner

> **前置判断**：如果「项目设置」左侧只有基础设置、成员管理、角色及权限、仓库设置、提交设置、仓库镜像、LFS、保护分支、保护 Tag、PR 设置、WebHook、审计日志，而**没有 Runners**，说明该个人账号/仓库尚未开通自托管 Runner 管理。此时方案 1 不可用，需联系 GitCode 开通组织/企业能力或灰度，或改用 §8 的替代方案。

1. 打开仓库 →「项目设置」→「Runners」→「新增自定义 Runner」→「新增主机 Runner」。
2. 填写：
   - 名称：`cloud-drive-ci`
   - 工作目录：默认，或 `/opt/runner_cloud_drive`
   - 环境镜像：Linux x64
   - 自定义标签：`cloud-drive-ci`（workflow 依赖此标签）
   - 勾选「自动安装 Docker」与「重启免注册」（主机已装 Docker 时可取消自动安装）
3. 复制页面生成的安装命令/脚本。脚本内含**一次性注册 Token**，不要提交、不要贴到聊天或日志。
4. 在 Linux/WSL 主机执行该脚本；脚本会下载 Runner、安装依赖、注册并启动服务。
5. 回到「项目设置 → Runners」，确认状态为“在线”。

如果页面只给出手动配置：

```bash
mkdir -p ~/actions-runner && cd ~/actions-runner
# 下载页面提供的 Linux x64 Runner 包并解压
./config.sh --url https://gitcode.com/2301_81944263/cloud-drive \
  --token <一次性Token> \
  --name cloud-drive-ci --labels cloud-drive-ci --work _work
./run.sh
```

> Token 只从 GitCode 页面复制，禁止写入仓库、脚本或 shell history；用完即失效。

## 4. 验证 Runner 上的 Docker 与测试栈

在 Runner 主机执行：

```bash
cd <runner工作目录>/_work/cloud-drive/cloud-drive   # 以实际检出路径为准
docker compose -f deploy/docker-compose.test.yml up -d --build
docker ps
docker compose -f deploy/docker-compose.test.yml down -v --remove-orphans
```

若三条命令都成功，后端 job 的 `检查 Docker 与 Compose`、`启动测试中间件`、`等待 MySQL 就绪` 就能通过。

## 5. 触发与验收

```bash
git commit --allow-empty -m "chore(ci): 验证自托管 Runner"
git push origin dev
```

预期：

- 后端 job 落在 `cloud-drive-ci` 标签的 Runner 上；
- 两个 job 均绿；
- 失败时 `gitcode actions job log` 能定位到具体步骤。

如果 push 后没有新 run，而 `gitcode actions run list` 仍只有旧记录，属于平台触发问题（不是 Runner 问题）；`workflow_dispatch` 当前返回 400，需要向 GitCode 反馈。

## 6. 安全与维护

- Runner 使用专用用户/专用 WSL 发行版，不与生产环境共用 Docker。
- 不要给 Runner 挂载生产 `.env`、SSH 私钥、云 AK/SK；CI 只用测试口令。
- 定期执行 `docker system prune -f` 清理构建缓存；Maven 缓存由 `cache` 插件管理。
- 升级 Runner 时先停服务，保留工作目录与标签配置。
- 自托管 Runner 只服务本仓库，避免注册到组织级共享池。

## 7. 回滚

1. 在 GitCode「项目设置 → Runners」删除 Runner。
2. 后端 job 暂时改回托管 Runner 会再次失败；需要同时改回“前端 + 编译”的过渡方案，或暂停后端 CI。
3. 删除主机上的 Runner 目录与 systemd 服务。
## 8. 个人仓库没有 Runners 入口时的替代方案

| 方案 | 做法 | 代价 |
| --- | --- | --- |
| 8.1 平台开通（推荐） | 向 GitCode 反馈：个人仓库无 Runners 入口、#3 后 push 不触发、`workflow_dispatch` 400；申请开通组织/企业 Runner 能力或灰度 | 等待平台处理，期间 J3 阻塞 |
| 8.2 容器内自建中间件 | 后端 job 改 `container: ubuntu:22.04`，安装 MySQL 8 + Redis + S3 测试替身，不再依赖 Docker daemon | 每次 3–5 分钟；S3 替身与生产 SeaweedFS 不完全一致；实现复杂 |
| 8.3 过渡拆分 | 托管 Runner 只跑前端 `pnpm build` 与后端 `mvn -DskipTests package`；78 个集成测试用 `scripts/test-backend.ps1` 在本地/答辩机执行 | CI 覆盖下降，不满足 J3 原始 DoD；只能作为过渡 |
| 8.4 保持阻塞 | 不改 CI，保留本地 78/78 证据，等平台修复触发与 Runner 入口 | 无远端 CI 绿，不能宣称 J3 完成 |

> 任何方案都不允许删除测试、跳过用例或加 `continue-on-error` 来变绿。