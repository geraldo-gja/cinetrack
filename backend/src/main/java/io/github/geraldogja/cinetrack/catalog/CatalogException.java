package io.github.geraldogja.cinetrack.catalog;

public class CatalogException extends RuntimeException {

    public enum Reason {
        INVALID_REQUEST, SOURCE_MISMATCH,
        MEDIA_NOT_FOUND, CATALOG_RATE_LIMITED, CATALOG_UNCONFIGURED, CATALOG_UNAVAILABLE, CATALOG_TIMEOUT
    }

    private final Reason reason;
    private final Integer retryAfterSeconds;

    public CatalogException(Reason reason) {
        this(reason, null);
    }

    public CatalogException(Reason reason, Integer retryAfterSeconds) {
        super(reason.name());
        this.reason = reason;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public Reason reason() {
        return reason;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
