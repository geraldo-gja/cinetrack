package io.github.geraldogja.cinetrack.catalog;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.MEDIA_NOT_FOUND;
import static io.github.geraldogja.cinetrack.catalog.MediaKey.Source.DEMO;

@Component
@Profile("postgres")
@ConditionalOnProperty(name = "cinetrack.mode", havingValue = "demo", matchIfMissing = true)
class DemoCatalog implements Catalog {

    private static final int PAGE_SIZE = 4;
    private final DemoMediaRepository media;

    DemoCatalog(DemoMediaRepository media) {
        this.media = media;
    }

    @Override
    public Details lookup(MediaKey key) {
        return media.findBySourceAndMediaTypeAndExternalId(DEMO, key.mediaType(), key.externalId())
                .map(Media::details)
                .orElseThrow(() -> new CatalogException(MEDIA_NOT_FOUND));
    }

    @Override
    public Page search(String query, int page) {
        var matches = media.search(DEMO, query);
        long offset = (page - 1L) * PAGE_SIZE;
        var results = matches.stream().skip(offset).limit(PAGE_SIZE).map(Media::view).toList();
        return new Page(offset + PAGE_SIZE < matches.size(), results);
    }
}
