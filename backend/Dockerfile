# Multi-stage build: the JDK and the Maven cache never reach the runtime image.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Dependencies are their own layer, so a source-only change does not re-download them.
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Run unprivileged: nothing in this service needs root.
RUN addgroup -S app && adduser -S app -G app
USER app

COPY --from=build /build/target/*.jar app.jar

EXPOSE 8080

# Respect the container's memory limit instead of the host's, and prefer IPv4 so
# outbound calls to iTunes / NVIDIA NIM work on hosts with broken IPv6 routing.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.net.preferIPv4Stack=true"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
