package io.github.geraldogja.cinetrack.library;

import io.github.geraldogja.cinetrack.catalog.CatalogException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Profile("postgres")
class LibraryErrors {

    record ErrorBody(String code, String message) {}

    @ExceptionHandler(LibraryException.class)
    ResponseEntity<ErrorBody> libraryError(LibraryException error) {
        var code = error.reason().name();
        return switch (error.reason()) {
            case INVALID_REQUEST -> invalidRequest();
            case ITEM_NOT_FOUND -> error(404, code, "This item is no longer in your library.");
            case SERIES_REQUIRED -> error(422, code, "Only series can be in progress or have episodes.");
            case PROGRESS_REQUIRED -> error(422, code, "Save a season and episode first.");
            case INVALID_PROGRESS -> error(422, code, "Season and episode must be positive integers.");
        };
    }

    @ExceptionHandler(CatalogException.class)
    ResponseEntity<ErrorBody> catalogError(CatalogException error) {
        var code = error.reason().name();
        return switch (error.reason()) {
            case INVALID_REQUEST -> invalidRequest();
            case SOURCE_MISMATCH -> error(409, code, "Select a title from the active catalog.");
            case MEDIA_NOT_FOUND -> error(404, code, "This title is unavailable.");
            case CATALOG_UNCONFIGURED -> error(503, code, "The real catalog is not configured.");
            case CATALOG_UNAVAILABLE -> error(503, code, "The catalog is unavailable. Try again later.");
            case CATALOG_TIMEOUT -> error(504, code, "The catalog timed out. Try again.");
            case CATALOG_RATE_LIMITED -> {
                var response = ResponseEntity.status(429);
                if (error.retryAfterSeconds() != null && error.retryAfterSeconds() > 0) {
                    response.header(HttpHeaders.RETRY_AFTER, error.retryAfterSeconds().toString());
                }
                yield response.body(new ErrorBody(code, "Too many catalog requests. Try again later."));
            }
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorBody> invalidRequest() {
        return error(400, "INVALID_REQUEST", "Check the request fields and values.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ErrorBody> unsupportedBody() {
        return error(415, "UNSUPPORTED_MEDIA_TYPE", "Send a JSON body.");
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ErrorBody> internalError(RuntimeException failure) {
        if (failure instanceof ErrorResponse) {
            throw failure;
        }
        // Never echo SQL, credentials or provider replies from an exception message.
        System.getLogger(LibraryErrors.class.getName()).log(System.Logger.Level.ERROR,
                "API request failed: {0}", failure.getClass().getName());
        return error(500, "INTERNAL_ERROR", "Unable to complete the request. Try again.");
    }

    private static ResponseEntity<ErrorBody> error(int status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorBody(code, message));
    }
}
