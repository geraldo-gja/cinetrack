# CineTrack

CineTrack is a personal movie and TV tracker. The first release will let you search for titles, manage a watchlist, and resume a series from the last episode you watched.

## Project status

The Spring Boot API starts locally and exposes a health check. Catalog search, persistence, and the web client are still in development. The root Compose file reserves the project name and currently defines no services.

## Run the API

Set `JAVA_HOME` to a JDK 21 installation. The included Maven Wrapper downloads Maven and dependencies on the first run. No database, Docker service, or API credentials are required.

From the repository root, build, test, and start the API in PowerShell.

```powershell
cd backend
.\mvnw.cmd clean verify
java -jar target/cinetrack-0.1.0-SNAPSHOT.jar
```

On macOS or Linux, use `./mvnw clean verify` for the build. Open [the health endpoint](http://127.0.0.1:8080/actuator/health) and expect HTTP 200 with `{"status":"UP"}`. Press Ctrl+C to stop the server.

The API listens on `127.0.0.1:8080` by default. Set `SERVER_PORT` before starting the JAR to use another port. Keep `SERVER_ADDRESS` on loopback for local use because this version has no authentication.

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
