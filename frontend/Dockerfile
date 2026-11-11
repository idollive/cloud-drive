# ---- build stage ----
FROM node:20-alpine AS build
WORKDIR /app

# 国内网络下走 npmmirror，避免 npmjs 拉包慢/超时
RUN npm config set registry https://registry.npmmirror.com \
    && npm i -g pnpm@11.22.0

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN pnpm install --no-frozen-lockfile --registry=https://registry.npmmirror.com

COPY . .
RUN pnpm build

# ---- runtime stage ----
FROM nginx:1.27-alpine

COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80
