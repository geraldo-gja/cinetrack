package io.github.geraldogja.cinetrack.catalog;

public record MediaKey(Source source, MediaType mediaType, String externalId) {

    public enum Source { DEMO, TMDB }

    public enum MediaType { MOVIE, SERIES }
}
