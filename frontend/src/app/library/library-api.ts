import { HttpClient } from '@angular/common/http';
import { inject, Service, signal } from '@angular/core';
import { defer, EMPTY, finalize, forkJoin, map, Observable, Subject, tap } from 'rxjs';
import { CatalogHit, isCatalogMedia, mediaKey, isMedia, Media } from '../catalog/media.model';
import { isProgress, Progress } from '../progress/progress.model';

export interface LibraryItem {
  id: string;
  media: Media;
  status: 'WATCHLIST' | 'WATCHED' | 'IN_PROGRESS';
  progress: Progress | null;
}

type Status = LibraryItem['status'];
interface Move {
  id: string;
  title: string;
  from: Status;
  to: Status;
}

function itemUrl(id: string) {
  return '/api/v1/library/' + encodeURIComponent(id);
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
  private readonly changed = new Subject<void>();
  private readonly move = signal<Move | null>(null);
  private readonly editing = signal(false);
  readonly changes = this.changed.asObservable();
  readonly lastMove = this.move.asReadonly();
  readonly busy = this.editing.asReadonly();

  private refresh(move: Move | null = null) {
    this.move.set(move);
    this.changed.next();
  }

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
          this.refresh();
        },
        error: () => update('error'),
      });
  }

  changeStatus(item: LibraryItem, status: Status) {
    return this.update(item.id, status, this.previousList(item, status));
  }

  undo(move: Move) {
    return this.update(move.id, move.from, null);
  }

  record(item: LibraryItem, progress: Progress) {
    return this.update(item.id, 'IN_PROGRESS', this.previousList(item, 'IN_PROGRESS'), progress);
  }

  private previousList(item: LibraryItem, to: Status): Move | null {
    return item.status === to
      ? null
      : { id: item.id, title: item.media.title, from: item.status, to };
  }

  private update(id: string, status: Status, move: Move | null, progress?: Progress) {
    const url = itemUrl(id);
    const request = progress
      ? this.http.put<unknown>(url + '/progress', progress, { timeout: 10000 })
      : this.http.patch<unknown>(url, { status }, { timeout: 10000 });
    return this.edit(
      request.pipe(
        map((item) => {
          if (
            !isItem(item) ||
            item.id !== id ||
            item.status !== status ||
            (progress &&
              (item.progress?.season !== progress.season ||
                item.progress.episode !== progress.episode))
          ) {
            throw new Error('Invalid library update');
          }
        }),
      ),
      move,
    );
  }

  remove(item: LibraryItem) {
    return this.edit(
      this.http.delete(itemUrl(item.id), { observe: 'response', timeout: 10000 }).pipe(
        map((response) => {
          if (response.status !== 204) throw new Error('Invalid removal response');
          const media = item.media;
          if (isCatalogMedia(media)) {
            this.saves.update((states) => {
              const remaining = new Map(states);
              remaining.delete(mediaKey(media));
              return remaining;
            });
          }
        }),
      ),
      null,
    );
  }

  private edit(request: Observable<void>, move: Move | null) {
    return defer(() => {
      if (this.busy()) return EMPTY;
      this.editing.set(true);
      return request.pipe(
        tap(() => this.refresh(move)),
        finalize(() => this.editing.set(false)),
      );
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
