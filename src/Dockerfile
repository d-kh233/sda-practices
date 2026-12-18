[System.IO.File]::WriteAllText("$PWD\Dockerfile", @'
#  Сборка и прогон тестов JUnit 5
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn clean test package && rm -f /app/target/original-*.jar

# Стадия 2: Чистый образ для запуска без исходников и временных файлов
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

COPY --from=builder /app/target/*.jar app.jar

ENTRYPOINT ["java", "-jar", "app.jar"]
'@)