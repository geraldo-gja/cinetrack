# CineTrack web client

**My library** shows recent additions and highlights the last episode saved for the series selected by the [CineTrack API](../docs/contracts/openapi.yaml). Select a poster or the highlight to preview the saved title. Search and library edits still go through the API.

Use **Watchlist**, **Continue Watching** and **Watched** to browse the same library by status. Navigation moves to the bottom on narrow screens. Each view has a link you can bookmark, such as [Continue Watching](http://127.0.0.1:4200/#continue-watching). Switching views uses the loaded data. Reload after editing through the API.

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

Check the following on desktop and at 320 CSS pixels wide with a fresh demo.

1. **My library** shows **Demo · Sample data**, four movies and three series. The highlight shows Harry Potter at S1 E3.
2. Use Tab and Enter to visit **Watchlist** (three titles), **Continue Watching** (two) and **Watched** (two). Reload and use Back to check the selected view.
3. Return to **My library** and use the shelf arrows to reach the last title. Open a preview. Escape closes it and returns focus to the same control.
4. Without the optional poster cache, check that each card still shows its title and type. Open **About CineTrack** for TMDB attribution in either mode.

## Source layout

- `src/app/catalog/` validates media fields and poster locations.
- `src/app/library/` reads the mode and library, validates responses and renders saved titles.
- `src/app/progress/` represents season and episode checkpoints.

Manrope is served locally under the [SIL Open Font License](public/manrope-license.txt).
