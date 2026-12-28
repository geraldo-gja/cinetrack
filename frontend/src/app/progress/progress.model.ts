export interface Progress {
  season: number;
  episode: number;
}

function positiveInteger(value: unknown): boolean {
  return typeof value === 'number' && Number.isInteger(value) && value > 0 && value <= 2147483647;
}

export function isProgress(value: unknown): value is Progress {
  return (
    typeof value === 'object' &&
    value !== null &&
    'season' in value &&
    positiveInteger(value.season) &&
    'episode' in value &&
    positiveInteger(value.episode)
  );
}
