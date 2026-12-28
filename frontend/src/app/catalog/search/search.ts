import {
  afterRenderEffect,
  Component,
  ElementRef,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Poster } from '../../library/poster/poster';
import { catalogError, CatalogApi } from '../catalog-api';
import { CatalogHit, mediaKey } from '../media.model';
import { searchLink, SearchQuery } from '../search-query';
import { SaveButton } from '../save-button/save-button';

@Component({
  imports: [Poster, SaveButton],
  selector: 'app-search',
  styleUrl: './search.scss',
  templateUrl: './search.html',
})
export class Search {
  readonly query = input.required<SearchQuery>();
  private readonly api = inject(CatalogApi);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly heading = viewChild.required<ElementRef<HTMLElement>>('heading');
  protected readonly selected = signal<CatalogHit | undefined>(undefined);
  protected readonly mediaKey = mediaKey;
  protected readonly searchLink = searchLink;
  protected readonly catalogError = catalogError;
  protected readonly page = rxResource({
    params: this.query,
    stream: ({ params }) => this.api.search(params),
  });
  protected readonly details = rxResource({
    params: this.selected,
    stream: ({ params }) => this.api.details(params.media),
  });

  constructor() {
    afterRenderEffect(() => {
      this.query();
      this.heading().nativeElement.focus({ preventScroll: true });
    });
  }

  retry() {
    this.heading().nativeElement.focus();
    this.page.reload();
  }

  protected open(hit: CatalogHit) {
    this.selected.set(hit);
    this.dialog().nativeElement.showModal();
  }

  close() {
    this.dialog().nativeElement.close();
    this.selected.set(undefined);
  }
}
