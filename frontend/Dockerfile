FROM node:24.16.0-alpine AS build
WORKDIR /app/frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
COPY contracts/ /app/contracts/
COPY data/fixtures/images/fixture_001.png /app/data/fixtures/images/fixture_001.png
RUN npm run build

FROM nginx:1.28.0-alpine
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/frontend/dist /usr/share/nginx/html
EXPOSE 80
