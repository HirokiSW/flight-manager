# flight-manager

Live app: https://flight-manager-web.onrender.com
Live API: https://flight-manager-api.onrender.com
API docs: https://flight-manager-api.onrender.com/swagger-ui/index.html

A flight booking and operations API built with Java 17, Spring Boot 4.2.1, PostgreSQL and Flyway, paired with a React, Vite and TypeScript web app. It handles accounts, passenger profiles, crew, flight schedules, bookings, cancellations and admin reports.

## Features

Authentication uses JWT bearer tokens. Customers register with email and password, then log in to receive a token. The first admin account is created at startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.

Admins manage crew members, flight schedules, fares and crew assignments. A schedule needs at least one crew member, and crew members cannot be assigned to overlapping schedules. A schedule with bookings cannot be deleted.

Public search filters schedules by origin city, optional destination city and date. Results include the flight, schedule times, fares and seats left.

Customers manage their own passengers. Admins can read every passenger, while only the owner can update or delete one. Passengers with bookings cannot be deleted.

Bookings can hold multiple legs and optional add-ons with quantity limits. Creating a booking locks the fares in a fixed order, checks seat capacity and stores the current prices. Booking references use the format `FM-YYYY-XXXXX`. Customers see and cancel their own bookings, and admins can read and cancel any booking.

Cancellation is allowed until 24 hours before the earliest departure. A booking cancelled within 24 hours of booking and at least 7 days before departure gets a full refund. Other cancellations get 50%. Cancelled seats are released.

Admin reports cover sales by day, week, month or year with gross, refunds, cancellations, fees and net totals. A second report lists crew assignments in a date range.

The API returns JSON errors with HTTP status codes 400, 401, 403, 404 and 409. Paged lists use `page` and `size`, with a maximum page size of 100. Seeded data includes Manila and Singapore, flights MA 800 and MA 801, ECONOMY and BUSINESS cabin classes, and add-ons.

## Endpoints

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/auth/register` | Public |
| `POST` | `/api/auth/login` | Public |
| `GET` | `/api/auth/me` | Signed in |
| `GET` | `/api/cities` | Public |
| `GET` | `/api/flights` | Public |
| `GET` | `/api/cabin-classes` | Public |
| `GET` | `/api/additional-items` | Public |
| `GET` | `/api/schedules/search` | Public |
| `GET` | `/api/passengers` | Customer (own), admin (all) |
| `POST` | `/api/passengers` | Customer |
| `GET` | `/api/passengers/{id}` | Owner, admin |
| `PUT` | `/api/passengers/{id}` | Owner (customer) |
| `DELETE` | `/api/passengers/{id}` | Owner (customer) |
| `POST` | `/api/crew` | Admin |
| `GET` | `/api/crew` | Admin |
| `PUT` | `/api/crew/{id}` | Admin |
| `POST` | `/api/schedules` | Admin |
| `GET` | `/api/schedules` | Admin |
| `GET` | `/api/schedules/{id}` | Admin |
| `DELETE` | `/api/schedules/{id}` | Admin |
| `POST` | `/api/schedules/{id}/crew` | Admin |
| `DELETE` | `/api/schedules/{id}/crew/{crewMemberId}` | Admin |
| `POST` | `/api/bookings` | Customer |
| `GET` | `/api/bookings` | Customer (own), admin (all) |
| `GET` | `/api/bookings/{id}` | Owner, admin |
| `POST` | `/api/bookings/{id}/cancel` | Owner, admin |
| `GET` | `/api/reports/sales` | Admin |
| `GET` | `/api/reports/crew-assignments` | Admin |
| `GET` | `/actuator/health` | Public |

Protected endpoints expect `Authorization: Bearer <token>`. Interactive documentation is at `/swagger-ui/index.html` and the OpenAPI document is at `/v3/api-docs`.

## Structure

```
flight-manager/
  api/flight-manager/   # Spring Boot API
  web/flight-manager/   # React, Vite and TypeScript web app
  scripts/              # End-to-end smoke test
  docs/                 # Local planning notes, ignored by Git
```

## Build and run

Requires Java 17, PostgreSQL and Docker for the Testcontainers test.

Create a local PostgreSQL database named `flight_manager` on port `5432`, then set these environment variables:

| Variable | Required | Description |
|---|---|---|
| `DB_PASSWORD` | Yes | Database password |
| `JWT_SECRET` | Yes | JWT signing secret, at least 32 bytes |
| `ADMIN_EMAIL` | Yes | Bootstrap admin email |
| `ADMIN_PASSWORD` | Yes | Bootstrap admin password |
| `DB_URL` | No | Defaults to `jdbc:postgresql://localhost:5432/flight_manager` |
| `DB_USERNAME` | No | Defaults to `postgres` |
| `CORS_ORIGINS` | No | Defaults to `http://localhost:5173` |
| `PORT` | No | Defaults to `8080` |

Run the API from `api/flight-manager/`:

```bash
cd api/flight-manager
./mvnw spring-boot:run
```

On Windows use `.\mvnw.cmd spring-boot:run`.

Run the tests:

```bash
cd api/flight-manager
./mvnw verify
```

Flyway migrations live in `api/flight-manager/src/main/resources/db/migration/`.

The web app requires Node.js 22.22.0 or newer (CI uses Node 26). Run it from `web/flight-manager/`:

```bash
cd web/flight-manager
npm ci
npm run dev
```

Copy `.env.example` to `.env` to change `VITE_API_BASE_URL` (defaults to `http://localhost:8080`). Only `VITE_` values are included in the built app, and they are public. Other scripts are `npm run lint`, `npm run typecheck` and `npm run build`.

## CI

`.github/workflows/ci.yml` runs the API tests with `./mvnw -B verify` in `api/flight-manager/`, and `npm ci`, `npm run lint`, `npm run typecheck` and `npm run build` in `web/flight-manager/`, on pushes and pull requests to `main`.

## Deployment

The API runs on Render from the Docker image built by `api/flight-manager/Dockerfile`, with PostgreSQL on Neon. Flyway applies migrations automatically on startup. Never edit an applied migration. Add a new one instead.

The Docker build uses the `maven:3.9-eclipse-temurin-17` image with `api/flight-manager/docker-maven-settings.xml`, which points Maven Central downloads to Google's Maven Central mirror. The runtime image is `eclipse-temurin:17-jre` and runs as the non-root user `appuser`.

### Neon

1. Create a dedicated Neon project and database for `flight-manager` in Singapore.
2. Copy the connection details and build the JDBC URL with `sslmode=require`: `jdbc:postgresql://<host>/<database>?sslmode=require`.
3. On first startup, check that Flyway created the schema and seed data:
   `SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;`

### Render

Create a Web Service from the GitHub repository with these settings:

| Setting | Value |
|---|---|
| Name | `flight-manager-api` |
| Region | Singapore |
| Root Directory | `api/flight-manager` |
| Runtime | Docker |
| Branch | `main` |
| Auto-Deploy | Yes (on push to `main`) |
| Health Check Path | `/actuator/health` |

Environment variables are entered in Render and never committed:

| Variable | Value |
|---|---|
| `DB_URL` | Neon JDBC URL ending in `?sslmode=require` |
| `DB_USERNAME` | Neon database user |
| `DB_PASSWORD` | Neon database password |
| `JWT_SECRET` | Random secret, at least 32 bytes |
| `ADMIN_EMAIL` | Email for the bootstrap admin account |
| `ADMIN_PASSWORD` | Password for the bootstrap admin account |
| `CORS_ORIGINS` | Allowed web origins, comma-separated |

Render supplies `PORT`, and the app reads it through `server.port=${PORT:8080}`. The admin bootstrap runs on each restart without overwriting an existing password.

### Render Static Site (web app)

The web app runs on Render as a Static Site at https://flight-manager-web.onrender.com:

| Setting | Value |
|---|---|
| Name | `flight-manager-web` |
| Root Directory | `web/flight-manager` |
| Branch | `main` |
| Build Command | `npm ci && npm run build` |
| Publish Directory | `dist` |

Set the `VITE_API_BASE_URL` environment variable to `https://flight-manager-api.onrender.com`, then add a Redirects/Rewrites rule on the site with Source Path `/*`, Destination Path `/index.html` and Action `Rewrite`, so client-side routes work on refresh and deep links. The API's `CORS_ORIGINS` must include the static site origin `https://flight-manager-web.onrender.com` (comma-separated with `http://localhost:5173` for local development); preview origins have to be added separately.

### Smoke test

Run from the repository root. It needs `curl` and `python3` or `python`:

```bash
BASE_URL=https://<your-service>.onrender.com \
ADMIN_EMAIL=<admin email> \
ADMIN_PASSWORD=<admin password> \
./scripts/smoke-test.sh
```

The script waits for cold starts (`HEALTH_TIMEOUT`, default 300 seconds) and then checks the seeded data, registration, login, crew, schedules, search, passenger, booking, cancellation and report endpoints, plus forbidden requests that should return 401, 403, 404 or 409. It exits non-zero on the first failure. Each run creates live data, including smoke users, a crew member, a schedule, a passenger and a cancelled booking.

### Redeploy and rollback

- Redeploy by pushing to `main` or clicking Manual Deploy in Render. Previous deploys can be redeployed from the Deploys list.
- To roll back code, revert the bad commit on `main`, push, and let Render deploy. Flyway migrations are forward only. If a release added a migration, write a new corrective migration instead of editing or deleting an applied one.
- For data recovery, use Neon restore or branch before redeploying older code.
- Rotate `DB_PASSWORD`, `JWT_SECRET` or `ADMIN_PASSWORD` in Render's environment settings. Changing `JWT_SECRET` invalidates existing tokens.
