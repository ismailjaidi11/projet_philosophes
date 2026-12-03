# Dockerfile générique : docker build --build-arg MODULE=eureka-server .
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /app
COPY ${MODULE}/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY ${MODULE}/src src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]