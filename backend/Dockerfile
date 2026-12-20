# syntax=docker/dockerfile:1
# Image of one backend service, chosen with the build argument SERVICE (auth, restaurant, order, notification,
# gateway). The build context is the repository root, since the service needs ../libs, which is built here from
# source and never published. Used by docker-compose.yml; see "Docker" in README.md

# Stage 1: builds libs, common-lib, fd-grpc-api, fd-event-api and the five services in one Maven run, the same
# reactor as ./mvnw clean install at the root. Every image shares this stage, so Maven runs once for all of them
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY libs libs
COPY backend backend
# The cache mount keeps ~/.m2 (Maven itself, third-party jars) between builds; tests run outside Docker
RUN --mount=type=cache,target=/root/.m2 \
    sed -i 's/\r$//' mvnw && chmod +x mvnw \
    && ./mvnw -B -q package -DskipTests -am \
       -pl backend/fd-auth-service,backend/fd-restaurant-service,backend/fd-order-service,backend/fd-notification-service,backend/fd-gateway-service

# Stage 2: only a JRE and the fat jar of the service, which already holds the libs in BOOT-INF/lib
FROM eclipse-temurin:21-jre
ARG SERVICE
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /src/backend/fd-${SERVICE}-service/target/fd-${SERVICE}-service-*.jar app.jar
USER app
# Layer 2 of the config is mounted at /app/config/application.properties, which Spring Boot reads from the working dir
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
