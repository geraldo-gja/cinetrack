import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, map, merge, of, startWith, Subject, switchMap } from 'rxjs';
import { searchLink, searchQuery } from './catalog/search-query';
import { Search } from './catalog/search/search';
import { Collection } from './library/collection/collection';
import { LibraryApi } from './library/library-api';
import { currentView } from './library/library-views';
import { Navigation } from './library/navigation/navigation';
import { Poster } from './library/poster/poster';
import { Preview } from './library/preview/preview';
import { Undo } from './library/undo/undo';

@Component({
  imports: [Collection, Navigation, Poster, Preview, Search, Undo],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
  host: { '(window:hashchange)': 'navigate()' },
})
export class App {
  private readonly api = inject(LibraryApi);
  private readonly title = inject(Title);
  private readonly preview = viewChild.required(Preview);
  private readonly results = viewChild(Search);
  protected readonly query = signal(searchQuery(location.hash));
  protected readonly view = signal(currentView(location.hash));
  protected readonly reload = new Subject<void>();
  private readonly state = toSignal(
    merge(this.reload, this.api.changes).pipe(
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
    effect(() =>
      this.title.setTitle((this.query() ? 'Search' : this.view().label) + ' · CineTrack'),
    );
  }

  protected submit(event: Event, field: HTMLInputElement) {
    event.preventDefault();
    const q = field.value.trim();
    if (!q) {
      field.focus();
      return;
    }
    field.value = q;
    const link = searchLink(q);
    if (location.hash === link) this.results()?.retry();
    else location.hash = link;
  }

  protected navigate() {
    this.preview().close();
    this.results()?.close();
    this.query.set(searchQuery(location.hash));
    this.view.set(currentView(location.hash));
    window.scrollTo(0, 0);
  }
}
