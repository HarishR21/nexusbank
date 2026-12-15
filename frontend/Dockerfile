FROM node:24-bookworm-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY angular.json tsconfig.json ./
COPY projects projects
RUN npm run build -- customer-portal && npm run build -- employee-portal

FROM nginx:stable-alpine
RUN apk upgrade --no-cache busybox busybox-binsh ssl_client
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/customer-portal/browser/ /srv/customer/
COPY --from=build /app/dist/employee-portal/browser/ /srv/employee/
EXPOSE 4200 4201
