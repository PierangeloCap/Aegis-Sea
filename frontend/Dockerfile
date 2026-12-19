# Stage 1: Build produzione Angular 22 con Node 24 LTS Alpine
FROM node:24-alpine AS build
WORKDIR /app

# Cache dipendenze npm (layer riutilizzato finché package*.json non cambia)
COPY package.json package-lock.json ./
RUN npm ci

# Copia mirata dei file sorgenti (evita di inviare node_modules/dist)
COPY angular.json tsconfig*.json ./
COPY public ./public
COPY src ./src
RUN npm run build

# Stage 2: Runtime Nginx minimale per SPA + reverse proxy verso api-gateway
FROM nginx:1.27-alpine AS runtime

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]