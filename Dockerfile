# Etapa 1: compilación del JAR ejecutable con Gradle y Java 17
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /workspace

COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY src ./src

RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew bootJar --no-daemon -x test

# Etapa 2: imagen ligera de ejecución con JRE 17
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && mkdir -p /app/uploads \
    && chown -R appuser:appgroup /app

COPY --from=build /workspace/build/libs/*-SNAPSHOT.jar /app/app.jar

ENV APP_PORT=8081
ENV UPLOAD_DIR=/app/uploads

EXPOSE 8081
USER appuser

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
