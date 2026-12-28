import { Component, input } from '@angular/core';
import { LibraryView, libraryViews } from '../library-views';

@Component({
  selector: 'app-library-navigation',
  styleUrl: './navigation.scss',
  templateUrl: './navigation.html',
})
export class Navigation {
  readonly current = input.required<LibraryView | null>();
  readonly demo = input.required<boolean>();
  protected readonly views = libraryViews;
}
