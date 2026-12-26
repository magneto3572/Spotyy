// @ts-check
// Spotyy mascot motion: a 1:1 port of MascotMotion.kt (MascotMotion, MascotDirector). Pure maths, no DOM, so
// the webview (media/mascot.js) and the unit tests (src/test/mascotMotion.test.ts, checked against the Kotlin
// fixture src/test/fixtures/mascot-motion.json) run the very same code.
(function (root) {
  'use strict';
  const DEFAULT_BPM = 120;
  const ROUTINE_BEATS = 24;
  const CELEBRATE_MS = 1600;
  const NAP_AFTER_MS = 15000;
  /** Port of MascotMotion.CLOSE_GRACE_MS: one missed Spotify reading isn't "closed". */
  const CLOSE_GRACE_MS = 5000;
  const PI = Math.PI;
  const sin = Math.sin;
  const abs = Math.abs;
  const max = Math.max;
  const min = Math.min;

  function easeInOut(x) { return x < 0.5 ? 2 * x * x : 1 - (-2 * x + 2) * (-2 * x + 2) / 2; }
  function bump(x, a, b) { return x <= a || x >= b ? 0 : sin(PI * (x - a) / (b - a)); }

  function base(o) {
    return Object.assign({
      headTilt: 0, lookX: 0, shiftX: 0, happy: false, sparkle: -1, alpha: 1, footLeft: 0, footRight: 0,
    }, o);
  }

  /** Dancing (or asleep when !dancing); beats = beats danced so far, t = ms for the slow sleeping motion. */
  function dancePose(dancing, beats, t) {
    if (!dancing) {
      return base({
        hop: 0, rotation: 0, squash: 1, earLeft: -12, earRight: 12,
        tail: 6 * sin(2 * PI * t / 4000), pawLeft: 0, pawRight: 0,
        eyesClosed: true, breathe: 1 + 0.03 * sin(2 * PI * t / 3200), zPhase: (t % 2400) / 2400,
        headTilt: -6,
      });
    }
    const ph = ((beats % ROUTINE_BEATS) + ROUTINE_BEATS) % ROUTINE_BEATS;
    const beat = Math.floor(ph);
    const frac = ph - beat;
    const bounce = abs(sin(PI * ph));
    const step = max(0, sin(PI * frac));

    let hop = bounce;
    let rotation = 4 * sin(PI * ph);
    let squash = 1 + 0.09 * (1 - bounce) * (1 - bounce);
    let headTilt = 0;
    let lookX = 0;
    let shiftX = 0;
    let pawLeft = beat % 2 === 0 ? step * 0.8 : 0.15;
    let pawRight = beat % 2 === 0 ? 0.15 : step * 0.8;
    let earLeft = 16 * sin(2 * PI * ph);
    let earRight = -16 * sin(2 * PI * ph + 0.6);
    let tail = 30 * sin(3 * PI * ph);

    switch (Math.floor(beat / 4)) {
      case 0: // head bob
        hop = bounce * 0.8;
        headTilt = 13 * sin(PI * ph);
        lookX = 3.5 * sin(PI * ph);
        break;
      case 1: { // wave, then spin
        const u = (ph - 4) / 4;
        const env = min(1, 3 * sin(PI * u));
        hop = bounce * 0.6;
        pawLeft = env * (1.3 + 0.3 * sin(4 * PI * ph)) + (1 - env) * 0.15;
        pawRight = 0.2 + 0.25 * step;
        headTilt = -9 * sin(PI * u);
        lookX = -2.5 * sin(PI * u);
        rotation = 7 * sin(PI * ph / 2) * env;
        earLeft = 20 * sin(4 * PI * ph);
        if (beat === 7) rotation += 360 * easeInOut(frac);
        break;
      }
      case 2: { // side steps, then hands up
        const u = (ph - 8) / 4;
        shiftX = 8 * sin(2 * PI * u);
        headTilt = -10 * sin(2 * PI * u);
        lookX = 3 * sin(2 * PI * u);
        rotation = 6 * sin(2 * PI * u);
        hop = bounce * 0.7;
        const up = min(1, 2 * bump(ph, 9.5, 12));
        pawLeft = up * (1.25 + 0.2 * sin(2 * PI * ph)) + (1 - up) * pawLeft;
        pawRight = up * (1.25 - 0.2 * sin(2 * PI * ph)) + (1 - up) * pawRight;
        tail = 38 * sin(4 * PI * ph);
        break;
      }
      case 3: // little hops, a big jump, a reverse spin
        if (beat === 12 || beat === 13) {
          hop = 0.5 * abs(sin(2 * PI * ph));
          squash = 1 + 0.12 * (1 - hop / 0.5) * (1 - hop / 0.5);
          if (beat === 13 && frac > 0.5) squash = 1.18;
          tail = 40 * sin(4 * PI * ph);
        } else if (beat === 14) {
          hop = 1.35 * sin(PI * frac);
          squash = 0.9;
          pawLeft = 1.1 * step;
          pawRight = 1.1 * step;
          earLeft = -22 * step;
          earRight = 22 * step;
          headTilt = 0;
        } else {
          hop = bounce * 0.6;
          rotation = -360 * easeInOut(frac);
        }
        break;
      case 4: { // clapping
        const clap = abs(sin(2 * PI * ph));
        hop = bounce * 0.5;
        pawLeft = 0.6 + 0.5 * clap;
        pawRight = 0.6 + 0.5 * clap;
        headTilt = 6 * sin(PI * ph);
        earLeft = 22 * sin(4 * PI * ph);
        earRight = -22 * sin(4 * PI * ph);
        tail = 35 * sin(4 * PI * ph);
        break;
      }
      case 5: { // twist
        const u = (ph - 20) / 4;
        const env = min(1, 3 * sin(PI * u));
        const twist = sin(2 * PI * ph);
        hop = bounce * 0.35;
        rotation = 16 * twist * env;
        shiftX = 4 * twist * env;
        squash = 1 + 0.06 * abs(twist);
        lookX = -3 * twist * env;
        headTilt = -8 * twist * env;
        pawLeft = 0.5 + 0.4 * max(0, twist);
        pawRight = 0.5 + 0.4 * max(0, -twist);
        tail = 45 * twist;
        break;
      }
      default:
        break;
    }
    return base({
      hop, rotation, squash, earLeft, earRight, tail, pawLeft, pawRight,
      eyesClosed: false, breathe: 1, zPhase: -1, headTilt, lookX, shiftX,
    });
  }

  function waiting(t) {
    const blink = (t % 3300) < 160;
    const look = sin(2 * PI * t / 5200);
    const tap = max(0, sin(2 * PI * t / 900));
    return base({
      hop: 0, rotation: 0, squash: 1.06 + 0.015 * sin(2 * PI * t / 2600),
      earLeft: -4 + 5 * sin(2 * PI * t / 2100), earRight: 4 - 5 * sin(2 * PI * t / 2300 + 1),
      tail: 14 * sin(2 * PI * t / 1800), pawLeft: 0.1, pawRight: 0.1 + 0.35 * tap,
      eyesClosed: blink, breathe: 1, zPhase: -1, headTilt: 8 * look, lookX: 3.5 * look,
    });
  }

  function celebrating(since) {
    const u = min(max(since, 0), CELEBRATE_MS) / CELEBRATE_MS;
    const jumps = 2;
    const ju = (u * jumps) % 1;
    const hop = 1.2 * sin(PI * ju);
    return base({
      hop, rotation: 10 * sin(2 * PI * u * jumps), squash: hop < 0.15 ? 1.15 : 0.92,
      earLeft: -20 * sin(PI * ju), earRight: 20 * sin(PI * ju), tail: 40 * sin(6 * PI * u),
      pawLeft: 0.6 + 0.9 * sin(PI * ju), pawRight: 0.6 + 0.9 * sin(PI * ju),
      eyesClosed: false, breathe: 1, zPhase: -1, happy: true, sparkle: u,
    });
  }

  /** Port of MascotMood: ids and fallback tempos. */
  const MOOD_BPM = { chill: 84, groove: 120, hype: 140 };

  /** Port of MascotMotion.chill: a slow song sways, paws slowly up in the second half of each 8 beats. */
  function chill(beats) {
    const ph = ((beats % 8) + 8) % 8;
    const sway = sin(PI * ph / 2);
    const bounce = abs(sin(PI * ph));
    const up = bump(ph, 4, 8);
    return base({
      hop: 0.12 * bounce, rotation: 7 * sway, squash: 1 + 0.03 * (1 - bounce),
      earLeft: 7 * sin(PI * ph / 2 + 0.4), earRight: -7 * sin(PI * ph / 2 + 0.9), tail: 14 * sway,
      pawLeft: 0.15 + 0.85 * up + 0.1 * sway * up, pawRight: 0.15 + 0.85 * up - 0.1 * sway * up,
      eyesClosed: false, breathe: 1, zPhase: -1,
      headTilt: 11 * sin(PI * ph / 2 - 0.5), lookX: 2 * sway, shiftX: 3 * sway, happy: up > 0.7,
    });
  }

  /** Port of MascotMotion.hype: the same routine, bigger. */
  function hype(p) {
    return Object.assign(p, {
      hop: min(1.4, p.hop * 1.3), squash: 1 + (p.squash - 1) * 1.5,
      earLeft: p.earLeft * 1.35, earRight: p.earRight * 1.35, tail: p.tail * 1.35,
      pawLeft: min(1.7, p.pawLeft * 1.15), pawRight: min(1.7, p.pawRight * 1.15),
      headTilt: p.headTilt * 1.25, shiftX: p.shiftX * 1.25,
    });
  }

  /** Port of MascotMotion.dance(beats, tMs, mood). */
  function dance(beats, t, mood) {
    if (mood === 'chill') return chill(beats);
    if (mood === 'hype') return hype(dancePose(true, beats, t));
    return dancePose(true, beats, t);
  }

  // ---- roaming (port of MascotMotion.walkWeight / walk / roaming and MascotRoam) ----
  const WALK_STARTS = [0, 16];
  const WALK_BEATS = 4;
  const WALK_EASE = 0.5;

  /** 0 = dancing in place, 1 = walking (routine beats 0–4 and 16–20, where there are no spins). */
  function walkWeight(beats) {
    const ph = ((beats % ROUTINE_BEATS) + ROUTINE_BEATS) % ROUTINE_BEATS;
    for (const start of WALK_STARTS) {
      const u = ph - start;
      if (u >= 0 && u <= WALK_BEATS) return min(1, min(u, WALK_BEATS - u) / WALK_EASE);
    }
    return 0;
  }

  /** Walking distance per beat as a fraction of the mascot's width. */
  function stepPerBeat(mood) { return mood === 'chill' ? 0.08 : mood === 'hype' ? 0.2 : 0.14; }

  function walk(beats, mood, dir) {
    const s = sin(PI * beats);
    const bounce = abs(s);
    const k = mood === 'chill' ? 0.4 : mood === 'hype' ? 1.5 : 1;
    return base({
      hop: 0.22 * k * bounce, rotation: 5 * dir + 5 * s, squash: 1 + 0.05 * (1 - bounce),
      earLeft: 10 * k * sin(2 * PI * beats), earRight: -10 * k * sin(2 * PI * beats + 0.6),
      tail: 28 * sin(2 * PI * beats), pawLeft: 0.3 + 0.3 * s, pawRight: 0.3 - 0.3 * s,
      eyesClosed: false, breathe: 1, zPhase: -1, headTilt: 6 * sin(PI * beats), lookX: 3 * dir,
      footLeft: max(0, s), footRight: max(0, -s),
    });
  }

  const MIXED = ['hop', 'rotation', 'squash', 'earLeft', 'earRight', 'tail', 'pawLeft', 'pawRight', 'breathe',
    'headTilt', 'lookX', 'shiftX', 'footLeft', 'footRight'];
  function mix(a, b, w) {
    const out = base({ eyesClosed: false, zPhase: -1, happy: w < 0.5 ? a.happy : b.happy });
    for (const k of MIXED) out[k] = a[k] + (b[k] - a[k]) * w;
    return out;
  }

  function roaming(beats, t, mood, dir) {
    const d = dance(beats, t, mood);
    const w = walkWeight(beats);
    return w <= 0 ? d : mix(d, walk(beats, mood, dir), w);
  }

  /** Port of MascotRoam.advance: x px from the lane's left end, dir ±1; turns round at both ends. */
  function advanceRoam(r, dBeats, weight, step, lane) {
    if (lane <= 0) return { x: 0, dir: r.dir };
    let nx = r.x + r.dir * step * weight * dBeats;
    let nd = r.dir;
    if (nx > lane) { nx = 2 * lane - nx; nd = -1; }
    if (nx < 0) { nx = -nx; nd = 1; }
    return { x: min(max(nx, 0), lane), dir: nd };
  }

  /** Port of MascotMotion.pose(state, beats, tMs, sinceMs, mood, walkDir); walkDir 0 = fixed. */
  function pose(state, beats, t, since, mood, walkDir) {
    switch (state) {
      case 'DANCING': return walkDir ? roaming(beats, t, mood, walkDir) : dance(beats, t, mood);
      case 'SLEEPING': return dancePose(false, beats, t);
      case 'CLOSED': return Object.assign(dancePose(false, beats, t), { alpha: 0.5, headTilt: -10, earLeft: -18, earRight: 18 });
      case 'WAITING': return waiting(t);
      case 'CELEBRATING': return celebrating(since);
      default: return dancePose(false, beats, t);
    }
  }

  /** Port of MascotDirector. */
  class Director {
    constructor() {
      this.state = 'CLOSED';
      this.since = 0;
      this.lastTrack = null;
      this.pausedAt = -1;
      this.started = false;
      this.lastRunningAt = -1;
    }
    sinceMs(now) { return max(0, now - this.since); }
    update(now, running, playing, track, preview) {
      if (running) this.lastRunningAt = now;
      // briefly unreadable: keep doing what it was doing
      if (!running && !preview && this.started && this.lastRunningAt >= 0 && now - this.lastRunningAt < CLOSE_GRACE_MS) return this.state;
      const changed = !!(running && track != null && this.lastTrack != null && track !== this.lastTrack);
      if (running && track != null) this.lastTrack = track;
      let next;
      if (preview) next = this.state === 'CELEBRATING' && this.sinceMs(now) < CELEBRATE_MS ? this.state : 'DANCING';
      else if (!running) next = 'CLOSED';
      else if (changed && this.started) next = 'CELEBRATING';
      else if (this.state === 'CELEBRATING' && this.sinceMs(now) < CELEBRATE_MS) next = 'CELEBRATING';
      else if (playing) next = 'DANCING';
      else {
        if (this.pausedAt < 0) this.pausedAt = now;
        next = now - this.pausedAt >= NAP_AFTER_MS ? 'SLEEPING' : 'WAITING';
      }
      if (next !== 'WAITING' && next !== 'SLEEPING') this.pausedAt = -1;
      if (next !== this.state || (changed && next === 'CELEBRATING')) this.since = now;
      this.state = next;
      this.started = true;
      return next;
    }
  }

  const api = { DEFAULT_BPM, ROUTINE_BEATS, CELEBRATE_MS, NAP_AFTER_MS, CLOSE_GRACE_MS, MOOD_BPM, pose, dance, walkWeight, stepPerBeat, advanceRoam, Director };
  root.SpotyyMascotMotion = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
