import { Component, computed, inject, input } from '@angular/core';
import { LibraryApi } from '../../library/library-api';
import { CatalogHit } from '../media.model';

@Component({
  selector: 'app-save-button',
  styleUrl: './save-button.scss',
  templateUrl: './save-button.html',
})
export class SaveButton {
  protected readonly library = inject(LibraryApi);
  readonly hit = input.required<CatalogHit>();
  protected readonly state = computed(() => this.library.saveState(this.hit()));
}
