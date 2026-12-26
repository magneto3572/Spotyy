import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'fs';
import { join } from 'path';
import { DEFAULT_BPM, estimateTempo, guessMood, songVibe, MOOD_BPM } from '../mascot';

// The webview's motion code, run under plain Node.
// eslint-disable-next-line @typescript-eslint/no-require-imports
const Motion = require(join(__dirname, '../../media/mascotMotion.js')) as {
  pose(state: string, beats: number, t: number, since: number, mood?: string, walkDir?: number): Record<string, number | boolean>;
  walkWeight(beats: number): number;
  advanceRoam(r: { x: number; dir: number }, dBeats: number, weight: number, step: number, lane: number): { x: number; dir: number };
  MOOD_BPM: Record<string, number>;
  Director: new () => { update(now: number, running: boolean, playing: boolean, track: string | null, preview?: boolean): string };
  CELEBRATE_MS: number; NAP_AFTER_MS: number; DEFAULT_BPM: number; CLOSE_GRACE_MS: number;
};

type Case = { state: string; mood: string; walk: number; beats: number; t: number; since: number; pose: Record<string, number | boolean> };
const fixture = JSON.parse(readFileSync(join(__dirname, '../../src/test/fixtures/mascot-motion.json'), 'utf8')) as Case[];

test('mascot motion matches the JetBrains plugin pose for pose', () => {
  assert.ok(fixture.length > 300);
  let checked = 0;
  for (const c of fixture) {
    const p = Motion.pose(c.state, c.beats, c.t, c.since, c.mood, c.walk);
    for (const [k, want] of Object.entries(c.pose)) {
      const got = p[k];
      if (typeof want === 'boolean') assert.equal(got, want, `${c.state} beats=${c.beats} ${k}`);
      else assert.ok(Math.abs((got as number) - want) < 1e-6, `${c.state}/${c.mood}/walk${c.walk} beats=${c.beats} t=${c.t} ${k}: ${got} vs ${want}`);
      checked++;
    }
  }
  assert.ok(checked > 5000);
});

test('mascot director: dance, celebrate a new song, wait, nap, Spotify closed', () => {
  const d = new Motion.Director();
  assert.equal(d.update(0, false, false, null), 'CLOSED');
  assert.equal(d.update(1000, true, true, 'a'), 'DANCING');
  assert.equal(d.update(2000, true, true, 'b'), 'CELEBRATING');
  assert.equal(d.update(2000 + Motion.CELEBRATE_MS, true, true, 'b'), 'DANCING');
  assert.equal(d.update(10_000, true, false, 'b'), 'WAITING');
  assert.equal(d.update(10_000 + Motion.NAP_AFTER_MS, true, false, 'b'), 'SLEEPING');
  assert.equal(d.update(40_000, true, true, 'b'), 'DANCING');
  // one missed reading changes nothing; closed only after CLOSE_GRACE_MS (same as Kotlin)
  assert.equal(d.update(42_000, false, false, null), 'DANCING');
  assert.equal(d.update(42_000 + Motion.CLOSE_GRACE_MS, false, false, null), 'CLOSED');
  assert.equal(d.update(48_000, true, true, 'b'), 'DANCING');
  assert.equal(d.update(49_000, false, false, null, true), 'DANCING');
});

test('dance tempo from lyrics speed, same as Kotlin', () => {
  const song = (words: number, lineMs: number) =>
    Array.from({ length: 30 }, (_, i) => ({ timeMs: i * lineMs, text: Array(words).fill('la').join(' ') }));
  const ballad = estimateTempo(song(4, 4000))!;
  const pop = estimateTempo(song(6, 3000))!;
  assert.ok(ballad < pop && pop < estimateTempo(song(14, 3000))!);
  assert.equal(estimateTempo(song(14, 3000)), 150);
  assert.equal(pop % 5, 0);
  assert.equal(estimateTempo(song(1, 1000).slice(0, 5)), null);
  assert.equal(estimateTempo([{ timeMs: 0, text: 'दिल ♪' }]), null);
  assert.equal(DEFAULT_BPM, Motion.DEFAULT_BPM);
  // the exact numbers Kotlin gives (MascotTest)
  assert.equal(ballad, 90);
  assert.equal(pop, 115);
});

type MoodCase = { artist: string; title: string; mood: string | null };
const moods = JSON.parse(readFileSync(join(__dirname, '../../src/test/fixtures/mascot-mood.json'), 'utf8')) as MoodCase[];

test('song mood guess matches the JetBrains plugin', () => {
  assert.ok(moods.length >= 15);
  for (const c of moods) assert.equal(guessMood(c.artist, c.title), c.mood, `${c.artist} - ${c.title}`);
  assert.ok(fixture.some(c => c.mood === 'chill') && fixture.some(c => c.mood === 'hype'));
});

test('song vibe: mood from the name, else the lyrics; tempo kept in the mood\'s range (same as Kotlin)', () => {
  assert.deepEqual(songVibe('Arijit Singh', 'Tum Hi Ho', null), { mood: 'chill', bpm: 84 });
  assert.deepEqual(songVibe('Arijit Singh', 'Tum Hi Ho', 140), { mood: 'chill', bpm: 100 });
  assert.deepEqual(songVibe('Badshah', 'Paani Paani', 110), { mood: 'hype', bpm: 130 });
  assert.deepEqual(songVibe('Badshah', 'Paani Paani', null), { mood: 'hype', bpm: 140 });
  assert.deepEqual(songVibe('Coldplay', 'Yellow', 140), { mood: 'hype', bpm: 140 });
  assert.deepEqual(songVibe('Coldplay', 'Yellow', 90), { mood: 'chill', bpm: 90 });
  assert.deepEqual(songVibe('Coldplay', 'Yellow', null), { mood: 'groove', bpm: DEFAULT_BPM });
  assert.deepEqual(MOOD_BPM, Motion.MOOD_BPM);
});

type RoamStep = { beats: number; db: number; x: number; dir: number };
const roamSteps = JSON.parse(readFileSync(join(__dirname, '../../src/test/fixtures/mascot-roam.json'), 'utf8')) as RoamStep[];

test('roaming walk matches the JetBrains plugin step by step, turning at both ends', () => {
  let r = { x: 120, dir: -1 };
  let beats = 0;
  for (const st of roamSteps) {
    beats += st.db;
    r = Motion.advanceRoam(r, st.db, Motion.walkWeight(beats), 27, 300);
    assert.ok(Math.abs(beats - st.beats) < 1e-6);
    assert.ok(Math.abs(r.x - st.x) < 1e-6, `x ${r.x} vs ${st.x}`);
    assert.equal(r.dir, st.dir);
  }
  assert.ok(roamSteps.some(s => s.dir === 1) && roamSteps.some(s => s.dir === -1));
  assert.ok(fixture.some(c => c.walk === 1) && fixture.some(c => c.walk === -1));
});
