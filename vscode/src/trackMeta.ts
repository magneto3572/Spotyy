/**
 * Artist and title split out of the "Artist - Track Name" string every platform service produces.
 * Splits on the FIRST " - ": track titles often contain it ("Song - Live"), artist names rarely do.
 * Port of TrackMeta.kt.
 */
export interface TrackMeta { artist: string; title: string }

export function parseTrack(trackInfo: string | null | undefined): TrackMeta | null {
  let s = (trackInfo ?? '').trim();
  // "Artist - " (title missing) trims to "Artist -": drop the dangling separator.
  if (s.endsWith(' -')) s = s.slice(0, -2);
  s = s.trim();
  if (s === '') return null;
  const i = s.indexOf(' - ');
  if (i <= 0) return { artist: '', title: s };
  const artist = s.slice(0, i).trim();
  const title = s.slice(i + 3).trim();
  return title === '' ? { artist: '', title: artist } : { artist, title };
}

/** Stable identity used to detect a song change (case/space-insensitive). */
export function trackKey(t: TrackMeta): string {
  return `${t.artist.trim().toLowerCase()}|${t.title.trim().toLowerCase()}`;
}
