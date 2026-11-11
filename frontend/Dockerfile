# ---- build stage ----
FROM node:20-alpine AS build
WORKDIR /app

RUN corepack enable

COPY package.json ./
COPY pnpm-workspace.yaml ./
RUN corepack prepare pnpm@11.22.0 --activate && pnpm install --no-frozen-lockfile

COPY . .
RUN pnpm build

# ---- runtime stage ----
FROM nginx:1.27-alpine

COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80
