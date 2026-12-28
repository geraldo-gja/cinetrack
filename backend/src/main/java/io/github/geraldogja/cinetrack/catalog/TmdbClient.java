package io.github.geraldogja.cinetrack.catalog;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.*;

final class TmdbClient implements AutoCloseable {

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final URI base;
    private final String token;
    private final ObjectMapper json;
    private final Duration timeout;

    TmdbClient(URI base, String token, ObjectMapper json, Duration timeout) {
        this.base = base;
        this.token = token;
        this.json = json;
        this.timeout = timeout;
    }

    JsonNode search(String query, int page) {
        return get("search/multi?language=en-US&include_adult=false&page=" + page
                + "&query=" + URLEncoder.encode(query, StandardCharsets.UTF_8), false);
    }

    JsonNode details(MediaKey key) {
        var path = key.mediaType() == MediaKey.MediaType.MOVIE ? "movie/" : "tv/";
        return get(path + key.externalId() + "?language=en-US", true);
    }

    private JsonNode get(String path, boolean details) {
        var request = HttpRequest.newBuilder(base.resolve(path))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + token)
                .header("User-Agent", "CineTrack/0.1")
                .timeout(timeout)
                .build();
        var response = send(request);
        return switch (response.statusCode()) {
            case 200 -> parse(response.body());
            case 404 -> throw new CatalogException(details ? MEDIA_NOT_FOUND : CATALOG_UNAVAILABLE);
            case 429 -> throw new CatalogException(CATALOG_RATE_LIMITED, retryAfter(response));
            case 408, 504 -> throw new CatalogException(CATALOG_TIMEOUT);
            default -> throw new CatalogException(CATALOG_UNAVAILABLE);
        };
    }

    private HttpResponse<byte[]> send(HttpRequest request) {
        // Bound the entire exchange, including a stalled response body.
        var pending = http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            return pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            pending.cancel(true);
            throw new CatalogException(CATALOG_TIMEOUT);
        } catch (InterruptedException ex) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new CatalogException(CATALOG_UNAVAILABLE);
        } catch (ExecutionException ex) {
            throw new CatalogException(ex.getCause() instanceof HttpTimeoutException
                    ? CATALOG_TIMEOUT : CATALOG_UNAVAILABLE);
        }
    }

    private JsonNode parse(byte[] body) {
        try {
            var root = json.readTree(body);
            if (root == null || !root.isObject()) {
                throw new CatalogException(CATALOG_UNAVAILABLE);
            }
            return root;
        } catch (JacksonException ex) {
            throw new CatalogException(CATALOG_UNAVAILABLE);
        }
    }

    private static Integer retryAfter(HttpResponse<?> response) {
        try {
            int seconds = Integer.parseInt(response.headers().firstValue("Retry-After").orElse("0"));
            return seconds > 0 ? seconds : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public void close() {
        http.close();
    }
}
