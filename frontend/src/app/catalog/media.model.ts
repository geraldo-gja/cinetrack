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
