# CineTrack

CineTrack is a personal movie and TV tracker. Search for movies and series, check their details and save titles to your Watchlist.

## Project status

The Angular client lets you manage your library and record the last episode you watched. Choose **Save to Watchlist** from search results or title details. Open a saved title to move it between lists, edit series progress or remove it. The demo library is separate from the personal library backed by TMDB. The Spring Boot API stores changes in PostgreSQL using Spring Data JPA and Hibernate. Flyway creates the schema.

See the [system architecture](docs/architecture/README.md) and [data model and API contracts](docs/contracts/README.md) for the v0.1.0 design. The [OpenAPI file](docs/contracts/openapi.yaml) includes examples for all nine operations. Eight are available in both configured modes.

## Start with Docker Compose

Use Docker with Linux containers and a recent Compose plugin. The first build needs internet access to download images, Gradle and dependencies. No host JDK, Angular, API keys or `.env` file are required. For local artwork, optionally run `pwsh -File ./infra/prepare-demo-posters.ps1` from the repository root before starting Compose. Then run

```sh
docker compose up --build --wait
docker compose ps
curl -i http://127.0.0.1:8080/actuator/health
```

Open [My library](http://127.0.0.1:4200). A fresh demo shows four movies and three series. Search for **Eshref Tek**, open its details and save it. The result changes to **In library** and the series appears in **Watchlist**. Titles appear in place of missing artwork. Reload the page after editing the library directly through the API.

Open **Eshref Tek** in **Watchlist** and choose **Edit Progress**. Save season 1, episode 5, then correct it to episode 3. Reload **My library** to see the last watched episode. Select the title, choose **Mark as watched** and use **Undo** to return it to **Continue Watching** with the same episode.

All three services should be healthy. The API returns HTTP 200 with `{"status":"UP"}` and includes database health in the overall status. On Windows, use `curl.exe` or send a GET request to the same URL in Postman. The web client and API listen on loopback. PostgreSQL stays inside the Compose network.

For backend work or [local Angular development and tests](frontend/README.md), start just the API and database with `docker compose up --build --wait api`.

### Demo · Sample data

The demo uses a fixed selection from TMDB's weekly [movies](https://developer.themoviedb.org/reference/trending-movies) and [TV series](https://developer.themoviedb.org/reference/trending-tv) lists on December 28, 2026. Viewing history is simulated. The catalog does not change with the rankings.

| Rank | Movie | Series |
| --- | --- | --- |
| 1 | Avengers: Doomsday | Harry Potter |
| 2 | Dune: Part Three | Dexter: Resurrection |
| 3 | The Further Mis-Adventures of Cliff Booth | Eshref Tek |
| 4 | The Odyssey | 12 12 12 |
| 5 | Ray Gunn | Tantara |

A fresh demo starts with three items on the Watchlist, two in Continue Watching and two in Watched. The highlight is *Harry Potter*, season 1, episode 3. Deleting a library entry leaves the title searchable. An empty library stays empty after a restart.

**Optional poster cache.** The [preparation script](infra/prepare-demo-posters.ps1) uses PowerShell 7.3 or later and the [ten public image references](infra/demo-posters.csv). It needs internet access only during preparation. It validates all ten downloads before replacing local JPEGs in `.cinetrack-cache/demo/posters/`. No TMDB key is required. The demo API only reads local images and removes expired files at startup and hourly after 179 days. Missing artwork produces a null `posterUrl`. To refresh, repeat the command and run `docker compose restart api`. Keep this directory reserved for demo cache files. Clear it manually before prolonged offline storage. Do not redistribute artwork without permission. See [TMDB attribution](#tmdb-attribution).

Open these links while Compose is running.

1. [Check the mode](http://127.0.0.1:8080/api/v1/config). Expect `{"mode":"DEMO","catalog":"CONFIGURED"}`.
2. [Search for Eshref Tek](http://127.0.0.1:8080/api/v1/catalog/search?q=Eshref). Try [a paginated search](http://127.0.0.1:8080/api/v1/catalog/search?q=e&page=1) and follow `hasNext` by incrementing `page`.
3. [Read the series details](http://127.0.0.1:8080/api/v1/catalog/DEMO/SERIES/42). After saving the series, repeat the search to see its `libraryItemId`. Demo IDs are local. The movie with ID 42 has its own membership.
4. [Read the library](http://127.0.0.1:8080/api/v1/library). With artwork installed, local paths such as [the featured poster](http://127.0.0.1:8080/demo/posters/series-47.jpg) resolve against the API origin.

### Use the library API

Send request bodies as `application/json`. Use the saved item's UUID for `{itemId}`.

| Method and path under `/api/v1` | Request and result |
| --- | --- |
| `GET /library` | Read saved titles and the ID of the most recently updated series in progress. |
| `POST /library` | Send a key such as `{"source":"DEMO","mediaType":"SERIES","externalId":"42"}`. A new item returns 201. An existing item returns 200 with its state and progress unchanged. |
| `PATCH /library/{itemId}` | Send `{"status":"WATCHED"}` or the previous status to undo a move. Moving to `IN_PROGRESS` requires a saved episode. |
| `PUT /library/{itemId}/progress` | Send `{"season":1,"episode":3}` to record or correct a series checkpoint and move it to Continue Watching. |
| `DELETE /library/{itemId}` | Remove the item and its checkpoint. Success returns 204. |

### Search TMDB in real mode

Stop the demo with `docker compose down` before using its port for real mode. Obtain a personal [API Read Access Token](https://developer.themoviedb.org/docs/authentication-application) from TMDB. From the repository root in PowerShell 7, run the following commands. The prompt hides the token and keeps it out of command history.

```powershell
$env:CINETRACK_MODE = 'real'
$token = Read-Host 'TMDB read access token' -AsSecureString
try {
    $env:TMDB_READ_ACCESS_TOKEN = ConvertFrom-SecureString $token -AsPlainText
    docker compose -f compose.yaml -f compose.tmdb.yaml up --build --wait
} finally {
    Remove-Item Env:TMDB_READ_ACCESS_TOKEN -ErrorAction SilentlyContinue
    $token.Dispose()
}
```

The override mounts a secret for the API only. The backend sends it in the Authorization header. The browser receives a public HTTPS poster URL. Keep Docker access private. To stop this instance, run `docker compose -f compose.yaml -f compose.tmdb.yaml down` in the same shell, then `Remove-Item Env:CINETRACK_MODE` to restore the default.

1. [Check configuration](http://127.0.0.1:8080/api/v1/config). Expect `REAL` and `CONFIGURED`. This checks local settings only.
2. [Search for Fargo](http://127.0.0.1:8080/api/v1/catalog/search?q=Fargo&page=1). Check the type and year. The API keeps TMDB rank, excludes people and signals another page with `hasNext` even if filtering leaves no hits. TMDB serves up to 500 pages.
3. [Read the series details](http://127.0.0.1:8080/api/v1/catalog/TMDB/SERIES/60622). Details and new saves request English genres and runtime when available. Search uses one upstream request per page. The API uses the longest reported typical episode duration for series.

Without the override, `CINETRACK_MODE=real` starts the library without TMDB. Catalog queries and new saves return 503 (`CATALOG_UNCONFIGURED`). Existing items remain readable and editable. A key from the other mode returns 409. The API never substitutes demo results for a real lookup. Respect `Retry-After` on 429. Retry timeouts (504) or service outages (503) later.

### Saved metadata

Opening details for a saved title refreshes its TMDB metadata on success. A failed request leaves the previous snapshot and your progress intact. Searches and local library reads never renew the cache.

At startup and hourly while running, the real API clears metadata at least 179 days old, including poster URLs. It works without a token. A placeholder such as `Series #60622` keeps the entry recognizable by ID until the next successful detail request. Status, date added and episode progress stay in your library. If you leave the server off for months, no cleanup can run while it is stopped. Clear cached data before prolonged storage and account for backups separately.

### TMDB attribution

This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.

For any screen using TMDB data or artwork, provide an **About** or **Credits** section with the notice above and an [approved TMDB logo](https://www.themoviedb.org/about/logos-attribution), smaller than the CineTrack brand. Preserve its proportions and approved colors. Link to [TMDB](https://www.themoviedb.org/). Check the [attribution guide](https://developer.themoviedb.org/docs/faq) and [API terms](https://www.themoviedb.org/api-terms-of-use) before release. This setup targets personal, non-commercial use. Review licensing before sharing cached material, changing the intended use or adding AI features. The terms limit caching to six months. Purge TMDB content if the license ends.

### Verify the database

The API connects as the non-superuser role `cinetrack`. On startup, Flyway applies [the initial migration](backend/src/main/resources/db/migration/V1__create_library.sql), which creates `media` and `library_items`. Add subsequent changes in new numbered migrations. Keep previously applied scripts unchanged.

For the default demo database, inspect the migration history and the API connection from the repository root.

```sh
docker compose exec db psql -U cinetrack -d cinetrack_demo -c "SELECT version, description, success, installed_on FROM flyway_schema_history ORDER BY installed_rank"
docker compose exec db psql -U cinetrack -d cinetrack_demo -c "SELECT usename, application_name FROM pg_stat_activity WHERE datname = current_database() AND client_addr IS NOT NULL"
```

Expect V1 through V4 once each, plus a PostgreSQL JDBC connection. Real mode runs V1 and V3 only. [V2](backend/src/main/resources/db/demo/V2__seed_demo_catalog.sql) seeds demo items. [V3](backend/src/main/resources/db/migration/V3__track_tmdb_cache_age.sql) tracks real metadata age. [V4](backend/src/main/resources/db/demo/V4__replace_demo_titles.sql) replaces the original demo titles without resetting library entries, progress or removals. The old sixth movie slot becomes the fifth series. Flyway 13.15.0 reports that it has verified PostgreSQL through version 18. The integration check below also exercises PostgreSQL 19.0, the version pinned in this project.

Run `pwsh -File ./infra/verify-compose.ps1` with PowerShell 7.3 or later to verify persistence. In an isolated project, the script checks the Angular entry point, searches for a series through the web proxy, saves it and corrects episode 5 to episode 3. It recreates the containers, checks the migration history and highlight, and repeats the save. It then empties the library and recreates the containers again to verify that the examples stay deleted. It removes its own test volumes on exit.

### Configuration and shutdown

Copy `.env.example` to an untracked `.env` only if you need to change defaults.

| Variable | Default | Purpose |
| --- | --- | --- |
| `API_PORT` | `8080` | Host port on 127.0.0.1. Change it if another application uses 8080. |
| `WEB_PORT` | `4200` | Host port for the Angular client on 127.0.0.1. |
| `API_ORIGIN` | `http://api:8080` | API origin reachable from the web container, without a path or trailing slash. Changing the host port does not affect this address. |
| `CINETRACK_MODE` | `demo` | Select `demo` or `real`. Each uses its own database, data volume and credential volume. Only demo starts with sample data. |

Use `docker compose down` before changing the mode, then run `docker compose up --build --wait` again. Returning to the previous mode restores its library. Keep the default project names (`cinetrack-demo` and `cinetrack-real`) or use a distinct project name per mode. Never use `down --volumes` to switch modes. It removes stored data and credentials.

The database image generates a random bootstrap password and creates a separate application password on first initialization. Spring reads the application password from a read-only volume. Keep the two volumes together when moving or restoring a local instance. For local administration, use `docker compose exec db psql -U postgres -d cinetrack_demo` inside the database container. Use `cinetrack_real` in real mode.

## Continuous integration

The [CI workflow](.github/workflows/ci.yml) runs **Backend** and **Frontend** independently on pushes to `developer` and pull requests from this repository's `developer` to `main`. Open the run in GitHub Actions or the pull request's **Checks** tab to inspect each job.

To reproduce the checks, start each block at the repository root. You need JDK 25 and Node.js 26.15.1 with the bundled npm. Neither job needs Docker, a database, a running API or external API keys.

```sh
cd backend
./gradlew --no-daemon clean build
```

In PowerShell, use `.\gradlew.bat --no-daemon clean build`. This runs the fast tests. The [PostgreSQL integration suite](#run-the-backend-tests) is separate.

```sh
cd frontend
npm ci --ignore-scripts --no-fund --no-audit
npm test
npm run build
```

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

## Run the backend tests

The default `standalone` profile exposes the health check without a database. The library uses the `postgres` profile selected by Compose. From `backend/`, run the fast tests and the separate PostgreSQL suite with JDK 25 and Docker running.

```powershell
.\gradlew.bat clean build integrationTest
```

On macOS or Linux, run `./gradlew clean build integrationTest`. The `build` task alone runs without Docker. The `integrationTest` task uses Testcontainers to start disposable PostgreSQL databases, runs Flyway and sends HTTP requests to local servers on random ports. It covers concurrent saves, corrections, invalid requests, transaction rollback, removal, catalog failures, restart and mode isolation. The first run may download container images. No external API credentials are required.

The fast suite uses a local HTTP server to simulate TMDB responses and failures. To verify the live integration separately, run `./infra/verify-tmdb.ps1 -Token (Read-Host 'TMDB read access token' -AsSecureString)` in PowerShell 7.3 or later. This optional check makes real requests through CineTrack, relies on current catalog entries and removes its disposable Compose project and volumes on exit.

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

Keep TMDB credentials out of frontend configuration, logs, images and commits. The default Compose file runs without the TMDB secret.

To validate the Compose file from the repository root, run `docker compose config --quiet`. This checks the configuration without starting containers.
