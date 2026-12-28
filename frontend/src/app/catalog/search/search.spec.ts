import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { App } from '../../app';
import { CatalogHit } from '../media.model';

const movie: CatalogHit = {
  media: {
    title: 'Night Signal',
    source: 'DEMO',
    mediaType: 'MOVIE',
    externalId: '42',
    releaseYear: 2018,
    genres: ['Drama'],
    runtimeMinutes: 98,
    overview: null,
    posterUrl: null,
  },
  libraryItemId: null,
};
const series: CatalogHit = {
  media: {
    ...movie.media,
    mediaType: 'SERIES',
    releaseYear: 2024,
    runtimeMinutes: 42,
    overview: 'A mysterious signal.',
  },
  libraryItemId: null,
};
const saved = {
  id: '357a5443-ee63-4173-b4aa-3c40275142ba',
  media: movie.media,
  status: 'WATCHLIST',
  progress: null,
};
const url = '/api/v1/catalog/search?q=Night%20Signal&page=1';
const firstPage = { results: [movie, series], page: 1, hasNext: false };

describe('Catalog search', () => {
  function setup(mode: 'DEMO' | 'REAL' = 'DEMO') {
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
    history.replaceState(null, '', '#search?q=Night+Signal&page=1');
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(App);
    const root: HTMLElement = fixture.nativeElement;
    const get = <T extends HTMLElement = HTMLElement>(selector: string) =>
      root.querySelector<T>(selector)!;
    const refresh = (items: unknown[]) => {
      http.expectOne('/api/v1/config').flush({ mode });
      http.expectOne('/api/v1/library').flush({ items, featuredItemId: null });
    };
    fixture.detectChanges();
    refresh([]);
    const dialog = get<HTMLDialogElement>('app-search dialog');
    dialog.showModal = vi.fn();
    dialog.close = vi.fn();
    const navigate = (hash: string) => {
      history.replaceState(null, '', hash);
      window.dispatchEvent(new HashChangeEvent('hashchange'));
      fixture.detectChanges();
    };
    return { fixture, http, root, get, dialog, refresh, navigate };
  }

  afterEach(() => {
    history.replaceState(null, '', location.pathname);
    vi.restoreAllMocks();
    TestBed.inject(HttpTestingController).verify();
  });

  it('finishes a TMDB save after leaving search and preserves the returned item status', async () => {
    const { fixture, http, get, navigate, refresh } = setup('REAL');
    const media = {
      ...series.media,
      source: 'TMDB',
      posterUrl: 'https://image.tmdb.org/t/p/w500/night.jpg',
    };
    http.expectOne(url).flush({ ...firstPage, results: [{ media, libraryItemId: null }] });
    await fixture.whenStable();
    expect(get('li img').getAttribute('src')).toBe(media.posterUrl);
    get('li app-save-button button').click();
    const post = http.expectOne({ method: 'POST', url: '/api/v1/library' });
    expect(post.request.body).toEqual({ source: 'TMDB', mediaType: 'SERIES', externalId: '42' });
    navigate('#watched');
    const item = { ...saved, media, status: 'WATCHED' };
    post.flush(item);
    refresh([item]);
    await fixture.whenStable();
    expect(get('li').textContent).toContain('Night Signal');
  });

  it('lets a removed movie be saved again in the same session', async () => {
    const { fixture, http, get, refresh, navigate } = setup();
    http.expectOne(url).flush(firstPage);
    await fixture.whenStable();
    get('li app-save-button button').click();
    http.expectOne('/api/v1/library').flush(saved);
    refresh([saved]);
    navigate('#watchlist');
    await fixture.whenStable();
    const preview = get<HTMLDialogElement>('dialog[aria-labelledby="preview-title"]');
    const removal = get<HTMLDialogElement>('dialog[aria-labelledby="remove-heading"]');
    preview.showModal = vi.fn();
    removal.showModal = vi.fn();
    get('li button').click();
    fixture.detectChanges();
    expect(preview.textContent).not.toContain('Edit Progress');
    preview.querySelector<HTMLButtonElement>('[aria-haspopup=dialog]')!.click();
    fixture.detectChanges();
    expect(removal.showModal).toHaveBeenCalledOnce();
    removal.querySelector<HTMLButtonElement>('.action')!.click();
    http
      .expectOne('/api/v1/library/' + saved.id)
      .flush(null, { status: 204, statusText: 'No Content' });
    refresh([]);
    navigate('#search?q=Night+Signal&page=1');
    http.expectOne(url).flush(firstPage);
    await fixture.whenStable();
    expect(get('li app-save-button button').textContent).toContain('Save to Watchlist');
  });

  it('distinguishes homonyms without artwork, saves only once and refreshes the Watchlist', async () => {
    const { fixture, http, root, get, refresh, navigate } = setup();
    expect(root.textContent).toContain('Searching');
    http.expectOne(url).flush(firstPage);
    await fixture.whenStable();
    const buttons = root.querySelectorAll<HTMLButtonElement>('li app-save-button button');
    expect(get('li:first-child').textContent).toMatch(/Movie\s*·\s*2018/);
    expect(get('li:last-child').textContent).toMatch(/Series\s*·\s*2024/);
    expect(get('li img').getAttribute('src')).toBe('cinetrack.svg');
    buttons[0].click();
    buttons[0].click();
    const post = http.expectOne({ method: 'POST', url: '/api/v1/library' });
    expect(post.request.body).toEqual({ source: 'DEMO', mediaType: 'MOVIE', externalId: '42' });
    post.flush(saved, { status: 201, statusText: 'Created' });
    refresh([saved]);
    await fixture.whenStable();
    expect(buttons[0].textContent).toContain('In library');
    expect(buttons[1].textContent).toContain('Save to Watchlist');
    expect(get<HTMLInputElement>('input').value).toBe('Night Signal');
    navigate('#watchlist');
    await fixture.whenStable();
    expect(get('li').textContent).toContain('Night Signal');
  });

  it('opens the matching series, retries a save and shares its state with results', async () => {
    const { fixture, http, get, dialog, refresh } = setup();
    http.expectOne(url).flush(firstPage);
    await fixture.whenStable();
    get('li:last-child button[aria-haspopup]').click();
    fixture.detectChanges();
    expect(dialog.showModal).toHaveBeenCalledOnce();
    expect(dialog.textContent).toContain('Loading details');
    http.expectOne('/api/v1/catalog/DEMO/SERIES/42').flush(series);
    await fixture.whenStable();
    expect(dialog.textContent).toContain('42 min per episode');
    expect(dialog.textContent).toContain('A mysterious signal.');
    const save = get('dialog app-save-button button');
    save.click();
    http.expectOne('/api/v1/library').flush(null, { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
    expect(save.textContent).toContain('Retry save');
    save.click();
    const post = http.expectOne('/api/v1/library');
    expect(post.request.body.mediaType).toBe('SERIES');
    const existing = { ...saved, media: series.media, status: 'WATCHED' };
    post.flush(existing);
    refresh([existing]);
    await fixture.whenStable();
    expect(save.textContent).toContain('In library');
    expect(get('li:last-child').textContent).toContain('In library');
    expect(get('li:first-child').textContent).toContain('Save to Watchlist');
  });

  it('keeps already saved titles read-only and rejects mismatched details', async () => {
    const { fixture, http, get, dialog } = setup();
    const hit = { ...movie, libraryItemId: saved.id };
    http.expectOne(url).flush({ ...firstPage, results: [hit] });
    await fixture.whenStable();
    get('li app-save-button button').click();
    http.expectNone('/api/v1/library');
    get('li button[aria-haspopup]').click();
    fixture.detectChanges();
    const detailsUrl = '/api/v1/catalog/DEMO/MOVIE/42';
    http.expectOne(detailsUrl).flush(series);
    await fixture.whenStable();
    expect(dialog.textContent).not.toContain(series.media.overview);
    get('app-search dialog .action').click();
    fixture.detectChanges();
    http.expectOne(detailsUrl).flush(hit);
    await fixture.whenStable();
    expect(dialog.textContent).toContain('No synopsis available');
    expect(dialog.textContent).toContain('In library');
  });

  it('retries failures without displaying backend messages and distinguishes empty results', async () => {
    const { fixture, http, get, root } = setup();
    http
      .expectOne(url)
      .flush(
        { code: 'CATALOG_UNCONFIGURED', message: 'private' },
        { status: 503, statusText: 'Unavailable' },
      );
    await fixture.whenStable();
    expect(get('[role="alert"]').textContent).toContain('TMDB is not configured');
    expect(root.textContent).not.toContain('private');
    get('app-search button').click();
    fixture.detectChanges();
    http.expectOne(url).flush({ ...firstPage, results: [] });
    await fixture.whenStable();
    expect(root.textContent).toContain('No results');
    expect(root.querySelector('[aria-label="Next page"]')).toBeNull();
  });

  it('allows paging through empty filtered pages and cancels obsolete queries', async () => {
    const { fixture, http, get, navigate, root } = setup();
    http.expectOne(url).flush({ page: 1, hasNext: true, results: [] });
    await fixture.whenStable();
    navigate(get('[aria-label="Next page"]').getAttribute('href')!);
    const pending = http.expectOne('/api/v1/catalog/search?q=Night%20Signal&page=2');
    navigate('#search?q=A%26B&page=1');
    expect(pending.cancelled).toBe(true);
    http.expectOne('/api/v1/catalog/search?q=A%26B&page=1').flush({
      ...firstPage,
      results: [{ ...movie, media: { ...movie.media, externalId: '../invalid' } }],
    });
    await fixture.whenStable();
    expect(root.textContent).not.toContain('Night Signal');
    expect(get('[role="alert"]')).toBeTruthy();
  });
});
