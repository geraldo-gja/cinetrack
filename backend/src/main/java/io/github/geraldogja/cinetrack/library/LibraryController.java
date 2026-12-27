package io.github.geraldogja.cinetrack.library;

import java.util.Set;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.MediaKey;
import io.github.geraldogja.cinetrack.catalog.MediaKey.MediaType;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.INVALID_PROGRESS;
import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.INVALID_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@Profile("postgres")
@RequestMapping("/api/v1/library")
class LibraryController {

    private final LibraryService library;

    LibraryController(LibraryService library) {
        this.library = library;
    }

    @GetMapping
    LibraryView list() {
        return library.list();
    }

    @PostMapping(consumes = APPLICATION_JSON_VALUE)
    ResponseEntity<LibraryView.Item> save(@RequestBody JsonNode body) {
        checkFields(body, Set.of("source", "mediaType", "externalId"));
        var id = body.path("externalId");
        if (!id.isString() || !id.asString().matches("[1-9][0-9]*")) {
            throw new LibraryException(INVALID_REQUEST);
        }
        var key = new MediaKey(readEnum(body.path("source"), Source.class),
                readEnum(body.path("mediaType"), MediaType.class), id.asString());
        var result = library.save(key);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.item());
    }

    @PatchMapping(path = "/{itemId}", consumes = APPLICATION_JSON_VALUE)
    LibraryView.Item move(@PathVariable String itemId, @RequestBody JsonNode body) {
        checkFields(body, Set.of("status"));
        return library.move(uuid(itemId), readEnum(body.path("status"), Status.class));
    }

    @PutMapping(path = "/{itemId}/progress", consumes = APPLICATION_JSON_VALUE)
    LibraryView.Item progress(@PathVariable String itemId, @RequestBody JsonNode body) {
        checkFields(body, Set.of("season", "episode"));
        return library.setProgress(uuid(itemId), coordinate(body.path("season")), coordinate(body.path("episode")));
    }

    @DeleteMapping("/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String itemId) {
        library.remove(uuid(itemId));
    }

    private static UUID uuid(String value) {
        try {
            var id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Invalid and abbreviated UUIDs share the same contract error.
        }
        throw new LibraryException(INVALID_REQUEST);
    }

    private static void checkFields(JsonNode body, Set<String> allowed) {
        if (!body.isObject() || !allowed.containsAll(body.propertyNames())) {
            throw new LibraryException(INVALID_REQUEST);
        }
    }

    private static <E extends Enum<E>> E readEnum(JsonNode field, Class<E> type) {
        if (!field.isString()) {
            throw new LibraryException(INVALID_REQUEST);
        }
        try {
            return Enum.valueOf(type, field.asString());
        } catch (IllegalArgumentException ex) {
            throw new LibraryException(INVALID_REQUEST);
        }
    }

    private static int coordinate(JsonNode value) {
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < 1) {
            throw new LibraryException(INVALID_PROGRESS);
        }
        return value.intValue();
    }
}
