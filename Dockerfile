FROM gradle:8.12-jdk21-alpine AS builder
WORKDIR /workspace

ARG SERVICE_NAME

COPY settings.gradle build.gradle ./
COPY config ./config
COPY common-lib ./common-lib
COPY catalog-service/build.gradle ./catalog-service/build.gradle
COPY member-service/build.gradle ./member-service/build.gradle
COPY inventory-service/build.gradle ./inventory-service/build.gradle
COPY circulation-service/build.gradle ./circulation-service/build.gradle
COPY fine-service/build.gradle ./fine-service/build.gradle
COPY notification-service/build.gradle ./notification-service/build.gradle

COPY ${SERVICE_NAME}/src ./${SERVICE_NAME}/src

RUN --mount=type=cache,target=/root/.gradle \
    gradle :${SERVICE_NAME}:bootJar --no-daemon -x checkstyleMain -x test

FROM eclipse-temurin:21-jre-alpine AS runtime
ARG SERVICE_NAME
ARG SERVER_PORT=8080

RUN apk add --no-cache curl \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup

WORKDIR /app
COPY --from=builder /workspace/${SERVICE_NAME}/build/libs/${SERVICE_NAME}.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser

ENV SERVER_PORT=${SERVER_PORT}
ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=70.0 -Xss256k -XX:MaxMetaspaceSize=128m"

EXPOSE ${SERVER_PORT}

HEALTHCHECK --interval=20s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS http://127.0.0.1:${SERVER_PORT}/actuator/health/liveness || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
