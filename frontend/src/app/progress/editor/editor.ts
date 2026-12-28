import { Component, ElementRef, input, output, signal, viewChild } from '@angular/core';
import { LibraryItem } from '../../library/library-api';
import { isProgress, Progress } from '../progress.model';

@Component({
  selector: 'app-progress-editor',
  templateUrl: './editor.html',
  styleUrl: './editor.scss',
})
export class Editor {
  readonly busy = input.required<boolean>();
  readonly failed = input.required<boolean>();
  readonly submitted = output<{ item: LibraryItem; progress: Progress }>();
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly season = viewChild.required<ElementRef<HTMLInputElement>>('season');
  private readonly episode = viewChild.required<ElementRef<HTMLInputElement>>('episode');
  protected readonly item = signal<LibraryItem | null>(null);
  protected readonly invalid = signal(false);

  open(item: LibraryItem) {
    this.item.set(item);
    this.invalid.set(false);
    this.season().nativeElement.value = String(item.progress?.season ?? 1);
    const episode = this.episode().nativeElement;
    episode.value = String(item.progress?.episode ?? 1);
    this.dialog().nativeElement.showModal();
    episode.focus();
    episode.select();
  }

  close() {
    const dialog = this.dialog().nativeElement;
    if (dialog.open) dialog.close();
  }

  protected save(event: Event) {
    event.preventDefault();
    const item = this.item();
    if (!item || this.busy()) return;
    const season = this.season().nativeElement;
    const episode = this.episode().nativeElement;
    const progress = { season: season.valueAsNumber, episode: episode.valueAsNumber };
    if (!isProgress(progress)) {
      this.invalid.set(true);
      (season.validity.valid ? episode : season).focus();
      return;
    }
    this.invalid.set(false);
    this.submitted.emit({ item, progress });
  }
}
