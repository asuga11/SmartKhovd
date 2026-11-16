FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
ARG VITE_API_URL=http://167.86.123.165:8080/api/v1
ARG VITE_ALLOWED_HOST=167.86.123.165
ENV VITE_API_URL=$VITE_API_URL
ENV VITE_ALLOWED_HOST=$VITE_ALLOWED_HOST
RUN npm run build

FROM nginx:1.28-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=5s --start-period=10s --retries=6 \
    CMD wget -q -O /dev/null http://127.0.0.1/health || exit 1
