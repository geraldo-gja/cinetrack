import { Component, input, linkedSignal } from '@angular/core';
import { Media } from '../../catalog/media.model';

@Component({
  selector: 'app-poster',
  styleUrl: './poster.scss',
  templateUrl: './poster.html',
  host: { 'aria-hidden': 'true' },
})
export class Poster {
  readonly media = input.required<Media>();
  protected readonly src = linkedSignal(() => this.media().posterUrl);
}
