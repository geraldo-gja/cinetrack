package io.github.geraldogja.cinetrack.catalog;

import java.util.List;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;

public record MediaView(Source source, MediaType mediaType, String externalId, String title,
                        String originalTitle, Integer releaseYear, String posterUrl, String overview,
                        List<String> genres, Integer runtimeMinutes) {

    static MediaView of(MediaKey key, Catalog.Details details) {
        return new MediaView(key.source(), key.mediaType(), key.externalId(), details.title(),
                details.originalTitle(), details.releaseYear(), details.posterUrl(), details.overview(),
                details.genres(), details.runtimeMinutes());
    }

    MediaKey key() {
        return new MediaKey(source, mediaType, externalId);
    }
}
