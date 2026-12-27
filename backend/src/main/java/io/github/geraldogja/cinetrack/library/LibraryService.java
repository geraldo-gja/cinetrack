package io.github.geraldogja.cinetrack.library;

import java.util.Optional;
import java.util.UUID;

import io.github.geraldogja.cinetrack.catalog.Catalog;
import io.github.geraldogja.cinetrack.catalog.CatalogException;
import io.github.geraldogja.cinetrack.catalog.MediaKey;
import io.github.geraldogja.cinetrack.catalog.MediaKey.Source;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.CATALOG_UNAVAILABLE;
import static io.github.geraldogja.cinetrack.catalog.CatalogException.Reason.CATALOG_UNCONFIGURED;
import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.ITEM_NOT_FOUND;
import static io.github.geraldogja.cinetrack.library.LibraryException.Reason.SOURCE_MISMATCH;

@Service
@Profile("postgres")
class LibraryService {

    enum Mode { DEMO, REAL }

    record SaveResult(LibraryView.Item item, boolean created) {}

    private final LibraryRepository repository;
    private final TransactionTemplate transactions;
    private final Source source;
    private final Optional<Catalog> catalog;

    LibraryService(LibraryRepository repository, TransactionTemplate transactions,
                   @Value("${cinetrack.mode:demo}") Mode mode, Optional<Catalog> catalog) {
        this.repository = repository;
        this.transactions = transactions;
        this.source = mode == Mode.DEMO ? Source.DEMO : Source.TMDB;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public LibraryView list() {
        return LibraryView.from(repository.list(source).stream().map(LibraryItem::view).toList());
    }

    public SaveResult save(MediaKey key) {
        if (key.source() != source) {
            throw new LibraryException(SOURCE_MISMATCH);
        }
        var existing = find(key);
        if (existing.isPresent()) {
            return new SaveResult(existing.get(), false);
        }

        // A provider lookup must never hold a connection or a write lock.
        var provider = catalog.orElseThrow(() -> new CatalogException(
                source == Source.DEMO ? CATALOG_UNAVAILABLE : CATALOG_UNCONFIGURED));
        var details = provider.lookup(key);
        return transactions.execute(status -> insert(key, details));
    }

    private SaveResult insert(MediaKey key, Catalog.Details details) {
        String type = key.mediaType().name();
        repository.insertMedia(source.name(), type, key.externalId(), details.title(), details.originalTitle(),
                details.releaseYear(), details.posterUrl(), details.overview(),
                details.genres().toArray(String[]::new), details.runtimeMinutes());
        int inserted = repository.insertItem(source.name(), type, key.externalId());
        // A separate READ COMMITTED statement can see the winner of a concurrent insert.
        return new SaveResult(find(key).orElseThrow(), inserted == 1);
    }

    private Optional<LibraryView.Item> find(MediaKey key) {
        return repository.findByKey(source, key.mediaType(), key.externalId()).map(LibraryItem::view);
    }

    @Transactional
    public LibraryView.Item move(UUID id, Status target) {
        var item = lock(id);
        item.moveTo(target);
        return item.view();
    }

    @Transactional
    public LibraryView.Item setProgress(UUID id, int season, int episode) {
        var item = lock(id);
        item.setProgress(season, episode);
        return item.view();
    }

    @Transactional
    public void remove(UUID id) {
        repository.delete(lock(id));
    }

    private LibraryItem lock(UUID id) {
        return repository.lockItem(id, source).orElseThrow(() -> new LibraryException(ITEM_NOT_FOUND));
    }
}
