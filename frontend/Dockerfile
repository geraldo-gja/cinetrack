FROM node:26.15.1-alpine@sha256:5f34ae846dc28d3666d2929d94301a3cf79ca946c36f467525ee869dfb171e33 AS build
WORKDIR /workspace
ENV NG_CLI_ANALYTICS=false
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts --no-fund --no-audit
COPY angular.json tsconfig*.json ./
COPY public public
COPY src src
RUN npm run build

FROM nginxinc/nginx-unprivileged:stable-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03
ENV NGINX_ENVSUBST_FILTER=^API_ORIGIN$ API_ORIGIN=http://api:8080
COPY default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /workspace/dist/cinetrack/browser/ /usr/share/nginx/html/
EXPOSE 8080
