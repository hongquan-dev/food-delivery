# syntax=docker/dockerfile:1
# Image of the web app: the Vite build served by nginx, which also proxies /api to the gateway (nginx.conf).
# Build context: this folder. Used by ../docker-compose.yml; see "Docker" in ../README.md

# Stage 1: production build (npm run build). VITE_* values are fixed here: the defaults of src/config/env.ts
# (API under /api, no mock), since .env.development is only read by npm run dev and .env.local is not copied
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
RUN npm run build

# Stage 2: static files and the proxy
FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
