# flight-manager

Flight management API (Java 17, Spring Boot 4.2.1) with a React/Vite web client.

## Structure

```
flight-manager/
  api/flight-manager/   # Spring Boot API (pom.xml here)
  web/                  # React + Vite + TypeScript client (scaffold, not used yet)
  docs/                 # local planning notes, ignored by Git
```

## API setup

Requirements: Java 17, PostgreSQL, Docker (for the Testcontainers test).

1. Create a local PostgreSQL database named `flight_manager` (port `5432`).
2. Set environment variables (never commit real values):
   - `DB_PASSWORD` — required, database password
   - `JWT_SECRET` — required, JWT signing secret (at least 32 bytes, used from Session 3)
   - `ADMIN_EMAIL` — required, first admin email (used from Session 4)
   - `ADMIN_PASSWORD` — required, first admin password (used from Session 4)
   - `DB_URL` — optional, defaults to `jdbc:postgresql://localhost:5432/flight_manager`
   - `DB_USERNAME` — optional, defaults to `postgres`
   - `CORS_ORIGINS` — optional, defaults to `http://localhost:5173`
   - `PORT` — optional, defaults to `8080`
3. Run the API from `api/flight-manager/`:
   ```
   cd api/flight-manager
   ./mvnw spring-boot:run
   ```
   On Windows use `.\mvnw.cmd spring-boot:run`.

Tests (Testcontainers starts PostgreSQL, so Docker must be running):

```
cd api/flight-manager
./mvnw verify
```

Flyway migrations live in `api/flight-manager/src/main/resources/db/migration/`.

## Web setup

```
cd web
npm install
npm run dev
```

## CI

`.github/workflows/ci.yml` runs `./mvnw -B verify` in `api/flight-manager/` on push and pull requests to `main`.
