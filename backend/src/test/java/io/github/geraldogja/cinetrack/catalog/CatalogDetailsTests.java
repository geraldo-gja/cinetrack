package io.github.geraldogja.cinetrack.catalog;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CatalogDetailsTests {

    @Test
    void preservesUnknownsAndNormalizesGenreLabels() {
        var details = new Catalog.Details("Night Signal", "", 0, " ", "",
                Arrays.asList(" Drama", "Comedy", null, "", "Drama"), -1);
        assertNull(details.originalTitle());
        assertNull(details.releaseYear());
        assertNull(details.posterUrl());
        assertNull(details.overview());
        assertNull(details.runtimeMinutes());
        assertEquals(List.of("Drama", "Comedy"), details.genres());
    }

    @Test
    void rejectsUnusableCatalogEntries() {
        var failure = assertThrows(CatalogException.class,
                () -> new Catalog.Details("  ", null, null, null, null, null, null));
        assertEquals(CatalogException.Reason.CATALOG_UNAVAILABLE, failure.reason());
    }
}
