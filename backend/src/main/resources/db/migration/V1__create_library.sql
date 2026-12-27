CREATE TABLE media (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source text NOT NULL CHECK (source IN ('DEMO', 'TMDB')),
    media_type text NOT NULL CHECK (media_type IN ('MOVIE', 'SERIES')),
    external_id text NOT NULL CHECK (external_id ~ '^[1-9][0-9]*$'),
    title text NOT NULL CHECK (title ~ '[^[:space:]]'),
    original_title text,
    release_year integer CHECK (release_year BETWEEN 1 AND 9999),
    poster_url text,
    overview text,
    genres text[] NOT NULL DEFAULT '{}',
    runtime_minutes integer CHECK (runtime_minutes > 0),
    CONSTRAINT media_catalog_key UNIQUE (source, media_type, external_id)
);

CREATE TABLE library_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    media_id bigint NOT NULL UNIQUE REFERENCES media (id),
    status text NOT NULL DEFAULT 'WATCHLIST'
        CHECK (status IN ('WATCHLIST', 'IN_PROGRESS', 'WATCHED')),
    added_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    season integer CHECK (season > 0),
    episode integer CHECK (episode > 0),
    progress_updated_at timestamptz,
    CONSTRAINT complete_checkpoint CHECK (
        num_nonnulls(season, episode, progress_updated_at) IN (0, 3)
    ),
    CONSTRAINT active_series_requires_checkpoint CHECK (
        status <> 'IN_PROGRESS' OR progress_updated_at IS NOT NULL
    )
);
