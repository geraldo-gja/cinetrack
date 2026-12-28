import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { App } from './app';

const series = {
  id: '357a5443-ee63-4173-b4aa-3c40275142ba',
  media: {
    title: 'The Signal',
    mediaType: 'SERIES',
    releaseYear: 2024,
    posterUrl: null,
    overview: 'A mysterious transmission.',
  },
  status: 'IN_PROGRESS',
  progress: { season: 1, episode: 3 },
};
const movie = {
  id: '357a5443-ee63-4173-b4aa-3c40275142bb',
  media: { ...series.media, mediaType: 'MOVIE', releaseYear: 2014, overview: null },
  status: 'WATCHLIST',
  progress: null,
};
const watched = {
  ...movie,
  id: '357a5443-ee63-4173-b4aa-3c40275142bc',
  media: { ...movie.media, title: 'Unknown year', releaseYear: null },
  status: 'WATCHED',
};

describe('Library home', () => {
  function setup() {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(App);
    const root: HTMLElement = fixture.nativeElement;
    fixture.detectChanges();
    return { fixture, root, http };
  }

  function navigate(hash: string) {
    history.replaceState(null, '', '#' + hash);
    window.dispatchEvent(new HashChangeEvent('hashchange'));
  }

  function editSetup() {
    const { fixture, root, http } = setup();
    for (const dialog of root.querySelectorAll('dialog')) {
      dialog.showModal = vi.fn(() => {
        dialog.open = true;
      });
      dialog.close = vi.fn(() => {
        dialog.open = false;
      });
    }
    const refresh = async (items: unknown[], featuredItemId: string | null = null) => {
      http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
      http.expectOne('/api/v1/library').flush({ items, featuredItemId });
      await fixture.whenStable();
    };
    const click = (label: string) => {
      const buttons = Array.from(root.querySelectorAll('button'));
      const button = buttons.find(
        (b) => b.textContent.trim() === label && !b.closest('dialog:not([open])'),
      );
      if (!button) throw new Error('Missing button ' + label);
      button.click();
      fixture.detectChanges();
    };
    const selectCard = () => {
      root.querySelector<HTMLButtonElement>('li button')!.click();
      fixture.detectChanges();
    };
    return { fixture, root, http, refresh, click, selectCard };
  }

  afterEach(() => {
    history.replaceState(null, '', location.pathname);
    vi.restoreAllMocks();
    TestBed.inject(HttpTestingController).verify();
  });

  it('loads the demo library and shows progress with a local fallback for missing artwork', async () => {
    const { fixture, root, http } = setup();
    expect(root.textContent).toContain('Loading your library');
    http.expectOne({ method: 'GET', url: '/api/v1/config' }).flush({ mode: 'DEMO' });
    http
      .expectOne({ method: 'GET', url: '/api/v1/library' })
      .flush({ items: [series], featuredItemId: series.id });
    await fixture.whenStable();
    expect(root.querySelector('h1')?.textContent).toBe('My library');
    expect(root.textContent).toContain('Demo · Sample data');
    expect(root.textContent).toContain('1 series');
    expect(root.querySelector('li button')?.textContent).toContain('The Signal');
    expect(root.textContent).toContain('S1 E3');
    expect(root.querySelector('li img')?.getAttribute('src')).toBe('cinetrack.svg');
  });

  it('recovers after a network error and keeps an empty real library distinct from the demo', async () => {
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'REAL' });
    http.expectOne('/api/v1/library').flush(null, { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
    root.querySelector<HTMLButtonElement>('[role="alert"] button')!.click();
    http.expectOne('/api/v1/config').flush({ mode: 'REAL' });
    http.expectOne('/api/v1/library').flush({ items: [], featuredItemId: null });
    await fixture.whenStable();
    expect(root.textContent).toContain('Your library is empty');
    expect(root.textContent).not.toContain('Sample data');
    expect(root.querySelector('[role="alert"]')).toBeNull();
    const credits = root.querySelector('dialog[aria-labelledby="about-title"]')!;
    expect(credits.querySelector('a img[alt="TMDB"]')?.getAttribute('src')).toBe('tmdb.svg');
    expect(credits.textContent?.replace(/\s+/g, ' ')).toContain(
      'This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.',
    );
  });

  it('rejects invalid API data without displaying the response', async () => {
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
    http.expectOne('/api/v1/library').flush({
      items: [{ ...series, progress: { season: 1, episode: 0 } }],
      featuredItemId: series.id,
    });
    await fixture.whenStable();
    expect(root.querySelector('[role="alert"]')?.textContent).toContain('Try again');
    expect(root.textContent).not.toContain('The Signal');
  });

  it('replaces an unavailable poster without losing the title', async () => {
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
    http.expectOne('/api/v1/library').flush({
      featuredItemId: series.id,
      items: [
        {
          ...series,
          media: { ...series.media, posterUrl: '/demo/posters/series-47.jpg' },
        },
      ],
    });
    await fixture.whenStable();
    const poster = root.querySelector<HTMLImageElement>('li img')!;
    expect(poster.getAttribute('src')).toBe('/demo/posters/series-47.jpg');
    poster.dispatchEvent(new Event('error'));
    await fixture.whenStable();
    expect(root.querySelector('li img')?.getAttribute('src')).toBe('cinetrack.svg');
    expect(root.querySelector('li button')?.textContent).toContain('The Signal');
  });

  it('switches between saved lists without refetching or conflating titles', async () => {
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'REAL' });
    http
      .expectOne('/api/v1/library')
      .flush({ items: [movie, series, watched], featuredItemId: series.id });
    await fixture.whenStable();
    for (const [hash, heading, meta] of [
      ['watchlist', 'Watchlist', 'Movie · 2014'],
      ['continue-watching', 'Continue Watching', 'Series · 2024'],
      ['watched', 'Watched', 'Unknown year'],
    ]) {
      expect(root.querySelector(`nav a[href="#${hash}"]`)?.textContent).toContain(heading);
      navigate(hash);
      await fixture.whenStable();
      expect(root.querySelector('nav [aria-current="page"]')?.textContent).toContain(heading);
      expect(root.querySelector('h1')?.textContent).toBe(heading);
      expect(root.querySelectorAll('li')).toHaveLength(1);
      expect(root.querySelector('li')?.textContent?.replace(/\s+/g, ' ')).toContain(meta);
      expect(root.querySelector('li')?.textContent).not.toContain('null');
    }
    navigate('library');
    await fixture.whenStable();
    expect(root.querySelectorAll('li')).toHaveLength(3);
  });

  it('restores shelf controls after visiting a grid of the same size', async () => {
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
    history.replaceState(null, '', '#continue-watching');
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
    http
      .expectOne('/api/v1/library')
      .flush({ items: [series, movie, watched], featuredItemId: series.id });
    await fixture.whenStable();
    expect(root.querySelector('h1')?.textContent).toBe('Continue Watching');
    const shelf = root.querySelector('ul')!;
    Object.defineProperties(shelf, {
      clientWidth: { value: 300 },
      scrollWidth: { value: 480 },
    });
    navigate('library');
    await fixture.whenStable();
    const next = root.querySelector<HTMLButtonElement>('[aria-label="Next titles"]')!;
    expect(next.getAttribute('aria-disabled')).toBe('false');
    shelf.scrollBy = vi.fn();
    next.click();
    expect(shelf.scrollBy).toHaveBeenCalledWith({ left: 300 });
    shelf.scrollLeft = 180;
    shelf.dispatchEvent(new Event('scroll'));
    await fixture.whenStable();
    expect(next.getAttribute('aria-disabled')).toBe('true');
    next.click();
    expect(shelf.scrollBy).toHaveBeenCalledOnce();
  });

  it('uses the server highlight and opens a preview of the saved episode', async () => {
    const { fixture, root, http } = setup();
    const other = { ...series, id: 'other', media: { ...series.media, title: 'Other series' } };
    http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
    http.expectOne('/api/v1/library').flush({ items: [other, series], featuredItemId: series.id });
    await fixture.whenStable();
    const highlight = root.querySelector<HTMLButtonElement>('main button[aria-haspopup="dialog"]')!;
    expect(highlight.textContent).toContain('Last watched');
    expect(highlight.textContent).toContain('The Signal');
    const dialog = root.querySelector<HTMLDialogElement>(
      'dialog[aria-labelledby="preview-title"]',
    )!;
    dialog.showModal = vi.fn();
    highlight.click();
    await fixture.whenStable();
    expect(dialog.showModal).toHaveBeenCalledOnce();
    expect(dialog.textContent).toContain('Last watched · S1 E3');
    expect(dialog.textContent).toContain(series.media.overview);
  });

  it('keeps an empty list navigable without showing a stale episode', async () => {
    history.replaceState(null, '', '#continue-watching');
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'REAL' });
    http
      .expectOne('/api/v1/library')
      .flush({ items: [{ ...series, status: 'WATCHED' }], featuredItemId: null });
    await fixture.whenStable();
    expect(root.textContent).toContain('No series in progress');
    expect(root.querySelector('main a')?.getAttribute('href')).toBe('#library');
    expect(root.textContent).not.toContain('S1 E3');
  });

  it('rejects a highlight that does not point to an active series', async () => {
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'REAL' });
    http.expectOne('/api/v1/library').flush({ items: [movie], featuredItemId: movie.id });
    await fixture.whenStable();
    expect(root.querySelector('[role="alert"]')).not.toBeNull();
    expect(root.querySelector('li')).toBeNull();
  });

  it('prefills the last episode, validates both inputs and allows a backward correction after failure', async () => {
    const { fixture, root, http, refresh, click } = editSetup();
    await refresh([series], series.id);
    click('Edit Progress');
    const editor = root.querySelector<HTMLDialogElement>('app-progress-editor dialog')!;
    const [season, episode] = editor.querySelectorAll('input');
    expect(editor.showModal).toHaveBeenCalledOnce();
    expect(document.activeElement).toBe(episode);
    expect(editor.dispatchEvent(new Event('cancel', { cancelable: true }))).toBe(true);
    expect(episode.value).toBe('3');
    const url = '/api/v1/library/' + series.id + '/progress';
    for (const bad of ['', '0', '-1', '1.5', '2147483648']) {
      season.value = bad;
      click('Save progress');
      http.expectNone(url);
      expect(editor.querySelector('[role=alert]')).toBeTruthy();
    }
    season.value = '1';
    episode.value = '2';
    click('Save progress');
    http.expectOne(url).flush(null, { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
    expect(editor.open).toBe(true);
    expect(editor.textContent).toContain('Couldn’t save');
    expect(episode.value).toBe('2');
    click('Save progress');
    const put = http.expectOne({ method: 'PUT', url });
    expect(editor.dispatchEvent(new Event('cancel', { cancelable: true }))).toBe(false);
    expect(put.request.body).toEqual({ season: 1, episode: 2 });
    const corrected = { ...series, progress: put.request.body };
    put.flush(corrected);
    await refresh([corrected], series.id);
    expect(editor.open).toBe(false);
    expect(root.querySelector('main')?.textContent).toContain('S1 E2');
    expect(root.querySelector('app-undo button')).toBeNull();
  });

  it('undoes a move to Watched using the previous list and restores the server highlight', async () => {
    const { fixture, root, http, refresh, click, selectCard } = editSetup();
    const other = { ...series, id: 'other', media: { ...series.media, title: 'Other series' } };
    await refresh([series, other], series.id);
    selectCard();
    click('Mark as watched');
    const url = '/api/v1/library/' + series.id;
    const change = http.expectOne({ method: 'PATCH', url });
    expect(change.request.body).toEqual({ status: 'WATCHED' });
    const finished = { ...series, status: 'WATCHED' };
    change.flush(finished);
    await refresh([finished, other], other.id);
    expect(root.querySelector('main button[aria-haspopup]')?.textContent).toContain('Other series');
    click('Undo');
    http.expectOne(url).flush(null, { status: 500, statusText: 'Failed' });
    await fixture.whenStable();
    expect(root.querySelector('app-undo')?.textContent).toContain('Couldn’t undo');
    click('Undo');
    const undo = http.expectOne({ method: 'PATCH', url });
    expect(undo.request.body).toEqual({ status: 'IN_PROGRESS' });
    undo.flush(series);
    await refresh([series, other], series.id);
    expect(root.querySelector('main button[aria-haspopup]')?.textContent).toContain('The Signal');
    expect(root.querySelector('app-undo button')).toBeNull();
  });

  it('records a first episode and undoes only the list change, keeping the checkpoint', async () => {
    const { root, http, refresh, click, selectCard } = editSetup();
    const initial = { ...series, status: 'WATCHLIST', progress: null };
    await refresh([initial]);
    selectCard();
    expect(root.querySelector('dialog[open]')?.textContent).not.toContain('Continue Watching');
    click('Edit Progress');
    click('Save progress');
    const url = '/api/v1/library/' + series.id;
    const put = http.expectOne(url + '/progress');
    expect(put.request.body).toEqual({ season: 1, episode: 1 });
    const started = { ...series, progress: put.request.body };
    put.flush(started);
    await refresh([started], series.id);
    click('Undo');
    const undo = http.expectOne(url);
    expect(undo.request.body).toEqual({ status: 'WATCHLIST' });
    const restored = { ...initial, progress: started.progress };
    undo.flush(restored);
    await refresh([restored]);
    selectCard();
    expect(root.querySelector('dialog[open]')?.textContent).toContain('Last watched · S1 E1');
    click('Continue Watching');
    const resume = http.expectOne({ method: 'PATCH', url });
    expect(resume.request.body).toEqual({ status: 'IN_PROGRESS' });
    resume.flush(started);
    await refresh([started], series.id);
  });

  it('requires confirmation to delete the final active series and leaves search available', async () => {
    const { root, http, refresh, click, selectCard } = editSetup();
    await refresh([series], series.id);
    selectCard();
    click('Remove from library');
    const url = '/api/v1/library/' + series.id;
    http.expectNone(url);
    expect(root.textContent).toContain('also deletes your saved episode');
    click('Remove');
    http
      .expectOne({ method: 'DELETE', url })
      .flush(null, { status: 204, statusText: 'No Content' });
    await refresh([]);
    expect(root.querySelector('main button[aria-haspopup]')).toBeNull();
    expect(root.querySelector('input[type=search]')).toBeTruthy();
    expect(root.querySelector('app-undo button')).toBeNull();
  });
});
