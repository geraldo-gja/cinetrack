# CineTrack data model and API

[Original design PDF (before V3)](./CineTrack-contracts-v0.1.0.pdf) · [OpenAPI with examples](./openapi.yaml) · [System architecture](../architecture/README.md)

**v0.1.0 design.** These operations describe the planned local API for one user without authentication. Import `openapi.yaml` in Postman to inspect the requests and examples. The sample titles are fictional.

## 1. One title, one library entry

![A media row can have zero or one library item. The item owns the optional episode position.](data-model.svg)

### Which ID should I use?

| Identifier | Purpose | Example |
| --- | --- | --- |
| `(source, media_type, external_id)` | Find or save a specific catalog title. | `DEMO / SERIES / 42` |
| `media.id` | Join the stored snapshot to its personal data. Internal only. | `17` |
| `library_items.id` | Edit or remove this particular saved item. The server assigns a UUID. | `itemId` in the API |

Two works can share both a title and a year. A movie and a series may even share the same external ID. Compare the entire catalog key. A translated title, corrected spelling or new poster never changes identity.

### What survives a restart?

The active database stores permitted metadata for saved titles. The item holds the state, time added and one optional checkpoint. This keeps a series correction and a state change in the same row. Episode history and automatic next-episode tracking can wait until the product needs them.

## 2. Storage and isolation

### Keep the two modes apart

Choose the mode at startup. Expose `GET /api/v1/config` locally, without probing a provider. The response describes configuration. An outage can still occur after a successful check.

| Mode | Catalog and data | Configuration response |
| --- | --- | --- |
| Demo, default | Local selection of real titles and simulated viewing history. Optional local posters. No external traffic or keys at runtime. | `{"mode":"DEMO", "catalog":"CONFIGURED"}` |
| Real | The backend alone calls TMDB. No fallback to examples. | `{"mode":"REAL", "catalog":"CONFIGURED"}` |
| Real, no token | Search, details and new lookups return 503. Local reads and edits still work. | `{"mode":"REAL", "catalog":"UNCONFIGURED"}` |

Use separate PostgreSQL databases and volumes with the same base migrations. Run the demo seed as a demo-only versioned migration. An empty library stays empty after restart. Bind each mode to its own store, reject a mismatched source before lookup and clear client state on a mode change. No request chooses a database, owner or token.

### Enforce the invariants

- **Media.** Generate the bigint primary key. Require `UNIQUE (source, media_type, external_id)` on immutable, non-null fields. Limit source to `DEMO` or `TMDB` and type to `MOVIE` or `SERIES`. External IDs are positive decimal strings without leading zeros.
- **Metadata.** Require a nonblank display title. Use `null` for unavailable optional values, including the original title, year (1–9999), poster, overview and runtime. Use a distinct array of normalized English genre labels, empty when unknown. Keep runtime positive in whole minutes. Store only permitted metadata and poster references. Never persist provider payloads or credentials.
- **Membership.** Require `UNIQUE (media_id)` and a foreign key to `media.id`. A snapshot can outlive removal subject to retention rules. Delete the item and its checkpoint together. Saving again creates a fresh UUID and a server-assigned `added_at` in UTC.
- **Position.** Require all three progress fields to be null together or all present with season and episode greater than zero. Use explicit null checks. Constrain status to the three values below and require a checkpoint for `IN_PROGRESS`. The service verifies the immutable media type before writing inside the transaction. No movie can store progress.

### TMDB snapshot lifetime

V3 adds an internal nullable `media.tmdb_cached_at` timestamp. A real save or successful detail lookup for a saved title writes the normalized metadata and timestamp together. Searches, repeated saves, failures and progress edits leave the timestamp alone. Demo rows have no TMDB timestamp.

Real mode checks at startup and hourly, even without a token. At 179 days the next check clears cached fields, including any poster URL and the timestamp, and replaces the title with `Movie #<id>` or `Series #<id>`. The catalog key still identifies the entry. All personal fields in `library_items` survive. A later successful detail lookup restores the metadata. Pre-V3 TMDB rows have unknown age and expire at first startup.

### Later ownership and translations

Both unique keys already cover the identity lookups. Start with a scan of the small personal library for the highlight. Measure before adding a sorted index. For accounts, backfill each item to a verified owner, require `user_id`, then replace unique membership with `UNIQUE (user_id, media_id)`. Scope every read and write to the authenticated owner. Progress follows the item. Future translations can reference `media.id` by locale. Cross-source matching requires an explicit mapping.

## 3. Search and save

Use `http://127.0.0.1:8080/api/v1` as the local base URL. Routes below are relative to that base. Send JSON bodies as `application/json`. Both modes use the same fields.

### Search by text

`GET /catalog/search?q=Night%20Signal&page=1` returns `200 OK`. Both matches have the same title, external ID and missing artwork. Show the year, media type and a placeholder.

```json
{
  "page": 1, "hasNext": false,
  "results": [
    {
      "media": {
        "source": "DEMO", "mediaType": "MOVIE", "externalId": "42",
        "title": "Night Signal", "originalTitle": null, "releaseYear": 2018,
        "posterUrl": null, "overview": null, "genres": ["Drama"], "runtimeMinutes": 98
      },
      "libraryItemId": null
    },
    {
      "media": {
        "source": "DEMO", "mediaType": "SERIES", "externalId": "42",
        "title": "Night Signal", "originalTitle": null, "releaseYear": 2024,
        "posterUrl": null, "overview": "Two operators trace a signal across the coast.",
        "genres": ["Drama"], "runtimeMinutes": 42
      },
      "libraryItemId": null
    }
  ]
}
```

Trim the query. Blank text or a page below 1 returns 400. Start at page 1. Exclude people and preserve catalog order. Use `hasNext` even if a filtered page is empty.

### Check details and membership

`GET /catalog/DEMO/SERIES/42` returns one result object. A non-null `libraryItemId` identifies an existing item. Details can supply missing genres or runtime. Search never saves an item.

### Save the selected series

`POST /library` accepts only the catalog key. Resolve metadata on the server.

```json
{"source":"DEMO","mediaType":"SERIES","externalId":"42"}
```

Return `201 Created` with the item shown in section 4. A source from the other mode returns `409 SOURCE_MISMATCH`.

**Error example.** In demo, sending `{"source":"TMDB","mediaType":"SERIES","externalId":"42"}` returns the following response before any catalog lookup or write.

`{"code":"SOURCE_MISMATCH","message":"Select a title from the active catalog."}`

## 4. State changes and undo

### What a new save returns

```json
{
  "id": "10000000-0000-4000-8000-000000000001",
  "media": {
    "source": "DEMO", "mediaType": "SERIES", "externalId": "42",
    "title": "Night Signal", "originalTitle": null, "releaseYear": 2024,
    "posterUrl": null, "overview": "Two operators trace a signal across the coast.",
    "genres": ["Drama"], "runtimeMinutes": 42
  },
  "status": "WATCHLIST", "progress": null
}
```

**Save twice.** Check membership by full key first, even during a catalog outage. For a new item, obtain details before opening the write transaction. Insert the snapshot and membership with `ON CONFLICT DO NOTHING` on their respective unique keys. On conflict, read the winning row in a subsequent statement at Read Committed. Return `200 OK` with the existing item unchanged when membership already exists. Only the creator returns 201. Roll back both writes on failure.

### Move between views

`PATCH /library/{itemId}` accepts a target status. Each success returns 200 with the complete item. A repeated target is a no-op. Use the UUID from the save response in the path. Moving a series directly to Continue Watching without a checkpoint returns `422 PROGRESS_REQUIRED`.

| Target and UI label | Allowed from | Rule |
| --- | --- | --- |
| `WATCHLIST` · Watchlist | Watched or Continue Watching | Keep any saved episode available for later. |
| `IN_PROGRESS` · Continue Watching | Watchlist or Watched | Series with a checkpoint only. For the first episode use PUT progress. |
| `WATCHED` · Watched | Watchlist or Continue Watching | Movies and series can finish directly. Keep any checkpoint. |

For example, after recording an episode, mark the series watched with the following body.

```json
{"status":"WATCHED"}
```

The result has `status` set to `WATCHED` and retains its previous `progress`. To undo that move, send the previous status to the same route, here `{"status":"IN_PROGRESS"}`. Offer Undo for the last successful list change until another edit. Never infer the previous list from the presence of a checkpoint. Status changes leave the progress timestamp untouched.

**Removal is separate.** `DELETE /library/{itemId}` returns 204 with no body. A subsequent edit or delete of that UUID returns 404. Refresh the library after each mutation.

## 5. Correct a checkpoint and resume

### Record the last episode watched

`PUT /library/10000000-0000-4000-8000-000000000001/progress`

```json
{"season":1,"episode":3}
```

After correcting episode 5 to 3, the server returns `200 OK` with the full saved item.

```json
{
  "id": "10000000-0000-4000-8000-000000000001",
  "media": {
    "source": "DEMO", "mediaType": "SERIES", "externalId": "42",
    "title": "Night Signal", "originalTitle": null, "releaseYear": 2024,
    "posterUrl": null, "overview": "Two operators trace a signal across the coast.",
    "genres": ["Drama"], "runtimeMinutes": 42
  },
  "status": "IN_PROGRESS",
  "progress": {"season":1,"episode":3,"updatedAt":"2026-12-27T10:10:00Z"}
}
```

Lock the item and require a series and two positive integers. Validate locally without checking catalog episode counts. Save the position and `IN_PROGRESS` together. A backward correction gets a fresh server timestamp in UTC. Repeating the same position keeps its timestamp, even when reactivating a series. A failed edit changes nothing.

### Derive the home highlight on every read

`GET /library` returns `200 OK` with `items` and `featuredItemId` from one read. List items by `added_at DESC, id ASC`. For the highlight, take the first active series by `progress_updated_at DESC, id ASC`. Use its ID to prefill Edit Progress. With no candidate, return `null` and highlight search.

| UTC on 27 Dec 2026 | Change | Highlight after reload |
| --- | --- | --- |
| 10:00 | Night Signal saves S1 E5. | Night Signal · S1 E5 |
| 10:05 | Paper Harbor saves S1 E2. | Paper Harbor · S1 E2 |
| 10:10 | Night Signal corrects S1 E5 to E3. | Night Signal · S1 E3 |
| 10:11 | Save Night Signal again or restart. | Night Signal · S1 E3 |
| 10:12 | Mark Night Signal watched. | Paper Harbor · S1 E2 |
| 10:13 | Remove Paper Harbor. | Search · no active series |
| 10:14 | Return Night Signal to Continue Watching. | Night Signal · S1 E3 |

The full two-series response is the `afterCorrection` example in OpenAPI. An empty library returns `{"items":[],"featuredItemId":null}`.

## 6. Help Me Choose

### Match only the current Watchlist

On each `GET /suggestions?preset=UP_TO_45_MIN` read the active Watchlist from storage. Match one preset, sort by `added_at DESC, id ASC` and take at most three distinct items. The client joins each returned ID to the library. Show “Local filters” in both modes and “Demo · Sample data” in demo. No live catalog query, free text or AI service participates.

| Preset | Button text | Match |
| --- | --- | --- |
| `DRAMA` | Show me a drama | Genre contains the exact label Drama. |
| `COMEDY` | Make me laugh | Genre contains the exact label Comedy. |
| `UP_TO_45_MIN` | I have 45 minutes | Known runtime of at most 45 minutes. |
| `UP_TO_120_MIN` | I have two hours | Known runtime of at most 120 minutes. |

Movie runtime covers the entire film. For a series, use a representative episode length. If the source lists several valid typical lengths, use the longest. If no reliable positive duration is supplied, use `null`. A series estimate never guarantees the length of a specific episode. Unknown time excludes an item from time filters only. Missing genres exclude it from genre filters only.

### An independent Watchlist example

Start with Night Signal (series, 42 minutes), Night Signal (movie, 98 minutes) and Paper Harbor (series, unknown duration). All three are dramas on the Watchlist. With the 45-minute preset the API returns `200 OK`.

```json
{
  "preset": "UP_TO_45_MIN",
  "outcome": "MATCHES",
  "results": [{
    "itemId": "10000000-0000-4000-8000-000000000001",
    "reason": "42 minutes per episode, within 45 minutes."
  }]
}
```

Remove the 42-minute series, then repeat the same request. The API immediately returns 200 with the following result. The genre filter can still suggest Paper Harbor.

```json
{"preset":"UP_TO_45_MIN","outcome":"NO_MATCHES","results":[]}
```

If the Watchlist itself is empty, the result instead prompts the user to add titles.

```json
{"preset":"UP_TO_45_MIN","outcome":"EMPTY_WATCHLIST","results":[]}
```

## 7. Failures and verification

### Use stable codes in the client

Return JSON with a machine-readable `code` and a short English `message`. Keep credentials, stack traces, SQL and upstream payloads out of responses. A client can retry a temporary outage without losing the user's saved data.

| HTTP | Codes | Example or action |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Blank search, invalid page, unknown preset, malformed JSON, extra field or invalid ID. |
| 404 | `MEDIA_NOT_FOUND` or `ITEM_NOT_FOUND` | Refresh the catalog result or local list. |
| 409 | `SOURCE_MISMATCH` | Reload mode and discard stale catalog results. |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Send a JSON request body. |
| 422 | `SERIES_REQUIRED`, `PROGRESS_REQUIRED` or `INVALID_PROGRESS` | Correct the input. Preserve the previous state. |
| 429 | `CATALOG_RATE_LIMITED` | Honor `Retry-After` in seconds when provided. |
| 503 | `CATALOG_UNCONFIGURED` or `CATALOG_UNAVAILABLE` | Check server configuration or retry later. |
| 504 | `CATALOG_TIMEOUT` | Offer retry. Keep local features available. |
| 500 | `INTERNAL_ERROR` | Roll back a failed write and show a generic error. |

For example, a series progress request with `{"season":1,"episode":0}` returns 422. Missing or invalid coordinates in an otherwise valid progress object use the same error. A valid position submitted for a movie returns `SERIES_REQUIRED`.

```json
{"code":"INVALID_PROGRESS","message":"Season and episode must be positive integers."}
```

### Acceptance checks for the future API

| Exercise | Expected observation |
| --- | --- |
| Save both homonyms, then submit two simultaneous saves of a new series. | Two distinct homonyms. Exactly one new membership, one 201 and one 200. |
| Correct a position, repeat it, reject an invalid edit and restart. | The correction survives with the same timestamp and highlight. |
| Mark a series watched, undo, then remove the last active series. | Position is preserved through the move. Search takes over after removal. |
| Remove all demo items, restart and switch to real with no token. | No reseed, no demo leakage. Saved real items remain editable. |
| Try four matching items, an exact time boundary and an unknown duration. | Three unique IDs at most. The boundary qualifies. Unknown duration cannot qualify by time. |

See the companion OpenAPI file for complete request bodies, response schemas and error examples.
