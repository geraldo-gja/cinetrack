import {
  Component,
  ElementRef,
  input,
  output,
  signal,
  viewChild,
  afterRenderEffect,
} from '@angular/core';
import { LibraryItem } from '../library-api';
import { LibraryView, statusView } from '../library-views';
import { Poster } from '../poster/poster';

@Component({
  imports: [Poster],
  selector: 'app-collection',
  styleUrl: './collection.scss',
  templateUrl: './collection.html',
})
export class Collection {
  readonly items = input.required<readonly LibraryItem[]>();
  readonly view = input.required<LibraryView>();
  readonly selected = output<LibraryItem>();
  protected readonly statusView = statusView;
  private readonly shelf = viewChild.required<ElementRef<HTMLElement>>('shelf');
  protected readonly atStart = signal(true);
  protected readonly atEnd = signal(true);

  constructor() {
    afterRenderEffect({
      read: (onCleanup) => {
        if (this.view().status || !this.items().length) return;
        // Switching from a grid to a shelf can change overflow without resizing the list.
        this.measure();
        if (typeof ResizeObserver === 'undefined') return;
        const observer = new ResizeObserver(() => this.measure());
        observer.observe(this.shelf().nativeElement);
        onCleanup(() => observer.disconnect());
      },
    });
  }

  protected measure() {
    const row = this.shelf().nativeElement;
    this.atStart.set(row.scrollLeft <= 1);
    this.atEnd.set(row.scrollLeft + row.clientWidth >= row.scrollWidth - 1);
  }

  protected move(direction: -1 | 1) {
    // Keep the focused arrow in the tab order when it reaches the edge.
    if (direction === -1 ? this.atStart() : this.atEnd()) return;
    const row = this.shelf().nativeElement;
    row.scrollBy({ left: direction * row.clientWidth });
  }
}
