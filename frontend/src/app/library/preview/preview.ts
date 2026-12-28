import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { Observable } from 'rxjs';
import { Editor } from '../../progress/editor/editor';
import { LibraryApi, LibraryItem } from '../library-api';
import { statusView } from '../library-views';
import { Poster } from '../poster/poster';

type Action = 'status' | 'progress' | 'remove';

@Component({
  imports: [Editor, Poster],
  selector: 'app-library-preview',
  styleUrl: './preview.scss',
  templateUrl: './preview.html',
})
export class Preview {
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly removal = viewChild.required<ElementRef<HTMLDialogElement>>('removal');
  private readonly editor = viewChild.required(Editor);
  protected readonly api = inject(LibraryApi);
  protected readonly item = signal<LibraryItem | null>(null);
  protected readonly failed = signal<Action | null>(null);
  protected readonly statusView = statusView;

  open(item: LibraryItem) {
    if (this.api.busy()) return;
    this.item.set(item);
    this.failed.set(null);
    this.dialog().nativeElement.showModal();
  }

  edit(item: LibraryItem) {
    if (this.api.busy()) return;
    this.failed.set(null);
    this.editor().open(item);
  }

  protected confirmRemoval() {
    this.failed.set(null);
    this.removal().nativeElement.showModal();
  }

  protected apply(action: Action, request: Observable<void>) {
    if (this.api.busy()) return;
    this.failed.set(null);
    request.subscribe({
      next: () => this.close(),
      error: () => this.failed.set(action),
    });
  }

  close() {
    this.editor().close();
    const removal = this.removal().nativeElement;
    if (removal.open) removal.close();
    const dialog = this.dialog().nativeElement;
    if (dialog.open) dialog.close();
  }
}
