import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { App } from './app';

const series = {
  id: '357a5443-ee63-4173-b4aa-3c40275142ba',
  media: { title: 'The Signal', mediaType: 'SERIES', releaseYear: 2024, posterUrl: null },
  status: 'IN_PROGRESS',
  progress: { season: 1, episode: 3 },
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

  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('loads the demo library and shows progress with a local fallback for missing artwork', async () => {
    const { fixture, root, http } = setup();
    expect(root.textContent).toContain('Loading your library');
    http.expectOne({ method: 'GET', url: '/api/v1/config' }).flush({ mode: 'DEMO' });
    http.expectOne({ method: 'GET', url: '/api/v1/library' }).flush({ items: [series] });
    await fixture.whenStable();
    expect(root.querySelector('h1')?.textContent).toBe('My library');
    expect(root.textContent).toContain('Demo · Sample data');
    expect(root.textContent).toContain('1 series');
    expect(root.querySelector('h3')?.textContent).toBe('The Signal');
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
    http.expectOne('/api/v1/library').flush({ items: [] });
    await fixture.whenStable();
    expect(root.textContent).toContain('Your library is empty');
    expect(root.textContent).not.toContain('Sample data');
    expect(root.querySelector('[role="alert"]')).toBeNull();
  });

  it('rejects invalid API data without displaying the response', async () => {
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
    http
      .expectOne('/api/v1/library')
      .flush({ items: [{ ...series, progress: { season: 1, episode: 0 } }] });
    await fixture.whenStable();
    expect(root.querySelector('[role="alert"]')?.textContent).toContain('Try again');
    expect(root.textContent).not.toContain('The Signal');
  });

  it('replaces an unavailable poster without losing the title', async () => {
    const { fixture, root, http } = setup();
    http.expectOne('/api/v1/config').flush({ mode: 'DEMO' });
    http.expectOne('/api/v1/library').flush({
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
    expect(root.querySelector('h3')?.textContent).toBe('The Signal');
  });
});
