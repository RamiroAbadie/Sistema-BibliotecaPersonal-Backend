# syntax=docker/dockerfile:1
# Backend Spring Boot. Imágenes fijadas por versión y digest para builds reproducibles.

# ── Build ────────────────────────────────────────────────────────────────────
FROM maven:3.9.11-eclipse-temurin-21@sha256:6fdc855a6ed81d288ca7ca37ac6ff5e9308b612485c0801d70b25a858c83d237 AS build
WORKDIR /app
COPY pom.xml .
# Capa de dependencias: solo se rehace si cambia el pom
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src ./src
# Los tests de integración necesitan Docker (Testcontainers): se corren fuera
# de la imagen con ./mvnw test
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
 && cp target/biblioteca-*.jar /app/app.jar

# ── Runtime ──────────────────────────────────────────────────────────────────
FROM eclipse-temurin:21.0.13.1_2-jre@sha256:b57b0a974dc5ba8b24009a97aeb9ffd178e172727736279e5de73605f40c6813
WORKDIR /app
COPY --from=build /app/app.jar app.jar
# Usuario sin privilegios que ya trae la imagen base
USER ubuntu
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Djava.security.egd=file:/dev/urandom"
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
  CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
