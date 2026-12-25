FROM node:24-bookworm-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY .postcssrc.json angular.json tsconfig.json ./
COPY projects projects
RUN npm run build -- customer-portal && npm run build -- employee-portal

FROM nginx:stable-alpine
# Apply available Alpine security updates.
RUN apk upgrade --no-cache
COPY portals.conf.template /srv/portals.conf.template
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/customer-portal/browser/ /srv/customer/
COPY --from=build /app/dist/employee-portal/browser/ /srv/employee/
EXPOSE 4200 4201
