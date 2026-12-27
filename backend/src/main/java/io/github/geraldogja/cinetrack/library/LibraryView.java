package io.github.geraldogja.cinetrack.library;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;

record LibraryView(List<Item> items, UUID featuredItemId) {

    record Item(UUID id, Media media, Status status, Progress progress) {}

    record Media(Source source, MediaType mediaType, String externalId, String title,
                 String originalTitle, Integer releaseYear, String posterUrl, String overview,
                 List<String> genres, Integer runtimeMinutes) {}

    record Progress(int season, int episode, Instant updatedAt) {}

    static LibraryView from(List<Item> items) {
        // Canonical strings match PostgreSQL's unsigned UUID order, unlike UUID.compareTo.
        var byRecency = Comparator.comparing((Item item) -> item.progress().updatedAt()).reversed()
                .thenComparing(item -> item.id().toString());
        var featured = items.stream()
                .filter(item -> item.status() == Status.IN_PROGRESS && item.media().mediaType() == MediaType.SERIES)
                .min(byRecency)
                .map(Item::id)
                .orElse(null);
        return new LibraryView(items, featured);
    }
}
