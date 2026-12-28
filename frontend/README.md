# CineTrack web client

**My library** shows recent additions and highlights the last episode saved for the series selected by the [CineTrack API](../docs/contracts/openapi.yaml). Select a poster or the highlight to preview the saved title.

Search from any library view. Compare the type and year, then open a title to read its synopsis, genres and runtime when available. Choose **Save to Watchlist** on a result or in its details. **In library** means the title is already saved in one of your lists. The search term and page stay in the URL so you can reload or use Back.

Use **Watchlist**, **Continue Watching** and **Watched** to browse the same library by status. Navigation moves to the bottom on narrow screens. Each view has a link you can bookmark, such as [Continue Watching](http://127.0.0.1:4200/#continue-watching). Switching views uses the loaded data. Reload after editing through the API.

Select **Edit Progress** on the home highlight or open any saved series. Enter the season and episode you finished. Saving moves the series to **Continue Watching**. You can correct an earlier episode at any time. The most recently updated active series appears on the home page.

Open a saved title to move it between lists. **Undo** restores the previous list and keeps the recorded episode. It remains available until the next successful edit or page reload. **Remove from library** asks for confirmation because it also deletes the episode. You can find the title in search and save it again with a fresh start.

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
5. Search for **e**. Open **Avengers: Doomsday** with Enter and return with Escape. Save it from the results. **Eshref Tek** should still offer **Save to Watchlist**. Save the series from its details and check that both entries survive a reload. Watchlist now has five titles.
6. Follow **Next page** and use Back. Try an unmatched title and then a valid one. If the catalog is unavailable, restore the connection and use **Try again**.
7. Open **Edit Progress** from the home highlight. **Episode** has focus. Change the number, use Tab, then Escape. Focus returns to the original button and the episode is unchanged.
8. Open **Dexter: Resurrection** in **Continue Watching**. Save S2 E7 and correct it to S2 E5. Reload **My library**. Confirm Dexter is highlighted at S2 E5. Mark it watched, check that Harry Potter takes its place, then undo and verify S2 E5.
9. In a disposable demo, mark Dexter watched again and remove Harry Potter. Search should remain visible without an active series. Save Harry Potter again and confirm that it has no recorded episode.

## Source layout

- `src/app/catalog/` handles search, pagination, details and save controls, and validates catalog responses and poster locations.
- `src/app/library/` reads the mode and library, saves titles, validates responses and renders saved titles.
- `src/app/progress/` validates season and episode numbers and renders the native progress dialog.

Manrope is served locally under the [SIL Open Font License](public/manrope-license.txt).
