FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
# Tests run in CI (`./mvnw verify`); the image only packages the application.
RUN ./mvnw -q -B -DskipTests -Dspotless.check.skip=true package \
    && cp target/abacus-*.jar app.jar

FROM eclipse-temurin:25-jre-alpine
RUN adduser -S -u 10001 abacus
WORKDIR /app
COPY --from=build /app/app.jar app.jar
USER abacus
EXPOSE 8080
# Needs ABACUS_DB_URL, ABACUS_DB_USER, ABACUS_DB_PASSWORD and ABACUS_JWT_SECRET (README).
# Flyway applies migrations at start.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
