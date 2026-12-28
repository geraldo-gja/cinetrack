# CineTrack architecture · v0.1.0

[View the architecture diagrams and notes as a PDF](./CineTrack%20architecture%20%C2%B7%20v0.1.0.pdf)

This design targets a single user on a local machine. Docker Compose runs the Angular client, Spring Boot API and PostgreSQL. An unprivileged Nginx server serves the Angular build and forwards `/api/v1/` and `/demo/posters/` to the API. The browser uses same-origin requests. The API also has a loopback port for direct HTTP tests.

![Angular, Spring Boot and the two isolated data paths](system-overview.svg)

The arrows show requests. At startup the API selects one mode and reports it to Angular. Both modes expose the same JSON contracts.

| Mode | Catalog | Storage |
| --- | --- | --- |
| Demo (default) | Local examples, no external calls or credentials | Dedicated database and volume. A one-time migration seeds the library. Deleting all entries leaves it empty after restart. |
| Real | TMDB through a server-side adapter | Separate database and volume with the same schema. Saved data remains accessible when the catalog fails. |

Bind published ports to loopback. Keep PostgreSQL on the internal Compose network. Only the API receives the TMDB token. If the token is absent, report the catalog as unconfigured and keep the library available.

## Search, save and resume

```mermaid
sequenceDiagram
    actor User
    participant UI as Angular
    participant API as Spring Boot
    participant Source as Active catalog
    participant DB as Active PostgreSQL database
    User->>UI: Search for a series
    UI->>API: Search request
    API->>Source: Look up titles
    alt Catalog available
        Source-->>API: Matching titles
        API-->>UI: Normalized results
        User->>UI: Save to Watchlist
        UI->>API: Save by source, media type and external ID
        API->>DB: Store once with permitted metadata
        DB-->>API: Saved item
        API-->>UI: Current library state
    else Catalog unavailable
        API-->>UI: Show error and retry option
    end
    User->>UI: Edit progress on a saved series
    UI->>API: Submit season and episode
    API->>API: Validate media type and progress
    alt Valid progress
        API->>DB: Commit progress and library state together
        DB-->>API: Updated series
        API-->>UI: Refresh Continue Watching
    else Invalid progress
        API-->>UI: Validation error, no write
    end
```

The home screen highlights the most recently updated series in progress. When none remain, it highlights search. The native dialog opens with focus on Episode. Escape cancels the edit and returns focus to the trigger.

## Help Me Choose

```mermaid
flowchart TD
    A[Genre or runtime preset] --> B[Read the current Watchlist]
    B --> C{Any saved candidates?}
    C -->|No| D[Prompt the user to add titles]
    C -->|Yes| E[Apply the selected filter locally]
    E --> F{Any matches?}
    F -->|No| G[Explain that no titles match]
    F -->|Yes| H[Return up to three titles with reasons]
```

Unknown runtime cannot satisfy a time limit. Re-read the list on each request so removed titles disappear immediately. This flow uses neither an AI provider nor a live catalog call.
