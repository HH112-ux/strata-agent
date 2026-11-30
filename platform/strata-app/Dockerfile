FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/platform/strata-app/target/strata-app-*.jar /app/strata-app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/strata-app.jar"]
