import { Component, inject, linkedSignal } from '@angular/core';
import { LibraryApi } from '../library-api';
import { statusView } from '../library-views';

@Component({
  selector: 'app-undo',
  styleUrl: './undo.scss',
  templateUrl: './undo.html',
})
export class Undo {
  protected readonly api = inject(LibraryApi);
  protected readonly statusView = statusView;
  protected readonly failed = linkedSignal({ source: this.api.lastMove, computation: () => false });

  protected undo() {
    const move = this.api.lastMove();
    if (!move || this.api.busy()) return;
    this.failed.set(false);
    this.api.undo(move).subscribe({ error: () => this.failed.set(true) });
  }
}
