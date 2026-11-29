FROM eclipse-temurin:17-jre-alpine

LABEL maintainer="ULO Team"
LABEL description="User Lifecycle Orchestrator Backend"

RUN addgroup -S ulo && adduser -S ulo -G ulo

WORKDIR /app

COPY target/*.jar app.jar

RUN chown -R ulo:ulo /app

USER ulo

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
