export interface Media {
  title: string;
  mediaType: 'MOVIE' | 'SERIES';
  releaseYear: number | null;
  posterUrl: string | null;
  overview: string | null;
}

function isPoster(value: unknown): boolean {
  return (
    value === null ||
    (typeof value === 'string' &&
      /^(?:\/demo\/posters\/|https:\/\/image\.tmdb\.org\/t\/p\/w\d+\/)[\w-]+\.(jpg|jpeg|png|webp)$/.test(
        value,
      ))
  );
}

export function isMedia(value: unknown): value is Media {
  return (
    typeof value === 'object' &&
    value !== null &&
    'title' in value &&
    typeof value.title === 'string' &&
    value.title.trim().length > 0 &&
    'mediaType' in value &&
    (value.mediaType === 'MOVIE' || value.mediaType === 'SERIES') &&
    'releaseYear' in value &&
    (value.releaseYear === null || Number.isInteger(value.releaseYear)) &&
    'posterUrl' in value &&
    isPoster(value.posterUrl) &&
    'overview' in value &&
    (value.overview === null || typeof value.overview === 'string')
  );
}

export interface CatalogMedia extends Media {
  source: 'DEMO' | 'TMDB';
  externalId: string;
  genres: string[];
  runtimeMinutes: number | null;
}

export interface CatalogHit {
  media: CatalogMedia;
  libraryItemId: string | null;
}

export function mediaKey({ source, mediaType, externalId }: CatalogMedia) {
  return source + '/' + mediaType + '/' + externalId;
}

export function isCatalogMedia(media: unknown): media is CatalogMedia {
  return (
    isMedia(media) &&
    'source' in media &&
    (media.source === 'DEMO' || media.source === 'TMDB') &&
    'externalId' in media &&
    typeof media.externalId === 'string' &&
    /^[1-9]\d*$/.test(media.externalId) &&
    'genres' in media &&
    Array.isArray(media.genres) &&
    media.genres.every((genre) => typeof genre === 'string' && genre.trim().length > 0) &&
    'runtimeMinutes' in media &&
    (media.runtimeMinutes === null ||
      (typeof media.runtimeMinutes === 'number' &&
        Number.isInteger(media.runtimeMinutes) &&
        media.runtimeMinutes > 0))
  );
}
