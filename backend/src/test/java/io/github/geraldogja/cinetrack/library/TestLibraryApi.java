package io.github.geraldogja.cinetrack.library;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import io.github.geraldogja.cinetrack.CineTrackApplication;
import io.github.geraldogja.cinetrack.catalog.Catalog;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

final class TestLibraryApi implements AutoCloseable {

    private final ConfigurableApplicationContext context;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final String base;

    TestLibraryApi(PostgreSQLContainer db, String mode, Catalog catalog) {
        var builder = new SpringApplicationBuilder(CineTrackApplication.class);
        if (catalog != null) {
            builder.initializers(ctx -> ctx.getBeanFactory().registerSingleton("testCatalog", catalog));
        }
        context = builder.run("--spring.profiles.active=postgres", "--server.port=0",
                "--server.address=127.0.0.1", "--cinetrack.mode=" + mode,
                "--spring.datasource.url=" + db.getJdbcUrl(),
                "--spring.datasource.username=" + db.getUsername(),
                "--spring.datasource.password=" + db.getPassword());
        base = "http://127.0.0.1:" + context.getEnvironment().getRequiredProperty("local.server.port")
                + "/api/v1/library";
    }

    HttpResponse<String> send(String method, String path, String body, String contentType)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(15));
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
