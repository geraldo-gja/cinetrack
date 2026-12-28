-- Fictional titles. A catalog entry remains searchable after its library item is deleted.
DO $$
BEGIN
    IF current_database() <> 'cinetrack_demo' THEN
        RAISE EXCEPTION 'Sample data requires the demo database';
    END IF;
END
$$;

INSERT INTO media (source, media_type, external_id, title, release_year, poster_url, overview, genres, runtime_minutes)
VALUES
    ('DEMO', 'MOVIE', '42', 'Night Signal', 2018, NULL,
     'A midnight radio host receives a call from a town that no longer exists.', '{Drama,Mystery}', 98),
    ('DEMO', 'SERIES', '42', 'Night Signal', 2024, NULL,
     'Two operators trace a signal across the coast.', '{Drama}', 42),
    ('DEMO', 'SERIES', '43', 'Paper Harbor', 2025, '/demo/posters/paper-harbor.svg',
     'A bookbinder finds the map of a vanished port hidden in a stack of letters.', '{Drama,Mystery}', NULL),
    ('DEMO', 'MOVIE', '44', 'The Last Tram', 2023, '/demo/posters/last-tram.svg',
     'A driver takes a detour through the city to reunite a wedding band.', '{Comedy,Music}', 96),
    ('DEMO', 'SERIES', '45', 'Orbit Cafe', 2026, '/demo/posters/orbit-cafe.svg',
     'The crew of an orbital diner feeds travelers from both sides of the moon.', '{Comedy,Science Fiction}', 24),
    ('DEMO', 'MOVIE', '46', 'The Glass Tide', 2021, '/demo/posters/glass-tide.svg',
     'Two sisters race a rising tide to rescue the records of an island observatory.', '{Adventure,Drama}', 120),
    ('DEMO', 'SERIES', '47', 'The Ember Line', 2022, '/demo/posters/ember-line.svg',
     'A mountain courier follows a trail of lights through an abandoned railway pass.', '{Adventure,Mystery}', 45),
    ('DEMO', 'MOVIE', '48', 'The Violet Hour', 2020, '/demo/posters/violet-hour.svg',
     'A pianist returns home to finish a score with a childhood rival.', '{Drama,Music}', 132),
    ('DEMO', 'MOVIE', '49', 'The Quiet Mile', 2025, '/demo/posters/quiet-mile.svg',
     'A sound engineer spends one winter recording the last wild valley in a growing city.', '{Documentary}', 78),
    ('DEMO', 'MOVIE', '50', 'The Second Key', 2019, NULL,
     'Two locksmiths accidentally trade lives for a weekend.', '{Comedy}', NULL)
ON CONFLICT (source, media_type, external_id) DO NOTHING;

-- Leave existing edits intact when upgrading a demo volume from V1.
INSERT INTO library_items (media_id, status, added_at, season, episode, progress_updated_at)
SELECT m.id, sample.status, CURRENT_TIMESTAMP - sample.age, sample.season, sample.episode,
       CASE WHEN sample.episode IS NOT NULL THEN CURRENT_TIMESTAMP - sample.age END
FROM (VALUES
    ('SERIES', '43', 'WATCHLIST',   INTERVAL '1 day',  NULL, NULL),
    ('MOVIE',  '44', 'WATCHLIST',   INTERVAL '2 days', NULL, NULL),
    ('MOVIE',  '46', 'WATCHLIST',   INTERVAL '3 days', NULL, NULL),
    ('SERIES', '47', 'IN_PROGRESS', INTERVAL '4 days', 1, 3),
    ('SERIES', '45', 'IN_PROGRESS', INTERVAL '5 days', 2, 6),
    ('MOVIE',  '48', 'WATCHED',     INTERVAL '6 days', NULL, NULL),
    ('MOVIE',  '49', 'WATCHED',     INTERVAL '7 days', NULL, NULL)
) AS sample(media_type, external_id, status, age, season, episode)
JOIN media m ON m.source = 'DEMO' AND m.external_id = sample.external_id AND m.media_type = sample.media_type
ON CONFLICT (media_id) DO NOTHING;
