FROM chrislusf/seaweedfs:latest

# 官方镜像基于 alpine，没有 tzdata；只设 TZ 环境变量不会生效（Go 会回退到 UTC）。
# 装上 tzdata 后 TZ=Asia/Shanghai 才能让 Filer 界面和日志显示北京时间。
USER root
RUN apk add --no-cache tzdata
ENV TZ=Asia/Shanghai
