package io.github.geraldogja.cinetrack.library;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import io.github.geraldogja.cinetrack.catalog.MediaView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LibraryViewTests {

    private static final UUID LOW = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID HIGH = UUID.fromString("f0000000-0000-4000-8000-000000000002");

    private LibraryView.Item series(UUID id, Status status, long time) {
        var media = new MediaView(Source.DEMO, MediaType.SERIES, "42", "Night Signal",
                null, null, null, null, List.of(), null);
        return new LibraryView.Item(id, media, status, new LibraryView.Progress(1, 3, Instant.ofEpochSecond(time)));
    }

    @Test
    void breaksTiesByAscendingPostgresUuidWithoutReorderingItems() {
        var items = List.of(series(HIGH, Status.IN_PROGRESS, 10), series(LOW, Status.IN_PROGRESS, 10));
        var view = LibraryView.from(items);
        assertEquals(LOW, view.featuredItemId());
        assertEquals(HIGH, view.items().getFirst().id());
    }

    @Test
    void newerProgressWinsOverAnEarlierUuid() {
        var view = LibraryView.from(List.of(series(LOW, Status.IN_PROGRESS, 10), series(HIGH, Status.IN_PROGRESS, 11)));
        assertEquals(HIGH, view.featuredItemId());
    }

    @Test
    void retainedCheckpointsOutsideContinueWatchingDoNotCompete() {
        var view = LibraryView.from(List.of(series(LOW, Status.WATCHED, 10), series(HIGH, Status.WATCHLIST, 11)));
        assertNull(view.featuredItemId());
    }
}
