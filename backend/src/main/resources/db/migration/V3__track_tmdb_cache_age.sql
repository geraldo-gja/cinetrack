ALTER TABLE media ADD COLUMN tmdb_cached_at timestamptz;

-- Any legacy TMDB row has unknown age. Expire it on the next real-mode startup.
UPDATE media SET tmdb_cached_at = '-infinity' WHERE source = 'TMDB';
