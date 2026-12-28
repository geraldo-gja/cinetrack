# CineTrack web client

The English home page reads the active mode and saved titles from the [CineTrack API](../docs/contracts/openapi.yaml). It shows the latest additions and series progress. Library edits currently go through the API.

## Local development

Use Node.js 26 LTS with npm. The container build uses Node.js 26.15.1. Start the API and PostgreSQL from the repository root, then run Angular with live reload.

```sh
docker compose up --build --wait api
cd frontend
npm ci
npm start
```

Open [the development server](http://localhost:4200). If the Compose web service is already running on that port, use `npm start -- --port 4201` and open port 4201 instead.

The development proxy forwards `/api/v1/` and `/demo/posters/` to `http://127.0.0.1:8080`. Set `API_ORIGIN` in the shell before starting Angular to change the target, for example `$env:API_ORIGIN = 'http://127.0.0.1:8090'` in PowerShell. Use an origin without a path or trailing slash. Keep credentials on the backend.

For a container-only setup, follow the [Compose instructions](../README.md#start-with-docker-compose). Nginx reads its own API origin at startup. No host Node.js installation is required.

## Verification

Run the following commands in this directory. The tests use simulated HTTP responses and need no running backend.

```sh
npm ci
npm test
npm run build
npm audit
```

The production files are in `dist/cinetrack/browser/`. Commit `package-lock.json` with dependency changes.

In a fresh demo, check for **Demo · Sample data**, four movies and three series. Browse the list and check that Harry Potter shows S1 E3. Without the optional poster cache, text cards take the place of artwork. Open **About CineTrack** for TMDB attribution.

## Source layout

- `src/app/catalog/` validates media fields and poster locations.
- `src/app/library/` reads the mode and library, validates responses and renders saved titles.
- `src/app/progress/` represents season and episode checkpoints.

Manrope is served locally under the [SIL Open Font License](public/manrope-license.txt).
