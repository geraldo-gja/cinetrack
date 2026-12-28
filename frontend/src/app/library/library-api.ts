import { HttpClient } from '@angular/common/http';
import { inject, Service, signal } from '@angular/core';
import { forkJoin, map, Subject } from 'rxjs';
import { CatalogHit, isCatalogMedia, mediaKey, isMedia, Media } from '../catalog/media.model';
import { isProgress, Progress } from '../progress/progress.model';

export interface LibraryItem {
  id: string;
  media: Media;
  status: 'WATCHLIST' | 'WATCHED' | 'IN_PROGRESS';
  progress: Progress | null;
}

function isItem(value: unknown): value is LibraryItem {
  return (
    typeof value === 'object' &&
    value !== null &&
    'id' in value &&
    typeof value.id === 'string' &&
    value.id.length > 0 &&
    'media' in value &&
    isMedia(value.media) &&
    'status' in value &&
    'progress' in value &&
    (value.status === 'WATCHLIST' ||
      value.status === 'WATCHED' ||
      value.status === 'IN_PROGRESS') &&
    (value.progress === null
      ? value.status !== 'IN_PROGRESS'
      : value.media.mediaType === 'SERIES' && isProgress(value.progress))
  );
}

function parseLibrary(data: unknown) {
  if (
    typeof data !== 'object' ||
    data === null ||
    !('items' in data) ||
    !Array.isArray(data.items) ||
    !data.items.every(isItem) ||
    !('featuredItemId' in data)
  ) {
    throw new Error('Invalid library response');
  }
  const { items, featuredItemId } = data;
  const featured = items.find((item) => item.id === featuredItemId);
  if (featuredItemId !== null && featured?.status !== 'IN_PROGRESS') {
    throw new Error('Invalid featured series');
  }
  return { items, featured };
}

function parseMode(data: unknown) {
  if (
    typeof data !== 'object' ||
    data === null ||
    !('mode' in data) ||
    (data.mode !== 'DEMO' && data.mode !== 'REAL')
  ) {
    throw new Error('Invalid mode');
  }
  return data.mode;
}

@Service()
export class LibraryApi {
  private readonly http = inject(HttpClient);
  private readonly saves = signal(new Map<string, 'saving' | 'saved' | 'error'>());
  private readonly saved = new Subject<void>();
  readonly changes = this.saved.asObservable();

  saveState(hit: CatalogHit) {
    return hit.libraryItemId ? 'saved' : this.saves().get(mediaKey(hit.media));
  }

  save(hit: CatalogHit) {
    const state = this.saveState(hit);
    if (state === 'saved' || state === 'saving') return;

    // Both the result and its dialog share the write, even if the user navigates away.
    const { source, mediaType, externalId } = hit.media;
    const key = mediaKey(hit.media);
    const update = (status: 'saving' | 'saved' | 'error') =>
      this.saves.update((states) => new Map(states).set(key, status));
    update('saving');
    this.http
      .post<unknown>('/api/v1/library', { source, mediaType, externalId }, { timeout: 10000 })
      .pipe(
        map((item) => {
          if (!isItem(item) || !isCatalogMedia(item.media) || mediaKey(item.media) !== key) {
            throw new Error('Invalid saved item');
          }
          return item;
        }),
      )
      .subscribe({
        next: () => {
          update('saved');
          this.saved.next();
        },
        error: () => update('error'),
      });
  }

  load() {
    return forkJoin({
      mode: this.http.get<unknown>('/api/v1/config', { timeout: 10000 }).pipe(map(parseMode)),
      library: this.http
        .get<unknown>('/api/v1/library', { timeout: 10000 })
        .pipe(map(parseLibrary)),
    });
  }
}
