FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package
RUN javac -d /health docker/HealthCheck.java
FROM eclipse-temurin:17-jre-jammy
ARG APP
WORKDIR /app
COPY --from=build /src/${APP}/target/${APP}-1.0.0.jar /app/app.jar
COPY --from=build /health /app/health
COPY config-repo /config-seed
ENV CONFIG_SEED=/config-seed
USER 10001
ENTRYPOINT ["sh","-c","exec java $JAVA_OPTS -jar /app/app.jar"]
