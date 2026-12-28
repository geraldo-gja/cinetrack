export interface SearchQuery {
  q: string;
  page: number;
}

export function searchQuery(hash: string): SearchQuery | null {
  if (!hash.startsWith('#search?')) return null;
  const params = new URLSearchParams(hash.slice('#search?'.length));
  const q = params.get('q')?.trim();
  const page = Number(params.get('page'));
  if (!q) return null;
  return { q, page: Number.isInteger(page) && page > 0 && page <= 2147483647 ? page : 1 };
}

export function searchLink(q: string, page = 1) {
  return '#search?' + new URLSearchParams({ q, page: String(page) });
}
