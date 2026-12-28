package io.github.geraldogja.cinetrack.catalog;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.*;
import static io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType.*;
import static io.github.geraldogja.cinetrack.catalog.MediaKey.Source.TMDB;
import static org.junit.jupiter.api.Assertions.*;

class TmdbCatalogTests {

    private static final MediaKey MOVIE_KEY = new MediaKey(TMDB, MOVIE, "42");
    private static final MediaKey SERIES_KEY = new MediaKey(TMDB, SERIES, "42");

    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer server;
    private URI base;
    private TmdbClient client;
    private Catalog catalog;
    private volatile URI request;
    private volatile int status = 200;
    private volatile String retryAfter;
    private volatile String body = "{}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/3/", this::respond);
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/3/");
        client = new TmdbClient(base, "test-only", new ObjectMapper(), Duration.ofSeconds(3));
        catalog = new TmdbCatalog(client);
    }

    private void respond(HttpExchange exchange) throws IOException {
        try (exchange) {
            request = exchange.getRequestURI();
            calls.incrementAndGet();
            if (!"Bearer test-only".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(401, -1);
                return;
            }
            if (retryAfter != null) {
                exchange.getResponseHeaders().set("Retry-After", retryAfter);
            }
            if (status == 302) {
                exchange.getResponseHeaders().set("Location", base.resolve("other").toString());
            }
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, data.length);
            exchange.getResponseBody().write(data);
        }
    }

    @AfterEach
    void stop() {
        server.stop(0);
        client.close();
    }

    @Test
    void searchesOncePerPageWithoutPeopleOrCollisions() {
        body = """
                {"total_pages":3,"results":[
                  {"media_type":"tv","id":42,"name":"Signal","original_name":"Sinal",
                   "first_air_date":"2024-05-01","overview":"  ","poster_path":null},
                  {"media_type":"person","id":43,"name":"Some Person"},
                  {"media_type":"movie","id":42,"title":"Signal","release_date":"2018-01-02",
                   "original_title":"Signal","overview":"A late call.","poster_path":"/cover_1.jpg"}]}
                """;
        var page = catalog.search("A+B & café?", 2);
        assertEquals("/3/search/multi", request.getPath());
        assertTrue(request.getRawQuery().contains("query=A%2BB+%26+caf%C3%A9%3F"));
        assertTrue(request.getRawQuery().contains("page=2"));
        assertTrue(request.getRawQuery().contains("include_adult=false"));
        assertFalse(request.toString().contains("test-only"));
        assertEquals(1, calls.get());
        assertTrue(page.hasNext());
        assertEquals(List.of(SERIES_KEY, MOVIE_KEY), page.results().stream().map(MediaView::key).toList());
        var series = page.results().getFirst();
        assertNull(series.posterUrl());
        assertNull(series.overview());
        assertEquals(2024, series.releaseYear());
        assertEquals("Sinal", series.originalTitle());
        var movie = page.results().getLast();
        assertEquals("https://image.tmdb.org/t/p/w500/cover_1.jpg", movie.posterUrl());
        assertEquals(2018, movie.releaseYear());
        assertEquals("A late call.", movie.overview());
        assertEquals(series.title(), movie.title());
    }

    @Test
    void keepsPaginationAcrossEmptyPagesAndStopsAtTheProviderLimit() {
        body = """
                {"total_pages":501,"results":[{"media_type":"person"}]}
                """;
        assertEquals(new Catalog.Page(true, List.of()), catalog.search("signal", 1));
        assertEquals(new Catalog.Page(false, List.of()), catalog.search("signal", 500));
        assertEquals(new Catalog.Page(false, List.of()), catalog.search("signal", 501));
        assertEquals(2, calls.get());
        body = """
                {"total_pages":0,"results":[]}
                """;
        assertEquals(new Catalog.Page(false, List.of()), catalog.search("missing", 1));
    }

    @Test
    void loadsTypedDetailsAndNormalizesGenresAndEpisodeLengths() {
        body = """
                {"id":42,"name":"Signal","episode_run_time":[44,0,45,null,-1,50.5],
                 "genres":[{"name":" Drama "},{"name":"Drama"},{"name":"Comedy"},{}]}
                """;
        var series = catalog.lookup(SERIES_KEY);
        assertEquals("/3/tv/42", request.getPath());
        assertEquals(List.of("Drama", "Comedy"), series.genres());
        assertEquals(45, series.runtimeMinutes());
        body = """
                {"id":42,"title":"Signal","runtime":101,"release_date":"2019-02-30",
                 "poster_path":"//other.example/poster.jpg"}
                """;
        var movie = catalog.lookup(MOVIE_KEY);
        assertEquals("/3/movie/42", request.getPath());
        assertEquals(101, movie.runtimeMinutes());
        assertNull(movie.releaseYear());
        assertNull(movie.posterUrl());
        assertTrue(movie.genres().isEmpty());
        body = """
                {"id":42,"name":"Signal"}
                """;
        assertNull(catalog.lookup(SERIES_KEY).runtimeMinutes());
    }

    @Test
    void rejectsMalformedRepliesAndUnrelatedTitles() {
        for (String invalid : List.of("not json", "null", "{}", "{\"id\":10,\"title\":\"Wrong\"}",
                "{\"id\":42,\"title\":\" \"}")) {
            body = invalid;
            assertEquals(CATALOG_UNAVAILABLE, failure().reason());
        }
        body = """
                {"total_pages":1,"results":[{"media_type":"movie","id":-1}]}
                """;
        assertEquals(CATALOG_UNAVAILABLE, assertThrows(CatalogException.class,
                () -> catalog.search("signal", 1)).reason());
    }

    @Test
    void exposesOnlySafeErrorCodesAndNumericRetryDelays() {
        status = 429;
        retryAfter = "17";
        body = "private upstream response";
        var limited = failure();
        assertEquals(CATALOG_RATE_LIMITED, limited.reason());
        assertEquals(17, limited.retryAfterSeconds());
        assertEquals("CATALOG_RATE_LIMITED", limited.getMessage());
        retryAfter = "unknown";
        assertNull(failure().retryAfterSeconds());
        status = 404;
        assertEquals(MEDIA_NOT_FOUND, failure().reason());
        status = 504;
        assertEquals(CATALOG_TIMEOUT, failure().reason());
        for (int unavailable : List.of(401, 403, 500, 503, 302)) {
            status = unavailable;
            assertEquals(CATALOG_UNAVAILABLE, failure().reason());
        }
        assertEquals(9, calls.get());
    }

    private CatalogException failure() {
        return assertThrows(CatalogException.class, () -> catalog.lookup(MOVIE_KEY));
    }

    @Test
    void timesOutEvenWhenHeadersArriveBeforeTheBody() {
        server.createContext("/slow/", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 8);
                exchange.getResponseBody().flush();
                Thread.sleep(1000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });
        try (var slow = new TmdbClient(base.resolve("/slow/"), "test-only", new ObjectMapper(),
                Duration.ofMillis(200))) {
            var failure = assertThrows(CatalogException.class,
                    () -> new TmdbCatalog(slow).search("signal", 1));
            assertEquals(CATALOG_TIMEOUT, failure.reason());
        }
    }
}
