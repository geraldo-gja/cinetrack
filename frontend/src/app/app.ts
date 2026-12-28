import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, map, of, startWith, Subject, switchMap } from 'rxjs';
import { Collection } from './library/collection/collection';
import { LibraryApi } from './library/library-api';
import { currentView } from './library/library-views';
import { Navigation } from './library/navigation/navigation';
import { Poster } from './library/poster/poster';
import { Preview } from './library/preview/preview';

@Component({
  imports: [Collection, Navigation, Poster, Preview],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
  host: { '(window:hashchange)': 'navigate()' },
})
export class App {
  private readonly api = inject(LibraryApi);
  private readonly title = inject(Title);
  private readonly preview = viewChild.required(Preview);
  protected readonly view = signal(currentView(location.hash));
  protected readonly reload = new Subject<void>();
  private readonly state = toSignal(
    this.reload.pipe(
      startWith(undefined),
      switchMap(() =>
        this.api.load().pipe(
          map(({ mode, library }) => ({ kind: 'ready' as const, mode, ...library })),
          catchError(() => of({ kind: 'error' as const })),
          startWith({ kind: 'loading' as const }),
        ),
      ),
    ),
    { requireSync: true },
  );

  protected readonly page = computed(() => {
    const state = this.state();
    if (state.kind !== 'ready') return state;
    const { status } = this.view();
    const items = status ? state.items.filter((item) => item.status === status) : state.items;
    const movies = items.filter((item) => item.media.mediaType === 'MOVIE').length;
    return { ...state, items, movies, series: items.length - movies };
  });

  constructor() {
    effect(() => this.title.setTitle(this.view().label + ' · CineTrack'));
  }

  protected navigate() {
    this.preview().close();
    this.view.set(currentView(location.hash));
    window.scrollTo(0, 0);
  }
}
