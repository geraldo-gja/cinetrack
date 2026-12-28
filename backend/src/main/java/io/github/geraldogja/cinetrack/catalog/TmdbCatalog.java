package io.github.geraldogja.cinetrack.catalog;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import tools.jackson.databind.JsonNode;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.CATALOG_UNAVAILABLE;
import static io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType.MOVIE;
import static io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType.SERIES;
import static io.github.geraldogja.cinetrack.catalog.MediaKey.Source.TMDB;

final class TmdbCatalog implements Catalog {

    private static final int LAST_PAGE = 500;
    private static final String POSTER_BASE = "https://image.tmdb.org/t/p/w500";
    private final TmdbClient client;

    TmdbCatalog(TmdbClient client) {
        this.client = client;
    }

    @Override
    public Page search(String query, int page) {
        if (page > LAST_PAGE) {
            return new Page(false, List.of());
        }
        var response = client.search(query, page);
        var results = response.path("results");
        var total = integer(response.path("total_pages"));
        if (!results.isArray() || total == null || total < 0) {
            throw new CatalogException(CATALOG_UNAVAILABLE);
        }
        var hits = new ArrayList<MediaView>();
        for (var item : results) {
            var type = switch (item.path("media_type").asString("")) {
                case "movie" -> MOVIE;
                case "tv" -> SERIES;
                default -> null;
            };
            if (type != null) {
                var key = new MediaKey(TMDB, type, externalId(item));
                hits.add(MediaView.of(key, metadata(item, type)));
            }
        }
        return new Page(page < Math.min(total, LAST_PAGE), hits);
    }

    @Override
    public Details lookup(MediaKey key) {
        var item = client.details(key);
        if (!key.externalId().equals(externalId(item))) {
            throw new CatalogException(CATALOG_UNAVAILABLE);
        }
        return metadata(item, key.mediaType());
    }

    private static String externalId(JsonNode item) {
        var id = item.path("id");
        if (!id.isIntegralNumber() || !id.asString().matches("[1-9][0-9]*")) {
            throw new CatalogException(CATALOG_UNAVAILABLE);
        }
        return id.asString();
    }

    private static Details metadata(JsonNode item, MediaType type) {
        boolean movie = type == MOVIE;
        return new Details(text(item, movie ? "title" : "name"),
                text(item, movie ? "original_title" : "original_name"),
                year(text(item, movie ? "release_date" : "first_air_date")),
                poster(text(item, "poster_path")), text(item, "overview"), genres(item),
                movie ? integer(item.path("runtime")) : episodeLength(item));
    }

    private static String text(JsonNode item, String field) {
        var value = item.path(field);
        return value.isString() ? value.asString().strip() : null;
    }

    private static Integer integer(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToInt() ? value.intValue() : null;
    }

    private static Integer year(String date) {
        if (date == null) {
            return null;
        }
        try {
            return LocalDate.parse(date).getYear();
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static String poster(String path) {
        return path != null && path.matches("/[a-zA-Z0-9_-]+\\.(jpg|jpeg|png|webp)") ? POSTER_BASE + path : null;
    }

    private static List<String> genres(JsonNode item) {
        var names = new ArrayList<String>();
        for (var genre : item.path("genres")) {
            names.add(text(genre, "name"));
        }
        return names;
    }

    private static Integer episodeLength(JsonNode item) {
        Integer longest = null;
        for (var entry : item.path("episode_run_time")) {
            Integer minutes = integer(entry);
            if (minutes != null && minutes > 0 && (longest == null || minutes > longest)) {
                longest = minutes;
            }
        }
        return longest;
    }
}
