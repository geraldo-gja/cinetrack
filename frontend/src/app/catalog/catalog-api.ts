import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { map } from 'rxjs';
import { CatalogHit, CatalogMedia, isCatalogMedia, mediaKey } from './media.model';
import { SearchQuery } from './search-query';

function isHit(value: unknown): value is CatalogHit {
  return (
    typeof value === 'object' &&
    value !== null &&
    'media' in value &&
    isCatalogMedia(value.media) &&
    'libraryItemId' in value &&
    (value.libraryItemId === null ||
      (typeof value.libraryItemId === 'string' && value.libraryItemId.length > 0))
  );
}

export function catalogError(error: unknown) {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 429) return 'Too many requests. Please wait a moment.';
    if (error.error?.code === 'CATALOG_UNCONFIGURED')
      return 'TMDB is not configured on the server.';
  }
  return 'The catalog is unavailable. Check your connection.';
}

@Service()
export class CatalogApi {
  private readonly http = inject(HttpClient);

  search({ q, page }: SearchQuery) {
    return this.http
      .get<unknown>('/api/v1/catalog/search', { params: { q, page }, timeout: 10000 })
      .pipe(
        map((data) => {
          if (
            typeof data !== 'object' ||
            data === null ||
            !('page' in data) ||
            data.page !== page ||
            !('hasNext' in data) ||
            typeof data.hasNext !== 'boolean' ||
            !('results' in data) ||
            !Array.isArray(data.results) ||
            !data.results.every(isHit)
          ) {
            throw new Error('Invalid search page');
          }
          return { results: data.results, hasNext: data.hasNext };
        }),
      );
  }

  details(media: CatalogMedia) {
    const key = mediaKey(media);
    return this.http.get<unknown>('/api/v1/catalog/' + key, { timeout: 10000 }).pipe(
      map((hit) => {
        if (!isHit(hit) || mediaKey(hit.media) !== key) throw new Error('Invalid catalog details');
        return hit;
      }),
    );
  }
}
