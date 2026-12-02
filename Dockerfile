# syntax=docker/dockerfile:1
#
# One build stage compiles all three modules. Each service is then a small JRE image holding one jar.
#   docker compose up --build                 build and start the aggregator and mock Provider B
#   docker build --target test .              run the whole test suite inside Docker

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
COPY aggregator aggregator
COPY mock-provider-a mock-provider-a
COPY mock-provider-b mock-provider-b
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

# Only built when asked for (--target test). Fails the build if any test fails.
FROM build AS test
RUN --mount=type=cache,target=/root/.m2 mvn -B test

FROM eclipse-temurin:21-jre AS mock-provider-b
WORKDIR /app
COPY --from=build /src/mock-provider-b/target/mock-provider-b-0.1.0.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM eclipse-temurin:21-jre AS mock-provider-a
WORKDIR /app
COPY --from=build /src/mock-provider-a/target/mock-provider-a-0.1.0.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM eclipse-temurin:21-jre AS aggregator
WORKDIR /app
COPY --from=build /src/aggregator/target/aggregator-0.1.0.jar app.jar
ENV AGGREGATOR_DB_PATH=/data/aggregator.db
VOLUME /data
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
