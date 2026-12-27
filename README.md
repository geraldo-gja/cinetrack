# CineTrack

CineTrack is a personal movie and TV tracker. The first release will let you search for titles, manage a watchlist, and resume a series from the last episode you watched.

## Project status

This repository contains the initial project structure. The application cannot be started yet. The root Compose file reserves the project name and currently defines no services.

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
