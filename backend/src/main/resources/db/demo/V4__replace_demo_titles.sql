-- Weekly selection, 2026-12-28. Preserve the demo keys and all user edits.
-- Short descriptions are editorial. Local artwork is provisioned separately.
DO $$
BEGIN
    IF current_database() <> 'cinetrack_demo' THEN
        RAISE EXCEPTION 'Sample data requires the demo database';
    END IF;
END
$$;

UPDATE media m
SET title = pick.title, release_year = pick.year, poster_url = NULL, overview = pick.summary,
    genres = pick.labels::text[], runtime_minutes = pick.minutes
FROM (VALUES
    ('MOVIE', '42', 'Night Signal', 'Avengers: Doomsday', 2026,
     'The Avengers face a crisis that crosses the boundaries of their universe.',
     '{"Science Fiction",Action,Adventure}', 152),
    ('MOVIE', '48', 'The Violet Hour', 'Dune: Part Three', 2026,
     'Paul Atreides must reckon with the price of his rule.',
     '{"Science Fiction",Drama,Action}', 151),
    ('MOVIE', '44', 'The Last Tram', 'The Further Mis-Adventures of Cliff Booth', 2026,
     'Cliff Booth makes a living solving problems that Hollywood would rather keep quiet.',
     '{Comedy,Crime}', 143),
    ('MOVIE', '49', 'The Quiet Mile', 'The Odyssey', 2026,
     'Odysseus sets sail for Ithaca after the fall of Troy.',
     '{Adventure,Action,Fantasy}', 173),
    ('MOVIE', '46', 'The Glass Tide', 'Ray Gunn', 2026,
     'A private detective works a strange case in the futuristic city of Metropia.',
     '{Animation,"Science Fiction",Crime,Mystery}', 120),
    ('SERIES', '47', 'The Ember Line', 'Harry Potter', 2026,
     'A letter from Hogwarts opens a new world to an eleven-year-old boy.',
     '{"Sci-Fi & Fantasy","Action & Adventure"}', NULL),
    ('SERIES', '45', 'Orbit Cafe', 'Dexter: Resurrection', 2025,
     'Dexter follows his son to New York, with his own past close behind.',
     '{Crime,Drama,Mystery}', NULL),
    ('SERIES', '42', 'Night Signal', 'Eshref Tek', 2026,
     'A secret casino draws Eshref into a fight for power in Istanbul.',
     '{Drama}', NULL),
    ('SERIES', '43', 'Paper Harbor', 'Tantara', 2026,
     'Performers fight for a place on stage in a changing Korean entertainment industry.',
     '{Drama}', 50)
) AS pick(kind, demo_id, previous_title, title, year, summary, labels, minutes)
WHERE m.source = 'DEMO' AND m.media_type = pick.kind
  AND m.external_id = pick.demo_id AND m.title = pick.previous_title;

-- V2 had six movies and four series. Replace the sixth movie without mutating
-- a catalog key or creating a membership that the user may have removed.
INSERT INTO media (source, media_type, external_id, title, release_year, overview, genres)
VALUES ('DEMO', 'SERIES', '50', '12 12 12', 2026,
        'A heist in Europe pits a career criminal against an FBI agent across three timelines.',
        '{"Action & Adventure",Crime,Drama}')
ON CONFLICT (source, media_type, external_id) DO NOTHING;

UPDATE library_items item
SET media_id = replacement.id
FROM media old, media replacement
WHERE item.media_id = old.id AND old.source = 'DEMO' AND old.media_type = 'MOVIE'
  AND old.external_id = '50' AND old.title = 'The Second Key'
  AND replacement.source = 'DEMO' AND replacement.media_type = 'SERIES'
  AND replacement.external_id = '50' AND replacement.title = '12 12 12';

DELETE FROM media
WHERE source = 'DEMO' AND media_type = 'MOVIE' AND external_id = '50' AND title = 'The Second Key';
