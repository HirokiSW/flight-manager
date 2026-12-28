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

## Deployment

The API runs on Render from the Docker image built by `api/flight-manager/Dockerfile`.
The database is PostgreSQL on Neon. Flyway applies migrations automatically on startup;
never edit an applied migration, add a new one instead.

Live instance: https://flight-manager-api.onrender.com

### 1. Neon (PostgreSQL)

1. Create a dedicated Neon project/database for `flight-manager` (region Singapore).
2. Copy the connection details and build the JDBC URL with `sslmode=require`:
   `jdbc:postgresql://<host>/<database>?sslmode=require`
3. On the first API startup, Flyway creates the schema and seeds reference data
   (cities, flights, cabin classes, add-ons). Confirm it in Neon:
   `SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;`

### 2. Render (API)

Create a **Web Service** from the GitHub repository with:

| Setting | Value |
|---|---|
| Name | `flight-manager-api` |
| Region | Singapore |
| Root Directory | `api/flight-manager` |
| Runtime | Docker |
| Branch | `main` |
| Auto-Deploy | Yes (on push to `main`) |
| Health Check Path | `/actuator/health` |

Environment variables (entered in Render, never committed):

| Variable | Value |
|---|---|
| `DB_URL` | Neon JDBC URL ending in `?sslmode=require` |
| `DB_USERNAME` | Neon database user |
| `DB_PASSWORD` | Neon database password |
| `JWT_SECRET` | Random secret, at least 32 bytes |
| `ADMIN_EMAIL` | Email for the bootstrap admin account |
| `ADMIN_PASSWORD` | Password for the bootstrap admin account |
| `CORS_ORIGINS` | Allowed web origin(s), comma-separated |

Render supplies `PORT`; the app reads it (`server.port=${PORT:8080}`). The admin
bootstrap runs on every restart without overwriting an existing password.

### 3. Smoke test

Run from the repository root (requires `curl` and `python3` or `python`):

```bash
BASE_URL=https://<your-service>.onrender.com \
ADMIN_EMAIL=<admin email> \
ADMIN_PASSWORD=<admin password> \
./scripts/smoke-test.sh
```

It waits for cold starts (`HEALTH_TIMEOUT`, default 300 seconds), checks seeded
cities/flights/cabin classes/add-ons, runs the full flow (register, login, crew,
schedule, search, passenger, booking, cancel, reports) and forbidden calls
(401/403/404/409), and exits non-zero on the first failure. It creates live data
(smoke users, crew, schedule, passenger, booking) each run.

### 4. Redeploy and rollback

- **Redeploy:** push to `main` (automatic), or use **Manual Deploy** in Render; a
  previous deploy can be redeployed from the Render **Deploys** list.
- **Rollback:** revert the bad commit on `main` and push, then redeploy. Flyway
  migrations are forward-only: if a release included a new migration, write a new
  corrective migration instead of editing or deleting applied ones. For data
  recovery use Neon's restore/branch feature before redeploying older code.
- **Secrets:** rotate `DB_PASSWORD`, `JWT_SECRET` or `ADMIN_PASSWORD` in Render's
  environment settings; all existing tokens become invalid when `JWT_SECRET` changes.
