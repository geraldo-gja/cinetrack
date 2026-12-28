import { LibraryItem } from './library-api';

export interface LibraryView {
  fragment: string;
  label: string;
  icon: string;
  status: LibraryItem['status'] | null;
  empty: string;
}

export const libraryViews: readonly LibraryView[] = [
  {
    fragment: 'library',
    label: 'My library',
    icon: 'library',
    status: null,
    empty: 'Your library is empty',
  },
  {
    fragment: 'watchlist',
    label: 'Watchlist',
    icon: 'bookmark',
    status: 'WATCHLIST',
    empty: 'Your watchlist is empty',
  },
  {
    fragment: 'continue-watching',
    label: 'Continue Watching',
    icon: 'play',
    status: 'IN_PROGRESS',
    empty: 'No series in progress',
  },
  {
    fragment: 'watched',
    label: 'Watched',
    icon: 'check',
    status: 'WATCHED',
    empty: 'No watched titles yet',
  },
];

export function currentView(hash: string): LibraryView {
  return libraryViews.find((view) => '#' + view.fragment === hash) ?? libraryViews[0];
}

export function statusView(status: LibraryItem['status']): LibraryView {
  return libraryViews.find((view) => view.status === status)!;
}
