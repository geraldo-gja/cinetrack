# CineTrack

Keep a watchlist of movies and series and pick up where you left off. CineTrack shows the last episode you watched on your library home page. You can correct an episode or undo a move between lists.

[Run the demo](#start-with-docker-compose) · [Try the walkthrough](#track-a-series) · [See validation results](docs/validation/v0.1.0.md) · [Development guide](docs/development.md)

![Desktop library with seven saved titles and Harry Potter highlighted at season 1, episode 3](docs/screenshots/library.png)

## Start with Docker Compose

Install Git and Docker with Linux containers and a recent Compose plugin. The first build needs internet access to download images and dependencies. The demo needs no API token, local Java or Node.js installation, or configuration file.

```sh
git clone https://github.com/geraldo-gja/cinetrack.git
cd cinetrack
docker compose up --build --wait
docker compose ps
```

Open [My library](http://127.0.0.1:4200). On first launch, **Demo · Sample data** shows four movies and three series. All three containers should be healthy. The [API health check](http://127.0.0.1:8080/actuator/health) should return `{"status":"UP"}`. If ports 4200 or 8080 are busy, [change the host ports](docs/development.md#configuration-and-shutdown).

Stop with `docker compose down`. Start again with `docker compose up --wait` to resume with your saved library. **Avoid `--volumes`** because it deletes the database and its credentials.

## Track a series

1. Search for **Eshref Tek**, open the series details and select **Save to Watchlist**. The result now shows **In library**.
2. Open the series in **Watchlist**. Choose **Edit Progress** and save season 1, episode 5. Return to **My library**, correct the episode to 3 and reload. The highlight should read **S1 E3**.
3. Open the highlighted series, choose **Mark as watched** and select **Undo**. Check **Continue Watching** to see the series back at the same episode.

| Search | Details | Correct an episode | Continue Watching |
| --- | --- | --- | --- |
| ![Search result for Eshref Tek](docs/screenshots/search.png) | ![Series synopsis and Save to Watchlist button](docs/screenshots/details.png) | ![Edit Progress with season 1 and episode 3](docs/screenshots/progress.png) | ![Eshref Tek back in Continue Watching at S1 E3](docs/screenshots/continue-watching.png) |

These screenshots use posters from [TMDB](#tmdb-attribution). To see the same artwork, [prepare the optional poster cache](#demo-sample-data) before starting Compose. Without it, the demo displays title cards.

## Choose a catalog

| | Demo (default) | Real |
| --- | --- | --- |
| Catalog | Ten fixed titles available offline after setup | Live TMDB search and details |
| First launch | Seven saved titles with simulated viewing history | Empty personal library |
| Credentials | None | [Configure a TMDB read access token](docs/development.md#search-tmdb-in-real-mode) for search, details and new saves |

Each mode has its own persistent database. Switching modes preserves both libraries. Only the API receives the token. Without it, real mode still lets you edit saved items. Catalog requests return HTTP 503 and never fall back to sample data.

## Demo sample data

The demo uses a fixed selection from TMDB's weekly [movies](https://developer.themoviedb.org/reference/trending-movies) and [TV series](https://developer.themoviedb.org/reference/trending-tv) lists on December 28, 2026. Viewing history is simulated. The catalog does not change with the rankings.

| Rank | Movie | Series |
| --- | --- | --- |
| 1 | Avengers: Doomsday | Harry Potter |
| 2 | Dune: Part Three | Dexter: Resurrection |
| 3 | The Further Mis-Adventures of Cliff Booth | Eshref Tek |
| 4 | The Odyssey | 12 12 12 |
| 5 | Ray Gunn | Tantara |

A fresh demo starts with three items on the Watchlist, two in Continue Watching and two in Watched. The highlight is *Harry Potter*, season 1, episode 3. Deleting a library entry leaves the title searchable. An empty library stays empty after a restart.

**Optional poster cache.** The [preparation script](infra/prepare-demo-posters.ps1) uses PowerShell 7.3 or later and the [ten public image references](infra/demo-posters.csv). It needs internet access only during preparation. It validates all ten downloads before replacing local JPEGs in `.cinetrack-cache/demo/posters/`. No TMDB key is required. The demo API only reads local images and removes expired files at startup and hourly after 179 days. Missing artwork produces a null `posterUrl`. To prepare or refresh the cache, run `pwsh -File ./infra/prepare-demo-posters.ps1` from the repository root and, if already running, restart the API with `docker compose restart api`. Keep this directory reserved for demo cache files. Clear it manually before prolonged offline storage. Do not redistribute artwork without permission. See [TMDB attribution](#tmdb-attribution).

## Architecture

Nginx serves the Angular 22 client and forwards API requests to Spring Boot 4 on Java 25. Spring Data JPA and Hibernate store library entries and episode progress in PostgreSQL 19. Flyway manages the schema and seeds only the demo. The web client and API bind to loopback. PostgreSQL stays inside the Compose network.

See the [architecture](docs/architecture/README.md), [data model](docs/contracts/README.md), [OpenAPI examples](docs/contracts/openapi.yaml) and [library API walkthrough](docs/development.md#use-the-library-api). The recommendation operation in the contract is planned for a later release.

## Tests and validation

The [v0.1.0 validation report](docs/validation/v0.1.0.md) records 14 fast backend tests, 16 PostgreSQL integration tests and 20 frontend tests passing.

- **Real local services** — Chrome exercised the built Angular client, Spring Boot API and PostgreSQL in Docker. Library changes survived container recreation.
- **Simulated data and failures** — A local HTTP server simulated TMDB responses. Real mode ran without a token to verify the unavailable catalog. Synthetic saved items exercised edits during the outage.
- **Unverified** — Live TMDB search, details, saves and remote posters require a token. Mobile checks used Chrome touch emulation. Physical phones and other browser engines remain untested.

Run `pwsh -File ./infra/verify-compose.ps1` with PowerShell 7.3 or later to repeat the isolated persistence check. See the [CI commands](docs/development.md#continuous-integration) and [integration and optional live tests](docs/development.md#run-the-backend-tests).

## Limitations and roadmap

CineTrack is a single-user local application without authentication. Keep it on loopback. Progress records the last episode you enter manually. CineTrack does not play video or calculate the next episode.

- **M2** — Regional streaming links, broader regression coverage and Help Me Choose with local demo filters. Optional AI in real mode depends on a separately authorized data source.
- **M3** — Historical catalog imports and scheduled updates, subject to data storage permissions.
- **M4** — Mobile app.

## TMDB attribution

<a href="https://www.themoviedb.org/"><img src="frontend/public/tmdb.svg" width="100" alt="TMDB"></a>

This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.

See [attribution and cache requirements](docs/development.md#tmdb-attribution). The interface uses [Manrope under the SIL Open Font License](frontend/public/manrope-license.txt).
