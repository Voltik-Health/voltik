# Voltik web: static build served by unprivileged nginx on port 3000.
# Build context is apps/web (voltik-infra Jenkins/deploy_config.json).

FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/voltik/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 3000
# Same probe as the compose healthcheck.
HEALTHCHECK --interval=15s --timeout=3s --retries=3 CMD wget -qO- http://127.0.0.1:3000/ >/dev/null 2>&1 || exit 1
