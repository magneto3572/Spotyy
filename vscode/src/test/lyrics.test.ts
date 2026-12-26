import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { indexAt, parseLrc, toPlain } from '../lyrics/lrc';
import { cleanTitle, LrcRecord, pickBest, primaryArtist } from '../lyrics/matching';
import { LyricsService, toRecord, toResult } from '../lyrics/lrclib';
import { parseTrack, trackKey } from '../trackMeta';

test('LRC: timestamps, multi-stamps, offset, metadata', () => {
  const lines = parseLrc('[ar:X]\n[offset:+500]\n[00:12.00][01:30.5]Chorus\n[00:01.123] First\n\n[00:05]Second\njunk');
  assert.deepEqual(lines, [
    { timeMs: 623, text: 'First' },
    { timeMs: 4500, text: 'Second' },
    { timeMs: 11500, text: 'Chorus' },
    { timeMs: 90000, text: 'Chorus' },
  ]);
  assert.equal(indexAt(lines, 0), -1);
  assert.equal(indexAt(lines, 5000), 1);
  assert.equal(indexAt(lines, 999999), 3);
  assert.equal(toPlain(lines.slice(0, 2)), 'First\nSecond');
  assert.deepEqual(parseLrc(null), []);
});

test('track meta splits on the first " - "', () => {
  assert.deepEqual(parseTrack('Faheem Abdullah - Ishq'), { artist: 'Faheem Abdullah', title: 'Ishq' });
  assert.deepEqual(parseTrack('Queen - Bohemian Rhapsody - Remastered 2011'), { artist: 'Queen', title: 'Bohemian Rhapsody - Remastered 2011' });
  assert.deepEqual(parseTrack('Artist - '), { artist: '', title: 'Artist' });
  assert.deepEqual(parseTrack('Just a title'), { artist: '', title: 'Just a title' });
  assert.equal(parseTrack('  '), null);
  assert.equal(trackKey({ artist: ' A ', title: 'B' }), 'a|b');
});

const rec = (o: Partial<LrcRecord>): LrcRecord => ({
  trackName: 'Ishq', artistName: 'Faheem Abdullah', durationSec: 229, instrumental: false,
  syncedLyrics: null, plainLyrics: 'x', ...o,
});

test('matching: cleaning and choosing the right record', () => {
  assert.equal(cleanTitle('Song - Remastered 2011 (feat. X)'), 'Song');
  assert.equal(cleanTitle('Song (Live at Wembley)'), 'Song');
  assert.equal(primaryArtist('A, B & C'), 'A');
  const synced = rec({ syncedLyrics: '[00:01]a', durationSec: 231 });
  const plain = rec({ durationSec: 229 });
  const wrongLength = rec({ syncedLyrics: '[00:01]a', durationSec: 300 });
  const wrongSong = rec({ trackName: 'Other', syncedLyrics: '[00:01]a' });
  assert.equal(pickBest([plain, wrongLength, wrongSong, synced], 'Ishq', 'Faheem Abdullah', 229), synced);
  assert.equal(pickBest([wrongSong], 'Ishq', 'Faheem Abdullah', 229), null);
});

test('LRCLIB responses become results', () => {
  assert.equal(toRecord({ name: 'x' })?.trackName, 'x');
  assert.equal(toRecord({ artistName: 'y' }), null);
  assert.deepEqual(toResult(rec({ instrumental: true, plainLyrics: null })), { kind: 'instrumental' });
  assert.deepEqual(toResult(rec({ plainLyrics: '  ' })), { kind: 'notFound' });
  const r = toResult(rec({ syncedLyrics: '[00:01.00]Hi\n[00:02.00]There', plainLyrics: null }));
  assert.equal(r.kind, 'found');
  if (r.kind === 'found') { assert.equal(r.synced.length, 2); assert.equal(r.plain, 'Hi\nThere'); }
});

test('service: exact match, search fallback, cache, and offline', async () => {
  const urls: string[] = [];
  const svc = new LyricsService(async url => {
    urls.push(url);
    if (url.includes('/get?')) return null; // 404
    return [{ trackName: 'Ishq', artistName: 'Faheem Abdullah', duration: 229, syncedLyrics: '[00:01]Main', plainLyrics: 'Main' }];
  });
  const track = { artist: 'Faheem Abdullah', title: 'Ishq' };
  const r1 = await svc.fetch(track, 229_000);
  assert.equal(r1.kind, 'found');
  assert.match(urls[0], /\/get\?artist_name=Faheem%20Abdullah&track_name=Ishq&duration=229$/);
  assert.match(urls[1], /\/search\?track_name=Ishq&artist_name=Faheem%20Abdullah$/);
  await svc.fetch(track, 229_000);
  assert.equal(urls.length, 2, 'second fetch served from cache');

  const offline = new LyricsService(async () => { throw new Error('ENOTFOUND'); });
  const r2 = await offline.fetch(track, 0);
  assert.equal(r2.kind, 'failed');
  assert.equal(offline.cached(track), undefined, 'failures are retried, not cached');
});
