
# --- Build stage ---
FROM gradle:8.5-jdk17 AS builder
WORKDIR /app
COPY . .
RUN gradle build --no-daemon

# --- Runtime stage ---
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=builder /app/build/libs/railway-java-app.jar app.jar
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]
