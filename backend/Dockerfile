FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /build

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-alpine

LABEL maintainer="ULO Team"
LABEL description="User Lifecycle Orchestrator Backend"

RUN addgroup -S ulo && adduser -S ulo -G ulo

WORKDIR /app

COPY --from=builder /build/target/*.jar app.jar

RUN chown -R ulo:ulo /app

USER ulo

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=45s --retries=3 \
  CMD sh -c 'wget --no-verbose --tries=1 --spider "http://localhost:${PORT:-8080}/api/v1/health" || exit 1'

ENTRYPOINT ["sh", "-c", "exec java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom -Dserver.port=${PORT:-8080} -jar app.jar"]
