/**
 * Lyrics from LRCLIB (https://lrclib.net): free, no login, no API key. Port of LyricsService.kt.
 * Uses Node's https module, which VS Code routes through the editor's proxy settings.
 * Results (including "not found") are cached in memory.
 */
import * as https from 'https';
import { LyricLine, parseLrc, toPlain } from './lrc';
import { cleanTitle, hasLyrics, LrcRecord, pickBest, primaryArtist } from './matching';
import { TrackMeta, trackKey } from '../trackMeta';

export type LyricsResult =
  | { kind: 'found'; synced: LyricLine[]; plain: string } // synced is empty when only plain lyrics exist
  | { kind: 'instrumental' }
  | { kind: 'notFound' }
  | { kind: 'failed'; reason: string };

const BASE = 'https://lrclib.net/api';
// LRCLIB asks clients to identify themselves. No user data goes in here.
const USER_AGENT = 'Spotyy (https://github.com/magneto3572/Spotyy)';

/** Fetches JSON; resolves null on HTTP 404 (LRCLIB's "not found"), rejects on other failures. */
export type GetJson = (url: string) => Promise<unknown | null>;

export class LyricsService {
  private readonly cache = new Map<string, LyricsResult>();

  constructor(private readonly getJson: GetJson = httpsGetJson) {}

  cached(track: TrackMeta): LyricsResult | undefined {
    return this.cache.get(trackKey(track));
  }

  async fetch(track: TrackMeta, durationMs: number): Promise<LyricsResult> {
    const key = trackKey(track);
    const hit = this.cache.get(key);
    if (hit) return hit;
    let result: LyricsResult;
    try {
      result = await this.lookup(track, durationMs / 1000);
    } catch {
      // not cached: retried later
      return { kind: 'failed', reason: "Couldn't reach LRCLIB. Check your internet connection." };
    }
    this.cache.set(key, result);
    if (this.cache.size > 100) this.cache.delete(this.cache.keys().next().value as string);
    return result;
  }

  private async lookup(track: TrackMeta, durationSec: number): Promise<LyricsResult> {
    // 1. Exact match (artist + title + length).
    if (track.artist.trim() !== '') {
      const params: [string, string][] = [['artist_name', track.artist], ['track_name', track.title]];
      if (durationSec > 0) params.push(['duration', String(Math.trunc(durationSec))]);
      const json = await this.getJson(`${BASE}/get?${query(params)}`);
      const rec = isObject(json) ? toRecord(json) : null;
      if (rec) return toResult(rec);
    }
    // 2. Search with a cleaned title and the primary artist.
    const title = cleanTitle(track.title);
    const artist = primaryArtist(track.artist);
    const params: [string, string][] = [['track_name', title]];
    if (artist.trim() !== '') params.push(['artist_name', artist]);
    const json = await this.getJson(`${BASE}/search?${query(params)}`);
    const records = Array.isArray(json) ? json.filter(isObject).map(toRecord).filter((r): r is LrcRecord => r !== null) : [];
    const best = pickBest(records, track.title, track.artist, durationSec);
    return best ? toResult(best) : { kind: 'notFound' };
  }
}

export function toResult(r: LrcRecord): LyricsResult {
  if (r.instrumental && !hasLyrics(r)) return { kind: 'instrumental' };
  const synced = parseLrc(r.syncedLyrics);
  const plainRaw = (r.plainLyrics ?? '').trim() !== '' ? r.plainLyrics! : toPlain(synced);
  if (synced.length === 0 && plainRaw.trim() === '') return { kind: 'notFound' };
  return { kind: 'found', synced, plain: plainRaw.trim() };
}

export function toRecord(o: Record<string, unknown>): LrcRecord | null {
  const str = (k: string): string | null => (typeof o[k] === 'string' ? (o[k] as string) : null);
  const trackName = str('trackName') ?? str('name');
  if (trackName === null) return null;
  return {
    trackName,
    artistName: str('artistName') ?? '',
    durationSec: typeof o.duration === 'number' ? o.duration : 0,
    instrumental: o.instrumental === true,
    syncedLyrics: str('syncedLyrics'),
    plainLyrics: str('plainLyrics'),
  };
}

function isObject(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v);
}

function query(params: [string, string][]): string {
  return params.map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&');
}

function httpsGetJson(url: string): Promise<unknown | null> {
  return new Promise((resolve, reject) => {
    const req = https.get(url, { headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' }, timeout: 10_000 }, res => {
      if (res.statusCode === 404) { res.resume(); resolve(null); return; }
      if (res.statusCode !== 200) { res.resume(); reject(new Error(`HTTP ${res.statusCode}`)); return; }
      const chunks: Buffer[] = [];
      let size = 0;
      res.on('data', (c: Buffer) => {
        size += c.length;
        if (size > 5 * 1024 * 1024) { req.destroy(new Error('response too large')); return; }
        chunks.push(c);
      });
      res.on('end', () => {
        try { resolve(JSON.parse(Buffer.concat(chunks).toString('utf8'))); } catch (e) { reject(e); }
      });
      res.on('error', reject);
    });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', reject);
  });
}
