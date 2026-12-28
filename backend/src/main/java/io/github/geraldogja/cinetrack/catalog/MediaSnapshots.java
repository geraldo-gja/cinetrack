package io.github.geraldogja.cinetrack.catalog;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface MediaSnapshots extends Repository<Media, Long> {

    @Transactional
    default void store(MediaKey key, Catalog.Details details) {
        upsert(key.source().name(), key.mediaType().name(), key.externalId(), details.title(),
                details.originalTitle(), details.releaseYear(), details.posterUrl(), details.overview(),
                details.genres().toArray(String[]::new), details.runtimeMinutes());
    }

    @Modifying
    @NativeQuery("""
            insert into media (source, media_type, external_id, title, original_title, release_year,
                               poster_url, overview, genres, runtime_minutes, tmdb_cached_at)
            values (:source, :type, :externalId, :title, :originalTitle, :releaseYear,
                    :posterUrl, :overview, cast(:genres as text[]), :runtimeMinutes,
                    case when :source = 'TMDB' then current_timestamp end)
            on conflict (source, media_type, external_id) do update
            set title = excluded.title, original_title = excluded.original_title,
                release_year = excluded.release_year, poster_url = excluded.poster_url,
                overview = excluded.overview, genres = excluded.genres,
                runtime_minutes = excluded.runtime_minutes, tmdb_cached_at = excluded.tmdb_cached_at
            where media.source = 'TMDB'
            """)
    void upsert(String source, String type, String externalId, String title, String originalTitle,
                Integer releaseYear, String posterUrl, String overview, String[] genres, Integer runtimeMinutes);

    @Transactional
    @Modifying
    @NativeQuery("""
            update media
            set title = case media_type when 'MOVIE' then 'Movie #' else 'Series #' end || external_id,
                original_title = null, release_year = null, poster_url = null, overview = null,
                genres = '{}', runtime_minutes = null, tmdb_cached_at = null
            where source = 'TMDB' and tmdb_cached_at <= current_timestamp - interval '179 days'
            """)
    int expireTmdbMetadata();
}
