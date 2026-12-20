# syntax=docker/dockerfile:1
FROM eclipse-temurin:27-jdk-alpine AS build
ARG SERVICE_NAME
WORKDIR /workspace

RUN apk add --no-cache maven

COPY pom.xml ./
COPY services/api-gateway/pom.xml services/api-gateway/
COPY services/auth-service/pom.xml services/auth-service/
COPY services/catalog-service/pom.xml services/catalog-service/
COPY services/order-service/pom.xml services/order-service/
COPY services/interaction-service/pom.xml services/interaction-service/
COPY services/payment-service/pom.xml services/payment-service/

COPY services/${SERVICE_NAME}/src services/${SERVICE_NAME}/src
RUN mvn -B -pl services/${SERVICE_NAME} -am package -DskipTests

FROM eclipse-temurin:27-jre-alpine
ARG SERVICE_NAME
WORKDIR /app

RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

COPY --from=build /workspace/services/${SERVICE_NAME}/target/*.jar app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
