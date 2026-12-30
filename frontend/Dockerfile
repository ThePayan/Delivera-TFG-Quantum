FROM node:22-alpine AS build

WORKDIR /app

COPY package*.json ./

RUN npm install

COPY . .

# If .env doesn't exist it uses the default .env
RUN [ -f .env ] || cp .env.docker.example .env

RUN [ -f .env ] || cp .env.docker.example .env

RUN npm run build

FROM nginxinc/nginx-unprivileged:alpine

COPY --from=build /app/dist /usr/share/nginx/html

USER nginx

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]