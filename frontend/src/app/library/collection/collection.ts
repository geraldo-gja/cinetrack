import {
  Component,
  ElementRef,
  input,
  signal,
  viewChild,
  afterNextRender,
  inject,
  DestroyRef,
} from '@angular/core';
import { LibraryItem } from '../library-api';

@Component({
  selector: 'app-collection',
  styleUrl: './collection.scss',
  templateUrl: './collection.html',
})
export class Collection {
  readonly items = input.required<readonly LibraryItem[]>();
  private readonly shelf = viewChild.required<ElementRef<HTMLElement>>('shelf');
  protected readonly atStart = signal(true);
  protected readonly atEnd = signal(false);
  protected readonly missing = signal(new Set<string>());
  private readonly destroy = inject(DestroyRef);

  constructor() {
    afterNextRender(() => {
      if (typeof ResizeObserver === 'undefined') return;
      const observer = new ResizeObserver(() => this.measure());
      observer.observe(this.shelf().nativeElement);
      this.destroy.onDestroy(() => observer.disconnect());
    });
  }

  protected measure() {
    const row = this.shelf().nativeElement;
    this.atStart.set(row.scrollLeft <= 1);
    this.atEnd.set(row.scrollLeft + row.clientWidth >= row.scrollWidth - 1);
  }

  protected move(direction: number) {
    const row = this.shelf().nativeElement;
    row.scrollBy({ left: direction * row.clientWidth });
  }

  protected hidePoster(id: string) {
    this.missing.update((current) => new Set(current).add(id));
  }
}
