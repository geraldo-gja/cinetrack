import { Component, ElementRef, signal, viewChild } from '@angular/core';
import { LibraryItem } from '../library-api';
import { statusView } from '../library-views';
import { Poster } from '../poster/poster';

@Component({
  imports: [Poster],
  selector: 'app-library-preview',
  styleUrl: './preview.scss',
  templateUrl: './preview.html',
})
export class Preview {
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  protected readonly item = signal<LibraryItem | null>(null);
  protected readonly statusView = statusView;

  open(item: LibraryItem) {
    this.item.set(item);
    this.dialog().nativeElement.showModal();
  }

  close() {
    const dialog = this.dialog().nativeElement;
    if (dialog.open) dialog.close();
  }
}
