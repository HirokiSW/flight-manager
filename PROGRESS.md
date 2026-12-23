# flight-manager — PROGRESS.md

## Current state
Last session done: none (Session 1 in progress / PARTIAL)
How to run: `cd api && ./mvnw spring-boot:run` (sets `PORT` default 8080)
Required env vars: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ORIGINS` (never committed)
Database: local PostgreSQL, database `flight_manager`, port 5432 (you create it; credentials are yours)

## Session 1: Initialization and CI (PARTIAL)
Date: 2026-12-24
Built: `api/` project (Spring Boot 4.2.0, Java 17, Maven), `web/` (Vite + react-ts scaffolded; react-router, @tanstack/react-query, react-hook-form installed)
  - `api/pom.xml` — web, data-jpa, validation, security, oauth2-resource-server (JWT), flyway, postgresql,
    springdoc-openapi, jjwt, test starters + Testcontainers (PostgreSQL)
  - `api/src/main/java/com/hiroki/flight_manager/FlightManagerApplication.java`
  - `api/src/main/resources/application.properties` (reads DB_URL/DB_USERNAME/DB_PASSWORD/JWT_SECRET/CORS_ORIGINS/PORT from env)
  - `api/src/test/.../TestcontainersConfiguration.java` + `FlightManagerApplicationTests.java` (contextLoads via Testcontainers PostgreSQL)
  - `api/mvnw`, `api/mvnw.cmd`, `api/.mvn/wrapper` (Maven 3.10.2 wrapper; `mvn` not on PATH)
  - `.gitignore`, `README.md`, `.github/workflows/ci.yml` (runs `./mvnw -B verify` in `api/` on push/PR to main)
Endpoints: none yet (Session 3 adds auth)
Migrations: none yet (Session 2 adds V1/V2)
Decisions / deviations:
  - JDK 23 is installed (plan targets Java 17); Boot 4.2.0 parent targets Java 17 and compiles/runs on JDK 23.
  - Spring Initializr used to generate `api/` (Boot 4.2.0 available; default 4.2.1, 4.2.0 accepted).
  - No GitHub repo yet; first commit is local only.
Tests: context test added (`contextLoads`), not yet run (needs Docker for Testcontainers + your PostgreSQL for local run)
Open issues / next session needs:
  - You create local PostgreSQL database `flight_manager` and set env vars (DB_URL/DB_USERNAME/DB_PASSWORD/JWT_SECRET/CORS_ORIGINS).
  - Start Docker Desktop so the Testcontainers context test can run.
  - Run `./mvnw verify` in `api/` against local PostgreSQL; confirm context test passes.
  - Then mark Session 1 DONE and proceed to Session 2 (schema + seed).
