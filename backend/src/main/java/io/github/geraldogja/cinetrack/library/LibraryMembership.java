package io.github.geraldogja.cinetrack.library;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.MediaKey;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface LibraryMembership extends Repository<LibraryItem, UUID> {

    record Entry(MediaKey.MediaType mediaType, String externalId, UUID itemId) {}

    @Query("""
            select m.mediaType, m.externalId, item.id from LibraryItem item join item.media m
            where m.source = :source and m.externalId in :externalIds
            """)
    List<Entry> findSaved(MediaKey.Source source, Set<String> externalIds);
}
