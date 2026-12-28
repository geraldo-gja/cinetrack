package io.github.geraldogja.cinetrack.catalog;

public record MediaKey(Source source, MediaType mediaType, String externalId) {

    public MediaKey {
        if (externalId == null || !externalId.matches("[1-9][0-9]*")) {
            throw new CatalogException(CatalogException.Reason.INVALID_REQUEST);
        }
    }

    public enum Source { DEMO, TMDB }

    public enum MediaType { MOVIE, SERIES }
}
