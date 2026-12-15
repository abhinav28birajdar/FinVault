FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B package -DskipTests
FROM eclipse-temurin:21-jre
COPY --from=build /app/target/bank-1.0.jar /bank.jar
USER 10001
ENTRYPOINT ["java","-jar","/bank.jar"]