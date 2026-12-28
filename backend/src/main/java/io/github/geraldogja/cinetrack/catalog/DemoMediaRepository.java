package io.github.geraldogja.cinetrack.catalog;

import java.util.List;
import java.util.Optional;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

interface DemoMediaRepository extends Repository<Media, Long> {

    Optional<Media> findBySourceAndMediaTypeAndExternalId(Source source, MediaType type, String externalId);

    @Query("""
            select m from Media m
            where m.source = :source and locate(lower(:text), lower(m.title)) > 0
            order by m.title, m.releaseYear, m.id
            """)
    List<Media> search(Source source, String text);

    @Transactional
    @Modifying
    @NativeQuery("""
            with files as (
                select id, '/demo/posters/' || lower(media_type) || '-' || external_id || '.jpg' as path
                from media where source = 'DEMO'
            ), matched as (
                select id, case when path = any(cast(:available as text[])) then path end as url
                from files
            )
            update media m set poster_url = matched.url from matched
            where m.id = matched.id and m.poster_url is distinct from matched.url
            """)
    void syncPosters(String[] available);
}
