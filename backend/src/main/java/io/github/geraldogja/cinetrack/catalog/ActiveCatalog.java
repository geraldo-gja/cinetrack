package io.github.geraldogja.cinetrack.catalog;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import io.github.geraldogja.cinetrack.library.LibraryMembership;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.CATALOG_UNAVAILABLE;
import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.CATALOG_UNCONFIGURED;
import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.SOURCE_MISMATCH;

@Service
@Profile("postgres")
public class ActiveCatalog {

    enum Mode { DEMO, REAL }

    record Hit(MediaView media, UUID libraryItemId) {}
    record SearchPage(int page, boolean hasNext, List<Hit> results) {}

    private final Mode mode;
    private final Optional<Catalog> provider;
    private final LibraryMembership membership;

    ActiveCatalog(@Value("${cinetrack.mode:demo}") Mode mode, Optional<Catalog> provider, LibraryMembership membership) {
        this.mode = mode;
        this.provider = provider;
        this.membership = membership;
    }

    Mode mode() {
        return mode;
    }

    boolean configured() {
        return provider.isPresent();
    }

    public Source source() {
        return mode == Mode.DEMO ? Source.DEMO : Source.TMDB;
    }

    public void checkSource(MediaKey key) {
        if (key.source() != source()) {
            throw new CatalogException(SOURCE_MISMATCH);
        }
    }

    public Catalog.Details lookup(MediaKey key) {
        checkSource(key);
        return requireProvider().lookup(key);
    }

    Hit details(MediaKey key) {
        var media = MediaView.of(key, lookup(key));
        return withMembership(List.of(media)).getFirst();
    }

    SearchPage search(String query, int page) {
        var result = requireProvider().search(query, page);
        return new SearchPage(page, result.hasNext(), withMembership(result.results()));
    }

    private List<Hit> withMembership(List<MediaView> results) {
        if (results.isEmpty()) {
            return List.of();
        }
        // Fetch membership once per page. A movie and a series may share an external ID.
        var ids = results.stream().map(MediaView::externalId).collect(Collectors.toSet());
        var saved = membership.findSaved(source(), ids).stream().collect(Collectors.toMap(
                entry -> new MediaKey(source(), entry.mediaType(), entry.externalId()),
                LibraryMembership.Entry::itemId));
        return results.stream().map(media -> new Hit(media, saved.get(media.key()))).toList();
    }

    private Catalog requireProvider() {
        return provider.orElseThrow(() -> new CatalogException(
                mode == Mode.DEMO ? CATALOG_UNAVAILABLE : CATALOG_UNCONFIGURED));
    }
}
