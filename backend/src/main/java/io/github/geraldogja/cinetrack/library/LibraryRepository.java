package io.github.geraldogja.cinetrack.library;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface LibraryRepository extends Repository<LibraryItem, UUID> {

    @Query("""
            select item from LibraryItem item join fetch item.media m
            where m.source = :source order by item.addedAt desc, item.id
            """)
    List<LibraryItem> list(Source source);

    @Query("""
            select item from LibraryItem item join fetch item.media m
            where m.source = :source and m.mediaType = :type and m.externalId = :externalId
            """)
    Optional<LibraryItem> findByKey(Source source, MediaType type, String externalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select item from LibraryItem item join fetch item.media m
            where item.id = :id and m.source = :source
            """)
    Optional<LibraryItem> lockItem(UUID id, Source source);

    @Modifying
    @NativeQuery("""
            insert into media (source, media_type, external_id, title, original_title, release_year,
                               poster_url, overview, genres, runtime_minutes)
            values (:source, :type, :externalId, :title, :originalTitle, :releaseYear,
                    :posterUrl, :overview, cast(:genres as text[]), :runtimeMinutes)
            on conflict (source, media_type, external_id) do nothing
            """)
    void insertMedia(String source, String type, String externalId, String title, String originalTitle,
                     Integer releaseYear, String posterUrl, String overview, String[] genres, Integer runtimeMinutes);

    @Modifying
    @NativeQuery("""
            insert into library_items (media_id)
            select id from media where source = :source and media_type = :type and external_id = :externalId
            on conflict (media_id) do nothing
            """)
    int insertItem(String source, String type, String externalId);

    void delete(LibraryItem item);
}
