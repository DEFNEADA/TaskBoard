# ---- Stage 1: build the jar ----
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /workspace

# Download dependencies first so this layer is cached when only source code changes
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src src
# Tests need Docker (Testcontainers), so they run in CI instead of inside the image build
RUN ./mvnw -B package -DskipTests

# ---- Stage 2: run the jar on a small JRE image ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
USER app

COPY --from=build /workspace/target/task-api-*.jar app.jar

EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
  CMD wget -qO- http://localhost:8080/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
