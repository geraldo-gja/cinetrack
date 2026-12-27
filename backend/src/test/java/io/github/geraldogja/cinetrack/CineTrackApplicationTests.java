package io.github.geraldogja.cinetrack;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CineTrackApplicationTests {

    @LocalServerPort
    private int port;

    @Test
    void healthReportsOnlyTheStatus() throws Exception {
        var response = get("/actuator/health");

        assertEquals(200, response.statusCode());
        JSONAssert.assertEquals("{\"status\":\"UP\"}", response.body(), true);
    }

    @Test
    void environmentIsNotExposed() throws Exception {
        assertEquals(404, get("/actuator/env").statusCode());
    }

    @Test
    void libraryIsDisabledInStandaloneMode() throws Exception {
        assertEquals(404, get("/api/v1/library").statusCode());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(5))
                .build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
