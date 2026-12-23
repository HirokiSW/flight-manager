# flight-manager

Flight management API (Java 17, Spring Boot 4.2.0) with a React/Vite web client.

## Structure

```
flight-manager/
  api/              # Spring Boot API (pom.xml here, no extra nesting)
  web/              # React + Vite + TypeScript client
```

## API setup

Requirements: Java 17, Maven, PostgreSQL.

1. Create a local PostgreSQL database named `flight_manager`.
2. Set environment variables (never commit real values):
   - `DB_URL` — JDBC URL, e.g. `jdbc:postgresql://localhost:5432/flight_manager`
   - `DB_USERNAME` — database user
   - `DB_PASSWORD` — database password
   - `JWT_SECRET` — secret for signing JWTs
   - `CORS_ORIGINS` — comma-separated allowed origins
   - `PORT` — optional, defaults to `8080`
3. Run the API:
   ```
   cd api
   ./mvnw spring-boot:run
   ```
   (or `./mvnw verify` to run tests including the Testcontainers context test)

Flyway migrations live in `api/src/main/resources/db/migration/`.

## Web setup

```
cd web
npm install
npm run dev
```

## CI

`.github/workflows/ci.yml` runs `./mvnw -B verify` in `api/` on push and pull requests to `main`.
