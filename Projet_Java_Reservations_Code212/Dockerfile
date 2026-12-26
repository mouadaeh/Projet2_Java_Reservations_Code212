FROM eclipse-temurin:17-jre

RUN groupadd --system appgroup && useradd --system --gid appgroup --uid 1001 appuser

WORKDIR /app
COPY target/reservations-1.0.0.jar /app/app.jar

USER appuser

ENV APP_HOST=0.0.0.0
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
