FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/connecthub-api-0.1.0-SNAPSHOT.jar /app/connecthub-api.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/connecthub-api.jar"]
