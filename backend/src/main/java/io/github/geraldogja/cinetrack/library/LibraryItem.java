package io.github.geraldogja.cinetrack.library;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.Media;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.INVALID_PROGRESS;
import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.PROGRESS_REQUIRED;
import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.SERIES_REQUIRED;

@Entity
@Table(name = "library_items")
class LibraryItem {

    @Id
    private UUID id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_id", updatable = false)
    private Media media;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Instant addedAt;
    private Integer season;
    private Integer episode;
    private Instant progressUpdatedAt;

    protected LibraryItem() {}

    void moveTo(Status target) {
        if (target == Status.IN_PROGRESS) {
            requireSeries();
            if (progressUpdatedAt == null) {
                throw new LibraryException(PROGRESS_REQUIRED);
            }
        }
        status = target;
    }

    void setProgress(int season, int episode) {
        requireSeries();
        if (season < 1 || episode < 1) {
            throw new LibraryException(INVALID_PROGRESS);
        }
        if (this.season == null || this.season != season || this.episode != episode) {
            this.season = season;
            this.episode = episode;
            // Keep the response identical to the next read at PostgreSQL precision.
            progressUpdatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
        status = Status.IN_PROGRESS;
    }

    private void requireSeries() {
        if (!media.isSeries()) {
            throw new LibraryException(SERIES_REQUIRED);
        }
    }

    LibraryView.Item view() {
        var progress = progressUpdatedAt == null ? null : new LibraryView.Progress(season, episode, progressUpdatedAt);
        return new LibraryView.Item(id, media.view(), status, progress);
    }
}
