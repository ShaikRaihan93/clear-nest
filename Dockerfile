FROM node:22-alpine AS frontend
WORKDIR /web
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM gradle:8.13-jdk17 AS backend
WORKDIR /project
COPY settings.gradle ./
COPY backend/build.gradle backend/build.gradle
COPY backend/src backend/src
COPY --from=frontend /web/dist backend/src/main/resources/static
RUN gradle :backend:bootJar --no-daemon

FROM eclipse-temurin:17-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
    && groupadd --system planner && useradd --system --gid planner planner
WORKDIR /app
COPY --from=backend /project/backend/build/libs/backend-1.0.0.jar app.jar
USER planner
EXPOSE 9088
ENTRYPOINT ["java", "-jar", "app.jar"]
