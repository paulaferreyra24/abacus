# One container for Render's free plan: Caddy serves the web app and forwards /api to the API
# in the same container. Build from the repository root:
#   docker build -f render/Dockerfile .
# The deploy repository's compose file runs the two parts apart (backend/ and frontend/).

FROM node:24-alpine AS web
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend .
RUN npm run build

FROM eclipse-temurin:25-jdk AS api
WORKDIR /app
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN sed -i 's/\r$//' mvnw && ./mvnw -q -B dependency:go-offline
COPY backend/src src
RUN ./mvnw -q -B -DskipTests -Dspotless.check.skip=true package \
    && cp target/abacus-*.jar app.jar

FROM eclipse-temurin:25-jre-alpine
COPY --from=caddy:2-alpine /usr/bin/caddy /usr/bin/caddy
RUN adduser -S -u 10001 abacus
WORKDIR /app
COPY --from=api /app/app.jar app.jar
COPY --from=web /app/dist/frontend/browser /srv
COPY render/Caddyfile /etc/caddy/Caddyfile
COPY render/start.sh /start.sh
USER abacus
# Render sets PORT; Caddy listens on it.
ENV PORT=10000 HOME=/tmp
EXPOSE 10000
CMD ["sh", "/start.sh"]
