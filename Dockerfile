FROM eclipse-temurin:21-jre-jammy

WORKDIR /app
COPY target/taskforge-1.0.0.jar app.jar

EXPOSE 8090
ENTRYPOINT ["java", "-jar", "app.jar"]
