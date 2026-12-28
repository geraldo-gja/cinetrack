import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { forkJoin, map } from 'rxjs';
import { isMedia, Media } from '../catalog/media.model';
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

  load() {
    return forkJoin({
      mode: this.http.get<unknown>('/api/v1/config', { timeout: 10000 }).pipe(map(parseMode)),
      library: this.http
        .get<unknown>('/api/v1/library', { timeout: 10000 })
        .pipe(map(parseLibrary)),
    });
  }
}
