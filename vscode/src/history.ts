/**
 * The song log: the last 50 songs from the past 7 days. Port of SongHistory.kt, persisted in globalState (any KeyValueStore).
 * No `vscode` import so it is unit-tested under plain Node.
 */
import { KeyValueStore } from './store';
import { TrackMeta, trackKey } from './trackMeta';

export interface HistoryEntry { title: string; artist: string; playedAt: number }

export const RETENTION_MS = 7 * 24 * 60 * 60 * 1000;
/** A restart while the same song keeps playing shouldn't log it twice. */
export const SAME_SONG_WINDOW_MS = 15 * 60 * 1000;
/** Only the most recent songs are kept; older ones drop off as new ones are played. Same as JetBrains. */
export const MAX_ENTRIES = 50;
export const HISTORY_KEY = 'spotyy.history';

const keyOf = (e: HistoryEntry): string => trackKey({ artist: e.artist, title: e.title });

export class SongHistory {
  /** Key of the last song seen playing in this window, so pause/resume isn't a new entry. */
  private lastSeenKey: string | null = null;

  constructor(private readonly store: KeyValueStore) {}

  /** Oldest first. Re-read every time: other VS Code windows write to the same globalState. */
  private load(): HistoryEntry[] {
    const raw = this.store.get<unknown>(HISTORY_KEY, []);
    if (!Array.isArray(raw)) return [];
    return raw.filter((e): e is HistoryEntry =>
      typeof e === 'object' && e !== null && typeof e.title === 'string' &&
      typeof e.artist === 'string' && typeof e.playedAt === 'number' && Number.isFinite(e.playedAt))
      .sort((a, b) => a.playedAt - b.playedAt)
      .slice(-MAX_ENTRIES);
  }

  private save(entries: HistoryEntry[]): void {
    void this.store.update(HISTORY_KEY, entries);
  }

  /** Feed one playback observation. Returns true if the history changed. */
  observe(track: TrackMeta | null, isPlaying: boolean, now: number): boolean {
    let entries = this.load();
    const before = entries.length;
    entries = entries.filter(e => e.playedAt >= now - RETENTION_MS);
    let changed = entries.length !== before;
    if (track && isPlaying && track.title.trim() !== '') {
      const key = trackKey(track);
      if (key !== this.lastSeenKey) {
        this.lastSeenKey = key;
        // Any recent entry for this song (another window may have logged it already)
        const recent = entries.some(e => keyOf(e) === key && now - e.playedAt < SAME_SONG_WINDOW_MS);
        const last = entries[entries.length - 1];
        if (!recent && !(last && keyOf(last) === key && now - last.playedAt < SAME_SONG_WINDOW_MS)) {
          entries.push({ title: track.title, artist: track.artist, playedAt: now });
          if (entries.length > MAX_ENTRIES) entries = entries.slice(entries.length - MAX_ENTRIES);
          changed = true;
        }
      }
    }
    if (changed) this.save(entries);
    return changed;
  }

  /** Newest first, without entries past 7 days. */
  newestFirst(now: number): HistoryEntry[] {
    return this.load().filter(e => e.playedAt >= now - RETENTION_MS).reverse();
  }

  isEmpty(now: number): boolean {
    return this.newestFirst(now).length === 0;
  }

  clear(): void {
    this.lastSeenKey = null;
    this.save([]);
  }
}
