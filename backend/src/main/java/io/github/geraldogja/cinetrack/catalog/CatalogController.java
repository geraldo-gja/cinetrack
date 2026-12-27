package io.github.geraldogja.cinetrack.catalog;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.INVALID_REQUEST;

@RestController
@Profile("postgres")
@RequestMapping("/api/v1")
class CatalogController {

    record Config(ActiveCatalog.Mode mode, String catalog) {}

    private final ActiveCatalog catalog;

    CatalogController(ActiveCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/config")
    Config config() {
        return new Config(catalog.mode(), catalog.configured() ? "CONFIGURED" : "UNCONFIGURED");
    }

    @GetMapping("/catalog/search")
    ActiveCatalog.SearchPage search(@RequestParam(required = false) String q,
                                    @RequestParam(required = false) String page) {
        if (q == null || q.isBlank()) {
            throw new CatalogException(INVALID_REQUEST);
        }
        int number = page == null ? 1 : pageNumber(page);
        return catalog.search(q.strip(), number);
    }

    @GetMapping("/catalog/{source}/{mediaType}/{externalId}")
    ActiveCatalog.Hit details(@PathVariable String source, @PathVariable String mediaType,
                              @PathVariable String externalId) {
        MediaKey key;
        try {
            key = new MediaKey(MediaKey.Source.valueOf(source), MediaKey.MediaType.valueOf(mediaType), externalId);
        } catch (IllegalArgumentException ex) {
            throw new CatalogException(INVALID_REQUEST);
        }
        return catalog.details(key);
    }

    private static int pageNumber(String value) {
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Invalid and overflowing page numbers share the same response.
        }
        throw new CatalogException(INVALID_REQUEST);
    }
}
