# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
# The cache mount keeps downloaded dependencies between builds
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp package -DskipTests

FROM alpine:3.25
WORKDIR /app
# The base image can be older than the latest security fixes
RUN apk upgrade --no-cache && apk add --no-cache openjdk17-jre-headless && adduser -S -H app
COPY --from=build /app/target/*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
