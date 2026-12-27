package io.github.geraldogja.cinetrack.library;

class LibraryException extends RuntimeException {

    enum Reason {
        INVALID_REQUEST, ITEM_NOT_FOUND, SOURCE_MISMATCH, SERIES_REQUIRED, PROGRESS_REQUIRED, INVALID_PROGRESS
    }

    private final Reason reason;

    LibraryException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    Reason reason() {
        return reason;
    }
}
