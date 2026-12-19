# Stage 1: Build con Maven 3.9.9 + JDK 21 (Alpine)
FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# Cache delle dipendenze Maven (layer riutilizzato finché pom.xml non cambia)
COPY pom.xml ./
RUN mvn dependency:go-offline -B

# Compilazione sorgenti e packaging del JAR eseguibile
COPY src ./src
RUN mvn package -DskipTests -B

# Stage 2: Runtime minimale JRE 21 Alpine non-root
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S aegis && adduser -S aegis -G aegis

COPY --from=build /app/target/*.jar app.jar
RUN chown aegis:aegis app.jar

USER aegis

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]