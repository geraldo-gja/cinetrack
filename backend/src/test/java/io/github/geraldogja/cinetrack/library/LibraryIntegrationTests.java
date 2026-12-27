package io.github.geraldogja.cinetrack.library;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import io.github.geraldogja.cinetrack.catalog.Catalog;
import io.github.geraldogja.cinetrack.catalog.CatalogException;
import io.github.geraldogja.cinetrack.catalog.MediaKey;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("postgres")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LibraryIntegrationTests {

    private static final String SERIES = """
            {"source":"DEMO","mediaType":"SERIES","externalId":"42"}
            """;
    private static final String MOVIE = SERIES.replace("SERIES", "MOVIE");
    private static final String OTHER = SERIES.replace("42", "43");
    private static final String REAL = SERIES.replace("DEMO", "TMDB");

    private final PostgreSQLContainer db = database("cinetrack_demo");
    private final AtomicInteger lookups = new AtomicInteger();
    private volatile Function<MediaKey, Catalog.Details> provider;
    private TestLibraryApi api;

    private static PostgreSQLContainer database(String name) {
        return new PostgreSQLContainer("postgres:19.0-alpine3.25")
                .withDatabaseName(name).withPassword(UUID.randomUUID().toString());
    }

    @BeforeAll
    void start() {
        db.start();
        api = new TestLibraryApi(db, "demo", key -> {
            lookups.incrementAndGet();
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return provider.apply(key);
        });
    }

    @AfterAll
    void stop() {
        if (api != null) {
            api.close();
        }
        db.close();
    }

    @BeforeEach
    void reset() throws Exception {
        sql("truncate library_items, media");
        lookups.set(0);
        provider = LibraryIntegrationTests::details;
    }

    private void sql(String statement) throws Exception {
        try (var connection = db.createConnection(""); var query = connection.createStatement()) {
            query.execute(statement);
        }
    }

    private static Catalog.Details details(MediaKey key) {
        if (key.externalId().equals("43")) {
            return new Catalog.Details("Paper Harbor", null, 2025, null, null, List.of(), null);
        }
        boolean series = key.mediaType() == MediaKey.MediaType.SERIES;
        return new Catalog.Details("Night Signal", null, series ? 2024 : 2018, null,
                series ? "Two operators trace a signal across the coast." : null,
                List.of("Drama", "Drama"), series ? 42 : 98);
    }

    private static String path(JsonNode item) {
        return "/" + UUID.fromString(item.path("id").asString());
    }

    @Test
    void savesHomonymsAndKeepsLocalMetadataDuringOutage() throws Exception {
        JSONAssert.assertEquals("""
                {"items":[],"featuredItemId":null}
                """, api.list().toString(), true);
        var series = api.save(SERIES, 201);
        JSONAssert.assertEquals("""
                {"id":"%s","status":"WATCHLIST","progress":null,"media":{
                    "source":"DEMO","mediaType":"SERIES","externalId":"42","title":"Night Signal",
                    "originalTitle":null,"releaseYear":2024,"posterUrl":null,
                    "overview":"Two operators trace a signal across the coast.",
                    "genres":["Drama"],"runtimeMinutes":42}}
                """.formatted(series.path("id").asString()), series.toString(), true);
        var movie = api.save(MOVIE, 201);
        assertNotEquals(path(series), path(movie));
        assertEquals(98, movie.path("media").path("runtimeMinutes").intValue());
        provider = key -> { throw new CatalogException(CATALOG_UNAVAILABLE); };
        var active = api.progress(path(series), 1, 5);
        assertEquals(active, api.save(SERIES, 200));
        var items = api.list().path("items");
        assertEquals(2, items.size());
        assertEquals(movie, items.get(0));
        assertEquals(active, items.get(1));
        assertEquals(2, lookups.get());
        api.expectError("POST", "", OTHER, 503, "CATALOG_UNAVAILABLE");
        assertEquals(items, api.list().path("items"));
    }

    @Test
    void concurrentSavesCreateOneItemAndReturnTheWinner() throws Exception {
        var simultaneous = new CyclicBarrier(2);
        provider = key -> {
            try {
                simultaneous.await(5, TimeUnit.SECONDS);
            } catch (Exception ex) {
                throw new AssertionError(ex);
            }
            return details(key);
        };
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> api.send("POST", "", SERIES, "application/json"));
            var second = pool.submit(() -> api.send("POST", "", SERIES, "application/json"));
            var a = first.get(20, TimeUnit.SECONDS);
            var b = second.get(20, TimeUnit.SECONDS);
            assertEquals(2, lookups.get());
            assertEquals(200, Math.min(a.statusCode(), b.statusCode()));
            assertEquals(201, Math.max(a.statusCode(), b.statusCode()));
            JSONAssert.assertEquals(a.body(), b.body(), true);
            assertEquals(1, api.list().path("items").size());
            JSONAssert.assertEquals(a.body(), api.save(SERIES, 200).toString(), true);
            assertEquals(2, lookups.get());
        }
    }

    @Test
    void correctionChangesHighlightAndUndoPreservesProgress() throws Exception {
        String night = path(api.save(SERIES, 201));
        var paper = api.save(OTHER, 201);
        assertTrue(paper.path("media").path("runtimeMinutes").isNull());
        assertTrue(paper.path("media").path("genres").isEmpty());
        var first = api.progress(night, 1, 5);
        var second = api.progress(path(paper), 1, 2);
        assertEquals(second.get("id"), api.list().get("featuredItemId"));

        var corrected = api.progress(night, 1, 3);
        assertEquals("IN_PROGRESS", corrected.path("status").asString());
        assertEquals(3, corrected.at("/progress/episode").intValue());
        assertTrue(Instant.parse(corrected.at("/progress/updatedAt").asString())
                .isAfter(Instant.parse(first.at("/progress/updatedAt").asString())));
        assertEquals(corrected, api.progress(night, 1, 3));
        assertEquals(corrected, api.save(SERIES, 200));
        assertEquals(corrected.get("id"), api.list().get("featuredItemId"));
        var watched = api.move(night, "WATCHED");
        assertEquals("WATCHED", watched.path("status").asString());
        assertEquals(corrected.get("progress"), watched.get("progress"));
        assertEquals(watched, api.move(night, "WATCHED"));
        assertEquals(second.get("id"), api.list().get("featuredItemId"));
        api.request("DELETE", path(paper), null, 204);
        assertTrue(api.list().path("featuredItemId").isNull());
        assertEquals(corrected, api.move(night, "IN_PROGRESS"));
        assertEquals(corrected.get("progress"), api.move(night, "WATCHLIST").get("progress"));
        assertEquals(corrected, api.progress(night, 1, 3));
        assertEquals(corrected.get("id"), api.list().get("featuredItemId"));
    }

    @Test
    void rejectsInvalidEditsWithoutChangingTheItem() throws Exception {
        String movie = path(api.save(MOVIE, 201));
        var series = api.save(SERIES, 201);
        String night = path(series);
        var initial = api.list();
        var resume = """
                {"status":"IN_PROGRESS"}
                """;
        api.expectError("PATCH", night, resume, 422, "PROGRESS_REQUIRED");
        api.expectError("PATCH", movie, resume, 422, "SERIES_REQUIRED");
        api.expectError("PUT", movie + "/progress", """
                {"season":1,"episode":1}
                """, 422, "SERIES_REQUIRED");
        assertEquals(initial, api.list());
        assertEquals("WATCHED", api.move(movie, "WATCHED").path("status").asString());
        assertEquals("WATCHLIST", api.move(movie, "WATCHLIST").path("status").asString());
        api.progress(night, 1, 3);
        var saved = api.list();
        for (String invalid : new String[] {"{}", "{\"episode\":1}", "{\"season\":1}",
                "{\"season\":0,\"episode\":1}", "{\"season\":1,\"episode\":-1}",
                "{\"season\":1,\"episode\":0}", "{\"season\":null,\"episode\":3}",
                "{\"season\":true,\"episode\":3}", "{\"season\":1,\"episode\":\"3\"}",
                "{\"season\":1,\"episode\":1.5}", "{\"season\":1,\"episode\":2147483648}"}) {
            api.expectError("PUT", night + "/progress", invalid, 422, "INVALID_PROGRESS");
        }
        api.expectError("PUT", night + "/progress", """
                {"season":1,"episode":2,"updatedAt":"2025-01-01T10:00:00Z"}
                """, 400, "INVALID_REQUEST");
        api.expectError("PATCH", night, "{\"status\":\"UNKNOWN\"}", 400, "INVALID_REQUEST");
        assertEquals(saved, api.list());
    }

    @Test
    void requestValidationHappensBeforeLookupOrWrite() throws Exception {
        api.expectError("POST", "", REAL, 409, "SOURCE_MISMATCH");
        for (String invalid : new String[] {"{", "[]", "{}", SERIES + "{}",
                SERIES.replace("DEMO", "demo"), SERIES.replace("SERIES", "SHOW"),
                SERIES.replace("\"42\"", "42"), SERIES.replace("42", "042"),
                SERIES.replace("42", "0"), SERIES.replace("42", "1.5"),
                SERIES.replace("}", ",\"source\":\"DEMO\"}"), SERIES.replace("}", ",\"title\":\"Forged\"}")}) {
            api.expectError("POST", "", invalid, 400, "INVALID_REQUEST");
        }
        var unsupported = api.send("POST", "", SERIES, "text/plain");
        assertEquals(415, unsupported.statusCode());
        assertTrue(unsupported.body().contains("UNSUPPORTED_MEDIA_TYPE"));
        api.expectError("DELETE", "/1-1-1-1-1", null, 400, "INVALID_REQUEST");
        api.expectError("PATCH", "/broken", "{\"status\":\"WATCHED\"}", 400, "INVALID_REQUEST");
        assertEquals(0, lookups.get());
        assertTrue(api.list().path("items").isEmpty());
    }

    @Test
    void removingAndSavingAgainStartsFresh() throws Exception {
        var saved = api.save(SERIES, 201);
        var id = path(saved);
        api.progress(id, 2, 1);
        api.request("DELETE", id, null, 204);
        api.expectError("DELETE", id, null, 404, "ITEM_NOT_FOUND");
        api.expectError("PATCH", id, "{\"status\":\"WATCHED\"}", 404, "ITEM_NOT_FOUND");
        api.expectError("PUT", id + "/progress", "{\"season\":1,\"episode\":1}", 404, "ITEM_NOT_FOUND");
        assertTrue(api.list().path("items").isEmpty());
        var replacement = api.save(SERIES, 201);
        assertNotEquals(id, path(replacement));
        assertEquals("WATCHLIST", replacement.path("status").asString());
        assertTrue(replacement.path("progress").isNull());
    }

    @Test
    void exposesCatalogFailuresWithoutPartialWrites() throws Exception {
        provider = key -> { throw new CatalogException(MEDIA_NOT_FOUND); };
        api.expectError("POST", "", SERIES, 404, "MEDIA_NOT_FOUND");
        provider = key -> { throw new CatalogException(CATALOG_TIMEOUT); };
        api.expectError("POST", "", SERIES, 504, "CATALOG_TIMEOUT");
        provider = key -> { throw new CatalogException(CATALOG_RATE_LIMITED, 30); };
        var limited = api.send("POST", "", SERIES, "application/json");
        assertEquals(429, limited.statusCode());
        assertEquals("30", limited.headers().firstValue("Retry-After").orElseThrow());
        assertTrue(limited.body().contains("CATALOG_RATE_LIMITED"));
        provider = key -> { throw new IllegalStateException("Private upstream payload"); };
        var failure = api.save(SERIES, 500);
        assertEquals("INTERNAL_ERROR", failure.path("code").asString());
        assertFalse(failure.toString().contains("Private upstream payload"));
        assertTrue(api.list().path("items").isEmpty());
    }

    @Test
    void rollsBackMediaWhenMembershipInsertFails() throws Exception {
        sql("alter table library_items add constraint force_failure check (false)");
        try {
            api.expectError("POST", "", SERIES, 500, "INTERNAL_ERROR");
            try (var connection = db.createConnection(""); var query = connection.createStatement();
                 var rows = query.executeQuery("select count(*) from media")) {
                assertTrue(rows.next());
                assertEquals(0, rows.getLong(1));
            }
        } finally {
            sql("alter table library_items drop constraint force_failure");
        }
        assertTrue(api.list().path("items").isEmpty());
    }

    @Test
    void demoDuringCatalogOutageKeepsLocalEditsAndDeletions() throws Exception {
        var saved = api.save(SERIES, 201);
        try (var offline = new TestLibraryApi(db, "demo", key -> { throw new CatalogException(CATALOG_UNAVAILABLE); })) {
            offline.expectError("POST", "", MOVIE, 503, "CATALOG_UNAVAILABLE");
            var updated = offline.progress(path(saved), 2, 4);
            assertEquals(updated, offline.save(SERIES, 200));
            offline.request("DELETE", path(saved), null, 204);
        }
        try (var restarted = new TestLibraryApi(db, "demo", null)) {
            JSONAssert.assertEquals("""
                    {"items":[],"featuredItemId":null}
                    """, restarted.list().toString(), true);
        }
    }

    @Test
    void expiresOnlyOldMetadataOfflineAndRefreshesSavedDetailsWithoutChangingProgress() throws Exception {
        try (var realDb = database("cinetrack_real")) {
            realDb.start();
            JsonNode original;
            var old = new Catalog.Details("Cached title", "Original", 2024, "https://example.org/a.jpg",
                    "Cached synopsis", List.of("Drama"), 45);
            try (var real = new TestLibraryApi(realDb, "real", key -> old)) {
                var saved = real.save(REAL, 201);
                original = real.progress(path(saved), 2, 7);
                real.save(REAL.replace("SERIES", "MOVIE"), 201);
            }
            try (var connection = realDb.createConnection(""); var sql = connection.createStatement()) {
                assertEquals(2, sql.executeUpdate("""
                        update media set tmdb_cached_at = current_timestamp -
                            case media_type when 'SERIES' then interval '179 days' else interval '178 days' end
                        where tmdb_cached_at is not null
                        """));
            }
            JsonNode expired;
            try (var offline = new TestLibraryApi(realDb, "real", null)) {
                expired = offline.save(REAL, 200);
                JSONAssert.assertEquals("""
                        {"source":"TMDB","mediaType":"SERIES","externalId":"42","title":"Series #42",
                         "originalTitle":null,"releaseYear":null,"posterUrl":null,"overview":null,
                         "genres":[],"runtimeMinutes":null}
                        """, expired.get("media").toString(), true);
                assertEquals(original.get("progress"), expired.get("progress"));
                assertEquals(original.get("id"), offline.list().get("featuredItemId"));
                assertEquals("Cached title", offline.save(REAL.replace("SERIES", "MOVIE"), 200)
                        .at("/media/title").asString());
            }
            var calls = new AtomicInteger();
            try (var real = new TestLibraryApi(realDb, "real", key -> {
                assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                if (calls.getAndIncrement() == 0) {
                    throw new CatalogException(CATALOG_TIMEOUT);
                }
                return details(key);
            })) {
                String path = "/catalog/TMDB/SERIES/42";
                real.get(path, 504);
                assertEquals(expired, real.save(REAL, 200));
                var refreshed = real.get(path, 200);
                var saved = real.save(REAL, 200);
                assertEquals(refreshed.get("media"), saved.get("media"));
                assertEquals("Night Signal", saved.at("/media/title").asString());
                for (String field : List.of("id", "status", "addedAt", "progress")) {
                    assertEquals(original.get(field), saved.get(field));
                }
                real.get("/catalog/TMDB/SERIES/43", 200);
                assertEquals(2, real.list().get("items").size());
                try (var connection = realDb.createConnection(""); var sql = connection.createStatement();
                     var rows = sql.executeQuery("""
                             select count(*), count(tmdb_cached_at) from media
                             """)) {
                    assertTrue(rows.next());
                    assertEquals(2, rows.getLong(1));
                    assertEquals(2, rows.getLong(2));
                }
            }
        }
    }

    @Test
    void separateRealLibrarySurvivesRestartWithoutACatalog() throws Exception {
        var demo = api.save(SERIES, 201);
        try (var realDb = database("cinetrack_real")) {
            realDb.start();
            JsonNode corrected;
            try (var real = new TestLibraryApi(realDb, "real", LibraryIntegrationTests::details)) {
                assertTrue(real.list().path("items").isEmpty());
                real.expectError("POST", "", SERIES, 409, "SOURCE_MISMATCH");
                real.expectError("DELETE", path(demo), null, 404, "ITEM_NOT_FOUND");
                var item = real.save(REAL, 201);
                real.progress(path(item), 1, 5);
                corrected = real.progress(path(item), 1, 3);
            }
            try (var restarted = new TestLibraryApi(realDb, "real", null)) {
                assertEquals(corrected, restarted.save(REAL, 200));
                assertEquals(corrected, restarted.list().at("/items/0"));
                assertEquals(corrected.get("id"), restarted.list().get("featuredItemId"));
                restarted.expectError("POST", "", REAL.replace("42", "43"), 503, "CATALOG_UNCONFIGURED");
                assertEquals("WATCHED", restarted.move(path(corrected), "WATCHED").path("status").asString());
                restarted.request("DELETE", path(corrected), null, 204);
            }
        }
        assertEquals(demo, api.list().at("/items/0"));
    }
}
