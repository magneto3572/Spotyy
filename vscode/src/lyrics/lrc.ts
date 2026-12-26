/** LRC parsing (LRCLIB `syncedLyrics`). Port of LrcParser.kt. */
export interface LyricLine { timeMs: number; text: string }

const TIMESTAMP = /^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]/;
const OFFSET = /^\[offset:\s*([+-]?\d+)\s*]/i;

export function parseLrc(lrc: string | null | undefined): LyricLine[] {
  if (!lrc || lrc.trim() === '') return [];
  let offsetMs = 0;
  const lines: LyricLine[] = [];
  for (const raw of lrc.split(/\r\n|\r|\n/)) {
    const line = raw.trim();
    if (line === '') continue;
    const offset = OFFSET.exec(line);
    if (offset) { offsetMs = parseInt(offset[1], 10) || 0; continue; }
    // Collect every leading timestamp; the remainder is the lyric text.
    let rest = line;
    const times: number[] = [];
    for (let m = TIMESTAMP.exec(rest); m; m = TIMESTAMP.exec(rest)) {
      times.push(toMillis(m));
      rest = rest.slice(m[0].length);
    }
    if (times.length === 0) continue; // metadata tag or junk
    const text = rest.trim();
    // LRC offset: positive value means lyrics should appear sooner.
    for (const t of times) lines.push({ timeMs: Math.max(0, t - offsetMs), text });
  }
  return lines.map((l, i) => ({ l, i })).sort((a, b) => a.l.timeMs - b.l.timeMs || a.i - b.i).map(x => x.l);
}

/** Index of the line to highlight at positionMs, or -1 before the first line. */
export function indexAt(lines: LyricLine[], positionMs: number): number {
  if (lines.length === 0 || positionMs < lines[0].timeMs) return -1;
  let lo = 0;
  let hi = lines.length - 1;
  while (lo < hi) {
    const mid = (lo + hi + 1) >>> 1;
    if (lines[mid].timeMs <= positionMs) lo = mid; else hi = mid - 1;
  }
  return lo;
}

export function toPlain(lines: LyricLine[]): string {
  return lines.map(l => l.text).join('\n');
}

function toMillis(m: RegExpExecArray): number {
  const frac = m[3] ?? '';
  const fracMs = frac.length === 0 ? 0 : frac.length === 1 ? Number(frac) * 100 : frac.length === 2 ? Number(frac) * 10 : Number(frac.slice(0, 3));
  return Number(m[1]) * 60_000 + Number(m[2]) * 1000 + fracMs;
}
