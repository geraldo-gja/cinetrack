package io.github.geraldogja.cinetrack.catalog;

import java.util.List;
import java.util.Optional;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface DemoMediaRepository extends Repository<Media, Long> {

    Optional<Media> findBySourceAndMediaTypeAndExternalId(Source source, MediaType type, String externalId);

    @Query("""
            select m from Media m
            where m.source = :source and locate(lower(:text), lower(m.title)) > 0
            order by m.title, m.releaseYear, m.id
            """)
    List<Media> search(Source source, String text);
}
