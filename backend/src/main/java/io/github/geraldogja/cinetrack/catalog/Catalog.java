package io.github.geraldogja.cinetrack.catalog;

import java.util.List;
import java.util.Objects;

public interface Catalog {

    Details lookup(MediaKey key);

    Page search(String query, int page);

    record Page(boolean hasNext, List<MediaView> results) {}

    record Details(String title, String originalTitle, Integer releaseYear, String posterUrl,
                   String overview, List<String> genres, Integer runtimeMinutes) {
        public Details {
            if (title == null || title.isBlank()) {
                throw new CatalogException(CatalogException.Reason.CATALOG_UNAVAILABLE);
            }
            originalTitle = optionalText(originalTitle);
            posterUrl = optionalText(posterUrl);
            overview = optionalText(overview);
            if (releaseYear != null && (releaseYear < 1 || releaseYear > 9999)) {
                releaseYear = null;
            }
            if (runtimeMinutes != null && runtimeMinutes < 1) {
                runtimeMinutes = null;
            }
            genres = genres == null ? List.of() : genres.stream()
                    .filter(Objects::nonNull).map(String::strip).filter(label -> !label.isEmpty()).distinct().toList();
        }

        private static String optionalText(String text) {
            return text == null || text.isBlank() ? null : text;
        }
    }
}
