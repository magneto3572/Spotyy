/** Turning media-control metadata into a good LRCLIB match. Port of LyricsMatching.kt. */
export interface LrcRecord {
  trackName: string;
  artistName: string;
  durationSec: number;
  instrumental: boolean;
  syncedLyrics: string | null;
  plainLyrics: string | null;
}

export const hasLyrics = (r: LrcRecord): boolean =>
  (r.syncedLyrics ?? '').trim() !== '' || (r.plainLyrics ?? '').trim() !== '';

const DECORATION = /\s*[([][^)\]]*\b(feat\.?|ft\.?|with|remaster(ed)?|version|edit|live|mono|stereo|deluxe|bonus|explicit)\b[^)\]]*[)\]]/gi;

/** "Song - Remastered 2011 (feat. X)" → "Song". */
export function cleanTitle(title: string): string {
  let t = title;
  const dash = t.indexOf(' - ');
  if (dash > 0) t = t.slice(0, dash);
  t = t.replace(DECORATION, '').trim();
  return t === '' ? title.trim() : t;
}

/** "A, B & C" → "A". Media controls often join every credited artist into one string. */
export function primaryArtist(artist: string): string {
  let first = artist;
  for (const sep of [', ', ' & ', ' feat. ', ' ft. ', ' x ', ';']) {
    const i = first.indexOf(sep);
    if (i >= 0) first = first.slice(0, i);
  }
  first = first.trim();
  return first === '' ? artist.trim() : first;
}

const norm = (s: string): string => s.toLowerCase().replace(/[^\p{L}\p{N}]+/gu, ' ').trim();

/**
 * Best search result for title/artist lasting durationSec (0 if unknown). Rejects anything whose
 * title doesn't match or whose length is more than 10 s off; prefers synced lyrics, then closest length.
 */
export function pickBest(records: LrcRecord[], title: string, artist: string, durationSec: number): LrcRecord | null {
  const wantTitle = norm(cleanTitle(title));
  const wantArtist = norm(primaryArtist(artist));
  const candidates = records.filter(r => {
    const t = norm(cleanTitle(r.trackName));
    return (hasLyrics(r) || r.instrumental) &&
      (t === wantTitle || t.includes(wantTitle) || wantTitle.includes(t)) &&
      (wantArtist === '' || norm(r.artistName).includes(wantArtist)) &&
      (durationSec <= 0 || Math.abs(r.durationSec - durationSec) <= 10);
  });
  const rank = (r: LrcRecord): [number, number] =>
    [(r.syncedLyrics ?? '').trim() === '' ? 1 : 0, durationSec > 0 ? Math.abs(r.durationSec - durationSec) : 0];
  let best: LrcRecord | null = null;
  for (const r of candidates) {
    if (best === null) { best = r; continue; }
    const [a1, a2] = rank(r);
    const [b1, b2] = rank(best);
    if (a1 < b1 || (a1 === b1 && a2 < b2)) best = r;
  }
  return best;
}
