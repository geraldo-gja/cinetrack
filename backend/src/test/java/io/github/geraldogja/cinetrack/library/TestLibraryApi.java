package io.github.geraldogja.cinetrack.library;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.Function;

import io.github.geraldogja.cinetrack.CineTrackApplication;
import io.github.geraldogja.cinetrack.catalog.Catalog;
import io.github.geraldogja.cinetrack.catalog.MediaKey;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

final class TestLibraryApi implements AutoCloseable {

    private final ConfigurableApplicationContext context;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final String base;

    TestLibraryApi(PostgreSQLContainer db, String mode, Function<MediaKey, Catalog.Details> catalog) {
        this(db, mode, catalog, "build/test-posters", "latest");
    }

    TestLibraryApi(PostgreSQLContainer db, String mode, Function<MediaKey, Catalog.Details> catalog,
                   String posterDirectory, String migrationTarget) {
        var builder = new SpringApplicationBuilder(CineTrackApplication.class);
        if (catalog != null) {
            var stub = new Catalog() {
                public Details lookup(MediaKey key) {
                    return catalog.apply(key);
                }

                public Page search(String query, int page) {
                    throw new AssertionError("Saving a title must not issue a search");
                }
            };
            builder.initializers(ctx -> ((GenericApplicationContext) ctx).registerBean(
                    "testCatalog", Catalog.class, () -> stub, definition -> definition.setPrimary(true)));
        }
        context = builder.run("--spring.profiles.active=postgres", "--server.port=0",
                "--cinetrack.demo.posters=" + posterDirectory,
                "--spring.flyway.target=" + migrationTarget,
                "--server.address=127.0.0.1", "--cinetrack.mode=" + mode, "--tmdb.read.access.token=",
                "--spring.datasource.url=" + db.getJdbcUrl(),
                "--spring.datasource.username=" + db.getUsername(),
                "--spring.datasource.password=" + db.getPassword());
        base = "http://127.0.0.1:" + context.getEnvironment().getRequiredProperty("local.server.port")
                + "/api/v1";
    }

    HttpResponse<String> send(String method, String path, String body, String contentType)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(base + "/library" + path)).timeout(Duration.ofSeconds(15));
        if (body != null) {
            request.header("Content-Type", contentType).method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    JsonNode request(String method, String path, String body, int expected) throws Exception {
        var response = send(method, path, body, "application/json");
        assertEquals(expected, response.statusCode(), () -> method + " " + path + " " + response.body());
        if (expected == 204) {
            assertEquals("", response.body());
            return null;
        }
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        return json.readTree(response.body());
    }

    void expectError(String method, String path, String body, int status, String code) throws Exception {
        var error = request(method, path, body, status);
        assertEquals(code, error.path("code").asString());
        assertFalse(error.path("message").asString().isBlank());
        assertEquals(2, error.size());
    }

    JsonNode list() throws Exception {
        return request("GET", "", null, 200);
    }

    HttpResponse<String> fetch(String path, int expected) throws Exception {
        var uri = URI.create(base).resolve(path);
        assertEquals(URI.create(base).getAuthority(), uri.getAuthority());
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(expected, response.statusCode(), () -> path + " " + response.body());
        return response;
    }

    JsonNode get(String path, int expected) throws Exception {
        return json.readTree(fetch("/api/v1" + path, expected).body());
    }

    JsonNode save(String key, int expected) throws Exception {
        return request("POST", "", key, expected);
    }

    JsonNode progress(String path, int season, int episode) throws Exception {
        String body = """
                {"season":%d,"episode":%d}
                """.formatted(season, episode);
        return request("PUT", path + "/progress", body, 200);
    }

    JsonNode move(String path, String state) throws Exception {
        return request("PATCH", path, "{\"status\":\"" + state + "\"}", 200);
    }

    @Override
    public void close() {
        client.close();
        context.close();
    }
}
