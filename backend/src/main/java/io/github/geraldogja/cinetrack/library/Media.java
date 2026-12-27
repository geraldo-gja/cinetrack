package io.github.geraldogja.cinetrack.library;

import java.util.List;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "media")
class Media {

    @Id
    private Long id;
    @Enumerated(EnumType.STRING)
    private Source source;
    @Enumerated(EnumType.STRING)
    private MediaType mediaType;
    private String externalId;
    private String title;
    private String originalTitle;
    private Integer releaseYear;
    private String posterUrl;
    private String overview;
    @Column(columnDefinition = "text[]")
    private String[] genres;
    private Integer runtimeMinutes;

    protected Media() {}

    boolean isSeries() {
        return mediaType == MediaType.SERIES;
    }

    LibraryView.Media view() {
        return new LibraryView.Media(source, mediaType, externalId, title, originalTitle, releaseYear,
                posterUrl, overview, List.of(genres), runtimeMinutes);
    }
}
