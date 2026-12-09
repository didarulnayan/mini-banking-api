# syntax=docker/dockerfile:1

# ---- Stage 1: build the jar with the Maven wrapper (needs a full JDK) -------------------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Dependencies change less often than code: download them in their own cached layer
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
# Tests run in CI (`mvnw verify`); the image build only packages
RUN ./mvnw -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/mini-banking-api-*.jar extract --layers --launcher --destination extracted

# ---- Stage 2: small runtime image (JRE only, no build tools, no source code) ------------
FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app

# One layer per jar section: a code change only replaces the small "application" layer
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

# Never run as root inside the container
USER app
EXPOSE 8080
# Size the heap from the container's memory limit, not the host's
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
