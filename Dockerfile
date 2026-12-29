FROM eclipse-temurin:21.0.9_10-jdk-jammy AS dependencies
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew --no-daemon dependencies --configuration runtimeClasspath

FROM dependencies AS build
COPY src ./src
RUN ./gradlew --no-daemon installDist

FROM eclipse-temurin:21.0.9_10-jre-jammy AS runtime
RUN groupadd --system holocron && useradd --system --gid holocron --home-dir /app holocron
WORKDIR /app
COPY --from=build --chown=holocron:holocron /workspace/build/install/holocron-backend/ ./
USER holocron
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["/app/bin/holocron-backend"]
