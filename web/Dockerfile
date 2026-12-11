# syntax=docker/dockerfile:1
# 웹 이미지(결정 기록 0026). web 폴더에서 빌드한다: docker build web
# Nuxt Node 서버 배포 방식을 따른다: https://nuxt.com/docs/getting-started/deployment#nodejs-server

# 1) 빌드. Node 메이저 버전은 web/.nvmrc와 같다.
FROM node:24-trixie-slim@sha256:dba4ec110a0d6a2f5c030319586a231e634325e344b80577e25f9cbf303aa6f7 AS build
WORKDIR /web
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts
COPY . .
RUN npm run postinstall && npm run build

# 2) 실행 이미지: 빌드 결과(.output)만 담는다. Nitro가 필요한 의존성을 .output 안에 함께 넣는다.
FROM node:24-trixie-slim@sha256:dba4ec110a0d6a2f5c030319586a231e634325e344b80577e25f9cbf303aa6f7
ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=8080
WORKDIR /web
COPY --from=build /web/.output ./.output
# 기반 이미지의 node 사용자(UID 1000). Kubernetes의 runAsNonRoot가 확인할 수 있게 숫자로 둔다.
USER 1000:1000
EXPOSE 8080
# Spring 주소는 NUXT_API_BASE로 바꾼다(기본 http://127.0.0.1:8081/api, 배포 가이드 5.2).
CMD ["node", ".output/server/index.mjs"]
