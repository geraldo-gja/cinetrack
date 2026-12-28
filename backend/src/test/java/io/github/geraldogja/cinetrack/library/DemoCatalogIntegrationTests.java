package io.github.geraldogja.cinetrack.library;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.skyscreamer.jsonassert.JSONAssert;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.*;

@Tag("postgres")
class DemoCatalogIntegrationTests {

    private static final String SEARCH = "/catalog/search?q=";
    private static final String SERIES = """
            {"source":"DEMO","mediaType":"SERIES","externalId":"42"}
            """;

    private PostgreSQLContainer database(String name) {
        return new PostgreSQLContainer("postgres:19.0-alpine3.25")
                .withDatabaseName(name).withPassword(UUID.randomUUID().toString());
    }

    private JsonNode featured(JsonNode library) {
        for (var item : library.get("items")) {
            if (item.get("id").equals(library.get("featuredItemId"))) {
                return item;
            }
        }
        return fail("Expected the highlighted item in the library");
    }

    @Test
    void demoStartsPopulatedAndStaysEmptyAfterDeletingEverything() throws Exception {
        try (var db = database("cinetrack_demo")) {
            db.start();
            JsonNode corrected;
            try (var api = new TestLibraryApi(db, "demo", null)) {
                JSONAssert.assertEquals("""
                        {"mode":"DEMO","catalog":"CONFIGURED"}
                        """, api.get("/config", 200).toString(), true);
                var view = api.list();
                assertEquals(7, view.get("items").size());
                var statuses = new HashSet<String>();
                for (var item : view.get("items")) {
                    statuses.add(item.get("status").asString());
                    var media = item.get("media");
                    assertEquals("DEMO", media.get("source").asString());
                    assertTrue(media.get("posterUrl").isNull());
                    if (item.get("id").equals(view.get("featuredItemId"))) {
                        assertEquals("Harry Potter", media.get("title").asString());
                        assertEquals(3, item.at("/progress/episode").intValue());
                    }
                }
                assertEquals(java.util.Set.of("WATCHLIST", "WATCHED", "IN_PROGRESS"), statuses);
                assertEquals(api.get("/catalog/DEMO/SERIES/47", 200).get("libraryItemId"), view.get("featuredItemId"));
                assertTrue(api.get("/catalog/DEMO/SERIES/47", 200).at("/media/runtimeMinutes").isNull());
                assertEquals(50, api.get("/catalog/DEMO/SERIES/43", 200).at("/media/runtimeMinutes").intValue());

                var matches = api.get(SEARCH + "%20EsHrEf%20tEk%20", 200);
                assertEquals(1, matches.get("page").intValue());
                assertFalse(matches.get("hasNext").asBoolean());
                assertEquals(1, matches.get("results").size());
                assertEquals("SERIES", matches.at("/results/0/media/mediaType").asString());
                assertTrue(matches.at("/results/0/libraryItemId").isNull());
                assertTrue(api.get(SEARCH + "Night%20Signal", 200).get("results").isEmpty());
                assertEquals(view, api.list());
                var series = api.save(SERIES, 201);
                assertEquals(matches.at("/results/0/media"), series.get("media"));
                assertTrue(api.get(SEARCH + "Avengers", 200).at("/results/0/libraryItemId").isNull());
                assertEquals(series.get("id"), api.get(SEARCH + "Eshref", 200).at("/results/0/libraryItemId"));
                assertEquals(series.get("id"), api.get("/catalog/DEMO/SERIES/42", 200).get("libraryItemId"));
                corrected = api.progress("/" + series.get("id").asString(), 2, 4);
                for (var item : api.list().get("items")) {
                    if (item.get("status").asString().equals("WATCHLIST")) {
                        api.request("DELETE", "/" + item.get("id").asString(), null, 204);
                    }
                }
            }

            try (var api = new TestLibraryApi(db, "demo", null)) {
                var view = api.list();
                assertEquals(5, view.get("items").size());
                assertEquals(corrected, view.at("/items/0"));
                assertEquals(corrected.get("id"), view.get("featuredItemId"));
                for (var item : view.get("items")) {
                    assertNotEquals("WATCHLIST", item.get("status").asString());
                    api.request("DELETE", "/" + item.get("id").asString(), null, 204);
                }
            }
            try (var api = new TestLibraryApi(db, "demo", null)) {
                JSONAssert.assertEquals("""
                        {"items":[],"featuredItemId":null}
                        """, api.list().toString(), true);
                assertTrue(api.get("/catalog/DEMO/SERIES/42", 200).get("libraryItemId").isNull());
                assertNotEquals(corrected.get("id"), api.save(SERIES, 201).get("id"));
            }
        }
    }

    @Test
    void searchPaginatesAndRejectsBadKeysWithoutSaving() throws Exception {
        try (var db = database("cinetrack_demo")) {
            db.start();
            try (var api = new TestLibraryApi(db, "demo", null)) {
                var before = api.list();
                var first = api.get(SEARCH + "e", 200);
                var second = api.get(SEARCH + "e&page=2", 200);
                assertTrue(first.get("hasNext").asBoolean());
                assertEquals(4, first.get("results").size());
                assertEquals(2, second.get("page").intValue());
                assertEquals(3, second.get("results").size());
                assertFalse(second.get("hasNext").asBoolean());
                var ids = new HashSet<String>();
                for (var page : List.of(first, second)) {
                    for (var item : page.get("results")) {
                        assertTrue(ids.add(item.at("/media/mediaType").asString() + item.at("/media/externalId").asString()));
                    }
                }
                for (var query : List.of("absent", "%25", "_", "the&page=2147483647")) {
                    assertTrue(api.get(SEARCH + query, 200).get("results").isEmpty());
                }
                for (var path : List.of("/catalog/search", SEARCH, SEARCH + "%20", SEARCH + "b&page=0",
                        SEARCH + "b&page=2147483648", SEARCH + "b&page=no", "/catalog/DEMO/SHOW/42",
                        "/catalog/BAD/MOVIE/42", "/catalog/DEMO/SERIES/042")) {
                    assertEquals("INVALID_REQUEST", api.get(path, 400).get("code").asString());
                }
                assertEquals("MEDIA_NOT_FOUND", api.get("/catalog/DEMO/MOVIE/999", 404).get("code").asString());
                api.expectError("POST", "", SERIES.replace("42", "999"), 404, "MEDIA_NOT_FOUND");
                assertEquals("SOURCE_MISMATCH", api.get("/catalog/TMDB/MOVIE/42", 409).get("code").asString());
                assertEquals(before, api.list());
            }
        }
    }

    @Test
    void upgradesOldCatalogWithoutResettingPersonalState(@TempDir Path posters) throws Exception {
        try (var db = database("cinetrack_demo")) {
            db.start();
            JsonNode edited;
            JsonNode saved;
            try (var legacy = new TestLibraryApi(db, "demo", null, posters.toString(), "3")) {
                var hits = legacy.get(SEARCH + "Night%20Signal", 200).get("results");
                assertEquals(2, hits.size());
                assertEquals("MOVIE", hits.get(0).at("/media/mediaType").asString());
                assertEquals("SERIES", hits.get(1).at("/media/mediaType").asString());
                var id = legacy.list().get("featuredItemId").asString();
                edited = legacy.progress("/" + id, 1, 5);
                var removed = legacy.get("/catalog/DEMO/SERIES/43", 200).get("libraryItemId").asString();
                legacy.request("DELETE", "/" + removed, null, 204);
                saved = legacy.save(SERIES.replace("SERIES", "MOVIE").replace("42", "50"), 201);
            }
            try (var api = new TestLibraryApi(db, "demo", null)) {
                var library = api.list();
                assertEquals(7, library.get("items").size());
                assertEquals(edited.get("id"), library.get("featuredItemId"));
                assertEquals(edited.get("progress"), featured(library).get("progress"));
                assertTrue(api.get("/catalog/DEMO/SERIES/43", 200).get("libraryItemId").isNull());
                assertEquals(saved.get("id"), api.get("/catalog/DEMO/SERIES/50", 200).get("libraryItemId"));
                api.get("/catalog/DEMO/MOVIE/50", 404);
            }
        }
    }

    @Test
    void servesLocalPostersOnlyUntilExpiry(@TempDir Path posters) throws Exception {
        var image = Files.writeString(posters.resolve("series-47.jpg"), "local-test-image");
        Files.writeString(posters.resolve("private.txt"), "not a poster");
        try (var db = database("cinetrack_demo")) {
            db.start();
            try (var api = new TestLibraryApi(db, "demo", null, posters.toString(), "latest")) {
                assertEquals("/demo/posters/series-47.jpg", featured(api.list()).at("/media/posterUrl").asString());
                var result = api.fetch("/demo/posters/series-47.jpg", 200);
                assertEquals("image/jpeg", result.headers().firstValue("Content-Type").orElseThrow());
                assertEquals("local-test-image", result.body());
                api.fetch("/demo/posters/private.txt", 404);
                Files.setLastModifiedTime(image, FileTime.from(Instant.now().minus(Duration.ofDays(179))));
                api.fetch("/demo/posters/series-47.jpg", 404);
            }
            try (var api = new TestLibraryApi(db, "demo", null, posters.toString(), "latest")) {
                assertFalse(Files.exists(image));
                assertTrue(Files.exists(posters.resolve("private.txt")));
                assertTrue(featured(api.list()).at("/media/posterUrl").isNull());
            }
        }
    }

    @Test
    void realModeHasNoDemoMigrationOrCatalogFallback() throws Exception {
        try (var db = database("cinetrack_real")) {
            db.start();
            try (var api = new TestLibraryApi(db, "real", null)) {
                JSONAssert.assertEquals("""
                        {"mode":"REAL","catalog":"UNCONFIGURED"}
                        """, api.get("/config", 200).toString(), true);
                assertTrue(api.list().get("items").isEmpty());
                assertEquals("CATALOG_UNCONFIGURED", api.get(SEARCH + "night", 503).get("code").asString());
                assertEquals("CATALOG_UNCONFIGURED", api.get("/catalog/TMDB/MOVIE/42", 503).get("code").asString());
                assertEquals("SOURCE_MISMATCH", api.get("/catalog/DEMO/MOVIE/42", 409).get("code").asString());
                api.fetch("/demo/posters/movie-44.jpg", 404);
                try (var connection = db.createConnection(""); var query = connection.createStatement();
                     var rows = query.executeQuery("select count(*) from media")) {
                    assertTrue(rows.next());
                    assertEquals(0, rows.getLong(1));
                }
            }
        }
    }
}
