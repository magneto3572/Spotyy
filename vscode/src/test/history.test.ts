import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { MemoryStore } from '../store';
import { HISTORY_KEY, MAX_ENTRIES, RETENTION_MS, SAME_SONG_WINDOW_MS, SongHistory } from '../history';

const A = { artist: 'Faheem Abdullah', title: 'Ishq' };
const B = { artist: 'Arijit Singh', title: 'Tum Hi Ho' };
const T0 = 1_800_000_000_000;

test('records a song when it starts playing, newest first', () => {
  const h = new SongHistory(new MemoryStore());
  assert.equal(h.observe(A, true, T0), true);
  assert.equal(h.observe(A, true, T0 + 3000), false, 'same song, next poll');
  assert.equal(h.observe(B, false, T0 + 6000), false, 'paused songs are not logged');
  assert.equal(h.observe(B, true, T0 + 9000), true);
  assert.deepEqual(h.newestFirst(T0 + 9000).map(e => e.title), ['Tum Hi Ho', 'Ishq']);
});

test('pause/resume and quick restarts do not duplicate', () => {
  const store = new MemoryStore();
  const h = new SongHistory(store);
  h.observe(A, true, T0);
  h.observe(A, false, T0 + 3000);
  h.observe(A, true, T0 + 6000);
  assert.equal(h.newestFirst(T0 + 6000).length, 1);
  // a second editor window (new SongHistory, same storage) sees the same song
  assert.equal(new SongHistory(store).observe(A, true, T0 + 9000), false);
  // after the 15-minute window, replaying it is a new entry
  h.observe(B, true, T0 + 10_000);
  assert.equal(h.observe(A, true, T0 + SAME_SONG_WINDOW_MS + 20_000), true);
});

test('entries older than 7 days are dropped, and storage is capped', () => {
  const store = new MemoryStore();
  const h = new SongHistory(store);
  h.observe(A, true, T0);
  assert.equal(h.isEmpty(T0 + RETENTION_MS + 1), true);
  assert.equal(h.observe(null, false, T0 + RETENTION_MS + 1), true, 'pruned');
  void store.update(HISTORY_KEY, Array.from({ length: MAX_ENTRIES }, (_, i) => ({ title: `s${i}`, artist: '', playedAt: T0 + i })));
  h.observe(B, true, T0 + MAX_ENTRIES + 1);
  assert.equal(h.newestFirst(T0 + MAX_ENTRIES + 1).length, MAX_ENTRIES);
});

test('corrupt storage is ignored, clear empties it', () => {
  const store = new MemoryStore();
  void store.update(HISTORY_KEY, [{ title: 1 }, null, 'x', { title: 'ok', artist: 'a', playedAt: T0 }]);
  const h = new SongHistory(store);
  assert.deepEqual(h.newestFirst(T0).map(e => e.title), ['ok']);
  h.clear();
  assert.equal(h.isEmpty(T0), true);
});
