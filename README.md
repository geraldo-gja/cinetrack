# CineTrack

CineTrack is a personal movie and TV tracker. The first release will let you search for titles, manage a watchlist, and resume a series from the last episode you watched.

## Project status

Docker Compose starts the Spring Boot API and PostgreSQL. Flyway creates the schema. Spring Data JPA and Hibernate validate it and persist the library and episode progress. The demo catalog, TMDB adapter and Angular client are still in development.

See the [system architecture](docs/architecture/README.md) and [data model and API contracts](docs/contracts/README.md) for the v0.1.0 design. The [OpenAPI file](docs/contracts/openapi.yaml) includes examples for all nine operations. The five library operations below are implemented.

## Start with Docker Compose

Use Docker with Linux containers and a recent Compose plugin. The first build needs internet access to download images, Gradle and dependencies. No host JDK, Angular, API keys or `.env` file are required. From the repository root, run

```sh
docker compose up --build --wait
docker compose ps
curl -i http://127.0.0.1:8080/actuator/health
```

Both services should be healthy. The API returns HTTP 200 with `{"status":"UP"}` and includes database health in the overall status. On Windows, use `curl.exe` or send a GET request to the same URL in Postman. Only the API is published, on loopback. PostgreSQL is reachable inside the Compose project.

### Use the library API

Start with `GET http://127.0.0.1:8080/api/v1/library`. A fresh database returns `{"items":[],"featuredItemId":null}`. Send request bodies as `application/json`. Use the saved item's UUID for `{itemId}`.

| Method and path under `/api/v1` | Request and result |
| --- | --- |
| `GET /library` | Read saved titles and the ID of the most recently updated series in progress. |
| `POST /library` | Send a key such as `{"source":"DEMO","mediaType":"SERIES","externalId":"42"}`. A new item returns 201. An existing item returns 200 with its state and progress unchanged. |
| `PATCH /library/{itemId}` | Send `{"status":"WATCHED"}` or the previous status to undo a move. Moving to `IN_PROGRESS` requires a saved episode. |
| `PUT /library/{itemId}/progress` | Send `{"season":1,"episode":3}` to record or correct a series checkpoint and move it to Continue Watching. |
| `DELETE /library/{itemId}` | Remove the item and its checkpoint. Success returns 204. |

**Current limitation.** A new save needs title details from the active catalog. Until the adapters are available, a new key returns 503 (`CATALOG_UNAVAILABLE` in demo, `CATALOG_UNCONFIGURED` in real mode). Existing items remain readable and editable. The integration tests supply a controlled catalog for new saves. This catalog is excluded from the application JAR.

### Verify the database

The API connects as the non-superuser role `cinetrack`. On startup, Flyway applies [the initial migration](backend/src/main/resources/db/migration/V1__create_library.sql), which creates `media` and `library_items`. Add subsequent changes in new numbered migrations. Keep previously applied scripts unchanged.

For the default demo database, inspect the migration history and the API connection from the repository root.

```sh
docker compose exec db psql -U cinetrack -d cinetrack_demo -c "SELECT version, description, success, installed_on FROM flyway_schema_history ORDER BY installed_rank"
docker compose exec db psql -U cinetrack -d cinetrack_demo -c "SELECT usename, application_name FROM pg_stat_activity WHERE datname = current_database() AND client_addr IS NOT NULL"
```

Expect one successful migration at version 1 and a PostgreSQL JDBC connection. Flyway 13.15.0 reports that it has verified PostgreSQL through version 18. The integration check below also exercises PostgreSQL 19.0, the version pinned in this project.

Run `pwsh -File ./infra/verify-compose.ps1` with PowerShell 7.3 or later to verify persistence. In an isolated project, the script inserts a test series using SQL, records episode 5 and corrects it to episode 3 over HTTP. It recreates both containers, checks the migration history, reads the highlight and saves the same title again to confirm the checkpoint survived. It removes its own test volumes on exit.

### Configuration and shutdown

Copy `.env.example` to an untracked `.env` only if you need to change defaults.

| Variable | Default | Purpose |
| --- | --- | --- |
| `API_PORT` | `8080` | Host port on 127.0.0.1. Change it if another application uses 8080. |
| `CINETRACK_MODE` | `demo` | Select `demo` or `real`. Each uses its own database, data volume and credential volume. Both begin empty at this stage. |

Use `docker compose down` before changing the mode, then run `docker compose up --build --wait` again. Returning to the previous mode restores its library. Keep the default project names (`cinetrack-demo` and `cinetrack-real`) or use a distinct project name per mode. Never use `down --volumes` to switch modes. It removes stored data and credentials.

The database image generates a random bootstrap password and creates a separate application password on first initialization. Spring reads the application password from a read-only volume. Keep the two volumes together when moving or restoring a local instance. For local administration, use `docker compose exec db psql -U postgres -d cinetrack_demo` inside the database container. Use `cinetrack_real` in real mode.

## Run the standalone health check

Install an up-to-date JDK 25. If Gradle cannot find it, set `JAVA_HOME` to its installation directory. The Gradle Wrapper downloads the pinned Gradle distribution and resolves dependencies on the first run. No database, Docker service, or API credentials are required.

From the repository root, build, test, and start the API in PowerShell.

```powershell
cd backend
.\gradlew.bat clean build
.\gradlew.bat bootRun
```

On macOS or Linux, run `./gradlew clean build` and `./gradlew bootRun` from `backend/`. To run the packaged application directly, use `java -jar build/libs/cinetrack-0.1.0-SNAPSHOT.jar` with Java 25.

Open [the health endpoint](http://127.0.0.1:8080/actuator/health) and expect HTTP 200 with `{"status":"UP"}`. Press Ctrl+C to stop the server.

The API listens on `127.0.0.1:8080` by default. Set `SERVER_PORT` before starting the JAR to use another port. Keep `SERVER_ADDRESS` on loopback for local use because this version has no authentication.

## Run the library tests

The default `standalone` profile exposes the health check without a database. The library uses the `postgres` profile selected by Compose. From `backend/`, run the fast tests and the separate PostgreSQL suite with JDK 25 and Docker running.

```powershell
.\gradlew.bat clean build integrationTest
```

On macOS or Linux, run `./gradlew clean build integrationTest`. The `build` task alone runs without Docker. The `integrationTest` task uses Testcontainers to start disposable PostgreSQL databases, runs Flyway and sends HTTP requests to local servers on random ports. It covers concurrent saves, corrections, invalid requests, transaction rollback, removal, catalog failures, restart and mode isolation. The first run may download container images. No external API credentials are required.

## Backend dependencies

The Java application uses Gradle's Kotlin DSL. When changing dependencies in `backend/build.gradle.kts`, run `./gradlew build --write-locks` (or `.\gradlew.bat build --write-locks` on Windows) from `backend/`. Review and commit the updated `gradle.lockfile` with the build changes.

## Repository layout

| Path | Purpose |
| --- | --- |
| `backend/` | Java and Spring Boot REST API for catalog search, library management, and episode progress |
| `frontend/` | Responsive Angular client built with TypeScript and SCSS |
| `docs/` | Architecture, setup, and testing documentation |
| `infra/` | Supporting infrastructure configuration |
| `.github/` | GitHub Actions workflows and repository templates |
| `compose.yaml` | Docker Compose entry point for the API, PostgreSQL, and web client |
| `.env.example` | Template for local configuration with no credentials |

## Local configuration

The TMDB token placeholder is reserved for the future backend catalog adapter. Leave it empty. Never include credentials in frontend configuration, logs or commits.

To validate the Compose file from the repository root, run `docker compose config --quiet`. This checks the configuration without starting containers.
