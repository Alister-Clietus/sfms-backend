# Stage 1: Build
FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /app

# Cache dependencies by copying pom.xml first
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build
COPY src ./src
# Skip tests during build stage; tests are handled by the CI pipeline
RUN mvn clean package -DskipTests -B

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Create a non-root user for security (SEC-019 principle applied early)
RUN addgroup --system spring && adduser --system --ingroup spring spring
USER spring:spring

# Expose standard port
EXPOSE 8080

# Copy the built artifact from the build stage
COPY --from=build /app/target/sfms-backend-0.1.0-dev.jar app.jar

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]