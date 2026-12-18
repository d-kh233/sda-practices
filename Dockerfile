FROM maven:3.9-eclipse-temurin-17-alpine AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean test package && rm -f /app/target/original-*.jar
FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y xvfb libxrender1 libxtst6 libxi6 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
ENTRYPOINT ["xvfb-run", "-a", "java", "-jar", "app.jar"]
