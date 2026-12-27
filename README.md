# CineTrack

CineTrack is a personal movie and TV tracker. The first release will let you search for titles, manage a watchlist, and resume a series from the last episode you watched.

## Project status

The Spring Boot API starts locally and exposes a health check. Catalog search, persistence, and the web client are still in development. The root Compose file reserves the project name and currently defines no services.

See the [system architecture](docs/architecture/README.md) and [data model and API contracts](docs/contracts/README.md) for the v0.1.0 design. The [OpenAPI file](docs/contracts/openapi.yaml) contains example requests and responses for the planned endpoints.

## Run the API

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

The default demo will use independent sample data and require no credentials. Real catalog searches will use TMDB through the backend. Each mode will have separate storage.

Keep local values in an untracked `.env` file. Only the backend should receive the TMDB read token. Never include it in frontend configuration, logs, or commits.

To validate the Compose file from the repository root, run `docker compose config --quiet`. This checks the configuration without starting containers.
