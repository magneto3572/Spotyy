import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { parseMacTrack } from '../spotify/mac';
import { GET_TRACK_SCRIPT, parseWindowsTrack } from '../spotify/windows';
import { createSpotifyService } from '../spotify';

test('mac: normal result, decimal comma, non-latin names', () => {
  const s = parseMacTrack('1|playing|65|Faheem Abdullah - Ishq|83.5|229000');
  assert.deepEqual(s, { isRunning: true, isPlaying: true, trackInfo: 'Faheem Abdullah - Ishq', volume: 65, positionMs: 83500, durationMs: 229000 });
  assert.equal(parseMacTrack('1|playing|65|A - B|83,5|229000').positionMs, 83500);
  assert.equal(parseMacTrack('1|paused|50|فہیم عبداللہ - عشق|0|0').trackInfo, 'فہیم عبداللہ - عشق');
  assert.equal(parseMacTrack('garbage').isRunning, false);
});

test('windows: parses SMTC output, tolerates a BOM, keeps UTF-8 names', () => {
  assert.deepEqual(parseWindowsTrack('1|playing|Faheem Abdullah - Ishq|75000|229000', 40),
    { isRunning: true, isPlaying: true, trackInfo: 'Faheem Abdullah - Ishq', volume: 40, positionMs: 75000, durationMs: 229000 });
  assert.equal(parseWindowsTrack('﻿1|paused|अरिजीत सिंह - तुम ही हो|0|0', 50).trackInfo, 'अरिजीत सिंह - तुम ही हो');
  assert.equal(parseWindowsTrack('﻿1|paused|x|0|0', 50).isRunning, true);
  assert.equal(parseWindowsTrack('0|stopped||0|0', 50).isRunning, false);
  assert.equal(parseWindowsTrack(null, 50).isRunning, false);
  assert.match(GET_TRACK_SCRIPT, /UTF8Encoding \$false/);
  assert.match(GET_TRACK_SCRIPT, /'IAsyncOperation`1'/);
});

test('every desktop platform gets a real backend', () => {
  assert.notEqual(createSpotifyService().constructor.name, 'NoOpSpotifyService');
});
