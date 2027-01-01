# flight-manager

[Live app](https://flight-manager-web.onrender.com) · [API](https://flight-manager-api.onrender.com) · [Swagger docs](https://flight-manager-api.onrender.com/swagger-ui/index.html)

A flight booking app with a Spring Boot API and a React web front end. Customers
search schedules, save passengers, book multi-leg trips with add-ons and cancel
bookings under a refund policy. Admins manage crew and schedules, view bookings
and run sales and crew reports.

The API uses Java 17, Spring Boot 4.2.1, PostgreSQL and Flyway. The web app uses
React 19, Vite, TypeScript, TanStack Query and React Router. Both run on Render.

## Features

Customers register and sign in with email and password. JWT bearer tokens
identify the session, and the first admin account is created on startup from
`ADMIN_EMAIL` and `ADMIN_PASSWORD`.

Search filters schedules by origin, optional destination and date. Results show
city-local departure and arrival times, duration, fares and seats left. Customers
add legs to a trip, see layover warnings and book with saved passengers and
optional add-ons.

A booking can hold several legs. Creating one locks fares in a fixed order,
checks seat capacity and stores the current fare and add-on prices. Booking
references use the format `FM-YYYY-XXXXX`.

Cancellation closes 24 hours before the earliest departure. A booking cancelled
within 24 hours of booking and at least 7 days before departure gets a full
refund. Other cancellations get 50%. Cancelled seats return to inventory.

Admins manage crew members and flight schedules, including fares and crew
assignments. Crew members cannot be assigned to overlapping schedules, and a
schedule with bookings cannot be deleted. Reports show sales by day, week, month
or year and crew assignments in a date range.

Customers manage their own passengers. A passenger cannot be deleted while a
booking references them. Admins can read every passenger and booking and can
cancel any booking.

Paged endpoints use `page` and `size`, with a maximum page size of 100. Errors
are JSON with HTTP status codes 400, 401, 403, 404 and 409. Seed data includes
Manila and Singapore, flights MA 800 and MA 801, ECONOMY and BUSINESS cabin
classes and three add-ons.

## Structure

```
flight-manager/
  api/flight-manager/   # Spring Boot API
  web/flight-manager/   # React, Vite and TypeScript web app
```

Swagger UI is at `/swagger-ui/index.html` and the OpenAPI document is at
`/v3/api-docs`. Protected endpoints expect `Authorization: Bearer <token>`.

## Build and run

Requires Java 17, PostgreSQL and Docker for the API tests. Create a database on
`localhost:5432` and set the required environment variables:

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
./mvnw spring-boot:run
```

On Windows use `.\mvnw.cmd`. Tests use Testcontainers and run with:

```bash
./mvnw verify
```

Run the web app from `web/flight-manager/`. It requires Node.js 22.22.0 or newer.

```bash
npm ci
npm run dev
```

The API URL defaults to `http://localhost:8080`. Copy `.env.example` to `.env` to
change `VITE_API_BASE_URL`. Only `VITE_` values are exposed in the built app.
Other scripts are `npm run lint`, `npm run typecheck` and `npm run build`.

## CI and deployment

GitHub Actions runs the API tests and the web lint, typecheck and build on pushes
and pull requests to `main`.

The live API runs on Render as a Docker web service with a Neon PostgreSQL
database. The web app is a static site on Render. Flyway applies migrations when
the API starts, so applied migrations should not be edited. Add a new migration
instead. Render supplies `PORT`, and `CORS_ORIGINS` lists the allowed web origins.
