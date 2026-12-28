import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, map, of, startWith, Subject, switchMap } from 'rxjs';
import { Collection } from './library/collection/collection';
import { LibraryApi } from './library/library-api';

@Component({
  imports: [Collection],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  private readonly api = inject(LibraryApi);
  protected readonly reload = new Subject<void>();
  protected readonly state = toSignal(
    this.reload.pipe(
      startWith(undefined),
      switchMap(() =>
        this.api.load().pipe(
          map(({ mode, items }) => ({
            kind: 'ready' as const,
            mode,
            items,
            movies: items.filter((item) => item.media.mediaType === 'MOVIE').length,
            series: items.filter((item) => item.media.mediaType === 'SERIES').length,
          })),
          catchError(() => of({ kind: 'error' as const })),
          startWith({ kind: 'loading' as const }),
        ),
      ),
    ),
    { requireSync: true },
  );
}
