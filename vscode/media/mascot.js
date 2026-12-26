// @ts-check
// Spotyy's mascots (Toffee the bear by default, Miso, Mochi, Bao, Biscuit, Jalebi, Laddoo, Kulfi) for the VS Code Lyrics view. Same 100×100 drawings,
// colours and motion maths as the JetBrains plugin (MascotCharacter.kt / MascotPainter.kt / MascotMotion.kt),
// so they look and dance alike. VS Code has no API to draw above the status bar, so here the mascot sits in
// the corner of the Lyrics view.
(function () {
  'use strict';
  const NS = 'http://www.w3.org/2000/svg';
  // Motion and states come from media/mascotMotion.js (a 1:1 port of MascotMotion.kt, loaded first).
  const Motion = /** @type {any} */ (window).SpotyyMascotMotion;
  const SPARKLES = ['#FFD54A', '#1ED760', '#FF8FB1', '#7FD3FF'];

  function el(name, attrs, parent) {
    const e = document.createElementNS(NS, name);
    for (const k of Object.keys(attrs)) e.setAttribute(k, String(attrs[k]));
    if (parent) parent.appendChild(e);
    return e;
  }

  const EYE = '#2E2230';
  const PHONES = '#1ED760', PHONES_DARK = '#139C47';

  /** Port of MascotCharacter.kt: ids are the saved setting values. */
  const LOOKS = {
    cat: { fur: '#FFDDB5', shade: '#F5B478', outline: '#B0703E', earInner: '#FFB0A8', ears: 'pointy', tail: 'curl', catFace: true, stripes: '#AB7E54' },
    bear: { fur: '#D2A57A', shade: '#AE7F55', outline: '#6E4B33', earInner: '#F0CFAE', ears: 'round', nose: '#4A3326', muzzle: '#F3DCC3' },
    bunny: { fur: '#FFFFFF', shade: '#E9E2F1', outline: '#9C8BB0', earInner: '#FFB6C8', ears: 'long' },
    panda: { fur: '#FFFFFF', shade: '#E4E8EC', outline: '#555B63', earInner: '#4A4A4A', ears: 'round', earFill: '#2E2E2E', limbs: '#2E2E2E', eyePatches: '#2E2E2E', closedEyes: '#F2F2F2' },
    dog: { fur: '#F2D0A4', shade: '#D9A86C', outline: '#8A5A33', earInner: '#C98B55', ears: 'floppy', earFill: '#A8693D', nose: '#3B2A22', muzzle: '#FFF1DC', eyeSpot: '#B57442', tongue: true },
    fox: { fur: '#F59A4A', shade: '#D9752A', outline: '#8E4718', earInner: '#FFE9D6', ears: 'pointy', nose: '#2E2230', tail: 'bushy', earTip: '#4A2A1C', bib: '#FFF7EE', bodyW: 0.9, bodyH: 1.05 },
    hamster: { fur: '#F6C77C', shade: '#E0A456', outline: '#9C6B32', earInner: '#FFB6B0', ears: 'small', tail: 'none', cheekPuffs: true, teeth: true, chest: '#FFF6E8', bodyW: 1.12, bodyH: 0.94 },
    koala: { fur: '#B9C0C8', shade: '#939BA6', outline: '#5C636D', earInner: '#F4F1EC', ears: 'big', nose: '#3A3A40', bigNose: true, tail: 'none', chest: '#F4F1EC', bodyW: 1.05 },
  };

  // ---- colour helpers (same maths as MascotPainter.lighten/darken) ----
  function rgb(hex) {
    const n = parseInt(hex.slice(1), 16);
    return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
  }
  function hex(c) { return '#' + c.map(v => Math.trunc(v).toString(16).padStart(2, '0')).join(''); }
  function lighten(h, f) { return hex(rgb(h).map(v => v + (255 - v) * f)); }
  function darken(h, f) { return hex(rgb(h).map(v => v * (1 - f))); }

  let gradSeq = 0;

  /**
   * The 3D look, as in MascotPainter: every round part is lit like a ball (light from the top left), the body
   * gets fur tufts, a sheen and darker fur near the ground, the headphones are glossy, and a soft shadow sits on
   * the floor. All plain SVG gradients, no filters, so it stays cheap to animate.
   */
  function build(root, look) {
    const OUTLINE = look.outline, FUR = look.fur, LIMBS = look.limbs || look.fur;
    const LIMB_SHADE = look.limbs ? darken(look.limbs, 0.35) : look.shade;
    const EDGE = { stroke: OUTLINE, 'stroke-opacity': 0.745, 'stroke-width': 1.3, 'stroke-linejoin': 'round' };
    const svg = el('svg', { viewBox: '0 0 100 100', class: 'bop-svg', 'aria-hidden': 'true' }, root);
    const defs = el('defs', {}, svg);
    const pre = `sm${++gradSeq}-`;
    let n = 0;
    /** A gradient in the element's own coordinates; returns `url(#id)`. stops: [offset, colour, opacity?] */
    function grad(kind, attrs, stops) {
      const id = pre + (n++);
      const g = el(kind, { id, gradientUnits: 'userSpaceOnUse', ...attrs }, defs);
      for (const [o, c, op] of stops) el('stop', { offset: o, 'stop-color': c, 'stop-opacity': op === undefined ? 1 : op }, g);
      return `url(#${id})`;
    }
    const radial = (cx, cy, r, stops) => grad('radialGradient', { cx, cy, r }, stops);
    const linear = (x1, y1, x2, y2, stops) => grad('linearGradient', { x1, y1, x2, y2 }, stops);
    /** Port of MascotPainter.ballPaint. */
    const ball = (cx, cy, r, base, shade, lx = -1) => radial(cx + lx * 0.35 * r, cy - 0.4 * r, 1.45 * r,
      [[0, lighten(base, 0.45)], [0.3, base], [0.72, shade], [1, darken(shade, 0.25)]]);

    // floor shadow: its size and darkness follow the jump (see apply)
    const shadowFill = grad('radialGradient', { gradientUnits: 'objectBoundingBox', cx: 0.5, cy: 0.5, r: 0.5 },
      [[0, '#000', 1], [0.6, '#000', 1 / 3], [1, '#000', 0]]);

    const z = [0, 1].map(() => el('text', { 'font-family': 'sans-serif', 'font-weight': 700, fill: '#9FB4C8' }, svg));
    z.forEach(t => { t.textContent = 'z'; });

    // spare room above the mascot for the big jump, as MascotPainter's FIT
    const stage = el('g', { transform: 'translate(5 10) scale(0.9)' }, svg);
    z.forEach(t => stage.appendChild(t));
    const sparkles = SPARKLES.map(fill => el('path', { fill }, stage));
    const ground = el('ellipse', { cx: 50, cy: 95, rx: 24, ry: 3.84, fill: shadowFill }, stage);
    const body = el('g', {}, stage);

    let tail;
    if (look.tail === 'curl') {
      tail = el('g', {}, body);
      const d = 'M71 82 C88 86 95 70 87 58';
      el('path', { d, fill: 'none', stroke: OUTLINE, 'stroke-opacity': 0.745, 'stroke-width': 8.4, 'stroke-linecap': 'round' }, tail);
      el('path', { d, fill: 'none', 'stroke-width': 5.8, 'stroke-linecap': 'round',
        stroke: linear(80, 62, 90, 76, [[0, lighten(FUR, 0.35)], [1, darken(look.shade, 0.12)]]) }, tail);
    } else if (look.tail === 'bushy') {
      // a big fluffy fox tail sweeping up behind, with a white tip (MascotPainter TailStyle.BUSHY)
      tail = el('g', {}, body);
      const t = el('g', { transform: 'rotate(35 80 74)' }, tail);
      const tipClip = pre + 'tail';
      el('ellipse', { cx: 81, cy: 62, rx: 9, ry: 18 }, el('clipPath', { id: tipClip }, defs));
      el('ellipse', { cx: 81, cy: 62, rx: 9, ry: 18, fill: ball(81, 62, 18, FUR, look.shade), ...EDGE }, t);
      el('ellipse', { cx: 81, cy: 47, rx: 11, ry: 7, fill: ball(81, 47, 8, '#FFF7EE', '#E8DCCF'), 'clip-path': `url(#${tipClip})` }, t);
      el('ellipse', { cx: 81, cy: 62, rx: 9, ry: 18, fill: 'none', ...EDGE }, t);
    } else if (look.tail === 'none') {
      tail = el('g', {}, body);
    } else {
      tail = el('g', {}, body);
      const puffs = [[81, 74, 8], [81, 71, 5], [86, 75, 5], [82, 79, 5], [78, 76, 5]];
      const fill = ball(81, 74, 9, FUR, look.shade);
      for (const [cx, cy, r] of puffs) el('circle', { cx, cy, r, fill: OUTLINE, 'fill-opacity': 0.745, stroke: OUTLINE, 'stroke-opacity': 0.745, 'stroke-width': 1.3 }, tail);
      for (const [cx, cy, r] of puffs) el('circle', { cx, cy, r, fill }, tail);
    }

    /** One ear (port of MascotPainter.ear): the right one is the left one mirrored across x = 50. */
    function ear(parent, right) {
      const outer = el('g', right ? { transform: 'translate(100 0) scale(-1 1)' } : {}, parent);
      const g = el('g', {}, outer);
      const fill = look.earFill || FUR;
      const fillShade = look.earFill ? darken(look.earFill, 0.4) : look.shade;
      const lx = right ? 1 : -1; // mirrored: keep the highlight on the left on screen
      const inner = (cx, cy, r) => radial(cx, cy + r * 0.5, r * 1.4, [[0, lighten(look.earInner, 0.15)], [1, darken(look.earInner, 0.25)]]);
      if (look.ears === 'pointy') {
        el('path', { d: 'M20 45 L23 17 L43 33 Z', fill: ball(29, 33, 14, fill, fillShade, lx), ...EDGE }, g);
        el('path', { d: 'M25 38 L26 25 L36 33 Z', fill: inner(29, 33, 8) }, g);
        if (look.earTip) el('path', { d: 'M21.5 31 L23 17 L33 25 Z', fill: look.earTip }, g);
        return { g, pivot: [34, 40], extra: 0, mirrored: right };
      }
      if (look.ears === 'long') {
        el('ellipse', { cx: 38, cy: 27, rx: 7, ry: 15, fill: ball(38, 27, 15, fill, fillShade, lx), ...EDGE }, g);
        el('ellipse', { cx: 38, cy: 27.5, rx: 3.5, ry: 10.5, fill: inner(38, 27.5, 11) }, g);
        return { g, pivot: [40, 38], extra: -12, mirrored: right };
      }
      if (look.ears === 'floppy') {
        // puppy ears hang down beside the head, swinging from the top
        el('ellipse', { cx: 14.5, cy: 48.5, rx: 6.5, ry: 13.5, fill: ball(14.5, 48.5, 13.5, fill, fillShade, lx), ...EDGE }, g);
        return { g, pivot: [26, 33], extra: 0, damp: 0.5, mirrored: right };
      }
      if (look.ears === 'small') {
        el('circle', { cx: 31, cy: 31, r: 6.5, fill: ball(31, 31, 6.5, fill, fillShade, lx), ...EDGE }, g);
        el('circle', { cx: 31, cy: 31, r: 3.5, fill: inner(31, 31, 3.5) }, g);
        return { g, pivot: [34, 38], extra: 0, mirrored: right };
      }
      if (look.ears === 'big') {
        el('circle', { cx: 25, cy: 33, r: 13, fill: ball(25, 33, 13, fill, fillShade, lx), ...EDGE }, g);
        el('circle', { cx: 25, cy: 33, r: 8, fill: inner(25, 33, 8) }, g);
        return { g, pivot: [36, 43], extra: 0, mirrored: right };
      }
      el('circle', { cx: 28, cy: 33, r: 10, fill: ball(28, 33, 10, fill, fillShade, lx), ...EDGE }, g);
      el('circle', { cx: 28, cy: 33, r: 5.5, fill: inner(28, 33, 6) }, g);
      return { g, pivot: [36, 43], extra: 0, mirrored: right };
    }
    const earsG = el('g', {}, body); // tips over with the head
    const earL = ear(earsG, false);
    const earR = ear(earsG, true);

    // body: a lit ball of fur (union of circles; the outline is a slightly larger copy behind it)
    const circles = [[50, 62, 27]];
    for (let i = 0; i < 18; i++) {
      const a = 2 * Math.PI * i / 18;
      circles.push([50 + 26 * Math.cos(a), 62 + 25 * Math.sin(a), 5.5]);
    }
    const clipId = pre + 'body';
    const clip = el('clipPath', { id: clipId }, defs);
    for (const [cx, cy, r] of circles) el('circle', { cx, cy, r }, clip);
    const outlineG = el('g', { opacity: 0.745 }, body);
    for (const [cx, cy, r] of circles) el('circle', { cx, cy, r: r + 0.65, fill: OUTLINE }, outlineG);
    const furFill = ball(50, 62, 32, FUR, look.shade);
    for (const [cx, cy, r] of circles) el('circle', { cx, cy, r, fill: furFill }, body);
    const fur = el('g', { 'clip-path': `url(#${clipId})` }, body);
    // darker fur near the floor
    el('rect', { x: 15, y: 30, width: 70, height: 70,
      fill: linear(0, 74, 0, 94, [[0, '#000', 0], [1, darken(look.shade, 0.45), 120 / 255]]) }, fur);
    // tufts that follow the fur: lighter in the light, darker in shadow (same maths as furDetails)
    for (let i = 0; i < 40; i++) {
      const ang = 2 * Math.PI * i / 40 + 0.05;
      const r = 22.5 + 2.5 * ((i * 7) % 3);
      const x = 50 + r * Math.cos(ang);
      const y = 62 + r * 0.93 * Math.sin(ang);
      const lit = Math.cos(ang - Math.PI * 1.25);
      const [col, alpha] = lit > 0.2
        ? [lighten(FUR, 0.6), Math.trunc(90 * lit)]
        : [darken(look.shade, 0.25), Math.min(110, Math.max(0, Math.trunc(70 * (0.4 - lit))))];
      const dx = 3.2 * Math.cos(ang + 0.5);
      const dy = 3.2 * Math.sin(ang + 0.5);
      el('path', { d: `M${x - dx} ${y - dy} Q${x + 0.8 * Math.cos(ang)} ${y + 0.8 * Math.sin(ang)} ${x + dx} ${y + dy}`,
        fill: 'none', stroke: col, 'stroke-opacity': alpha / 255, 'stroke-width': 1.1, 'stroke-linecap': 'round' }, fur);
    }
    // glossy sheen
    el('ellipse', { cx: 37, cy: 44, rx: 15, ry: 14, fill: radial(37, 44, 15, [[0, '#fff', 120 / 255], [1, '#fff', 0]]) }, fur);
    // soft, lighter belly
    el('ellipse', { cx: 50, cy: 75.5, rx: 15, ry: 12.5,
      fill: radial(50, 75, 15, [[0, '#fff', 150 / 255], [0.6, '#fff', 80 / 255], [1, '#fff', 0]]) }, body);
    if (look.chest) {
      // fluffy chest patch with a scalloped top edge
      const chestFill = ball(50, 76, 12, look.chest, darken(look.chest, 0.1));
      el('ellipse', { cx: 50, cy: 78, rx: 12, ry: 8, fill: chestFill }, body);
      for (const x of [41, 47, 53]) el('circle', { cx: x + 3, cy: 70.5, r: 3, fill: chestFill }, body);
    }
    if (look.cheekPuffs) {
      for (const cx of [28, 72]) el('ellipse', { cx, cy: 64, rx: 11, ry: 8.5, fill: ball(cx, 64, 11, lighten(FUR, 0.15), look.shade), ...EDGE }, body);
    }

    // feet lift in turn while walking (apply moves the groups)
    const feet = [40, 60].map(fx => {
      const g = el('g', {}, body);
      el('ellipse', { cx: fx, cy: 91, rx: 7, ry: 4, fill: ball(fx, 91, 7.5, LIMBS, LIMB_SHADE), ...EDGE }, g);
      return g;
    });
    const paw = x => {
      const g = el('g', {}, body);
      el('ellipse', { cx: x, cy: 73, rx: 5, ry: 6, fill: ball(x, 73, 6.5, LIMBS, LIMB_SHADE), ...EDGE }, g);
      return { g, x };
    };
    const pawL = paw(29);
    const pawR = paw(71);

    const head = el('g', {}, body); // face + headphones, tilted together
    const face = el('g', {}, head); // turns left/right
    if (look.eyePatches) {
      for (const [cx, deg] of [[40, 25], [60, -25]]) {
        el('ellipse', { cx, cy: 55, rx: 8.5, ry: 10, transform: `rotate(${deg} ${cx} 55)`,
          fill: ball(cx, 55, 10, lighten(look.eyePatches, 0.12), darken(look.eyePatches, 0.3)) }, face);
      }
    }
    if (look.bib) {
      // light cheeks and chin, like a fox's face (clipped to the body)
      const bibG = el('g', { 'clip-path': `url(#${clipId})` }, face);
      const bibFill = ball(50, 64, 16, look.bib, darken(look.bib, 0.08));
      for (const [cx, cy, rx, ry] of [[40, 64.5, 11, 7.5], [60, 64.5, 11, 7.5], [50, 67, 10, 7]]) el('ellipse', { cx, cy, rx, ry, fill: bibFill }, bibG);
    }
    if (look.eyeSpot) el('ellipse', { cx: 59, cy: 53.5, rx: 8.5, ry: 9, fill: ball(59, 54, 10, lighten(look.eyeSpot, 0.1), darken(look.eyeSpot, 0.25)) }, face);
    if (look.muzzle) el('ellipse', { cx: 50, cy: 63.5, rx: 9, ry: 6.5, fill: ball(50, 63.5, 9.5, look.muzzle, darken(look.muzzle, 0.12)) }, face);
    if (look.catFace) {
      const stripes = el('g', { stroke: look.stripes, 'stroke-width': 2.2, 'stroke-linecap': 'round' }, face);
      el('path', { d: 'M44 37 V42.5 M50 35.5 V42 M56 37 V42.5' }, stripes);
      const whiskers = el('g', { stroke: OUTLINE, 'stroke-width': 1.1, 'stroke-linecap': 'round', fill: 'none' }, face);
      el('path', { d: 'M30 62 L19 60 M70 62 L81 60 M30 65 L19 66.5 M70 65 L81 66.5' }, whiskers);
    }
    for (const cx of [33.5, 66.5]) {
      el('ellipse', { cx, cy: 64, rx: 7, ry: 4.5, fill: radial(cx, 64, 6.5, [[0, '#FF8CA5', 170 / 255], [1, '#FF8CA5', 0]]) }, face);
    }
    const open = el('g', {}, face);
    for (const ex of [41, 59]) {
      el('ellipse', { cx: ex, cy: 54, rx: 6, ry: 7, fill: radial(ex, 58, 9, [[0, '#7A5A86'], [0.45, '#3A2A40'], [1, EYE]]) }, open);
      el('circle', { cx: ex + 1, cy: 51.5, r: 2.5, fill: '#fff' }, open);
      el('circle', { cx: ex - 2.8, cy: 57.2, r: 1.2, fill: '#fff' }, open);
      el('ellipse', { cx: ex - 3, cy: 49.5, rx: 1.5, ry: 1, fill: '#fff', 'fill-opacity': 70 / 255 }, open);
    }
    const closed = el('g', { fill: 'none', stroke: look.closedEyes || EYE, 'stroke-width': 2.2, 'stroke-linecap': 'round' }, face);
    el('path', { d: 'M35.36 56.04 A6 4.5 0 0 0 46.64 56.04' }, closed);
    el('path', { d: 'M53.36 56.04 A6 4.5 0 0 0 64.64 56.04' }, closed);
    const happy = el('g', { fill: 'none', stroke: look.closedEyes || EYE, 'stroke-width': 2.4, 'stroke-linecap': 'round' }, face);
    el('path', { d: 'M35.362 53.29 A6 5 0 0 1 46.638 53.29' }, happy);
    el('path', { d: 'M53.362 53.29 A6 5 0 0 1 64.638 53.29' }, happy);
    const noseColour = look.nose || '#E77F8E';
    const [ncx, ncy, nw, nh] = look.bigNose ? [50, 58, 11, 10] : look.muzzle ? [50, 61.6, 5.6, 4] : [50, 62, 4, 3];
    el('ellipse', { cx: ncx, cy: ncy, rx: nw / 2, ry: nh / 2,
      fill: radial(ncx - 0.6, ncy - 0.8, nw * 0.7, [[0, lighten(noseColour, 0.3)], [1, darken(noseColour, 0.15)]]) }, face);
    el('ellipse', { cx: ncx - 0.13 * nw, cy: ncy - nh / 2 + 0.5 + 0.15 * nh, rx: 0.15 * nw, ry: 0.15 * nh, fill: '#fff', 'fill-opacity': 170 / 255 }, face);
    el('path', { d: 'M45.5 63.5 A2.25 2 0 0 0 50 63.5 A2.25 2 0 0 0 54.5 63.5', fill: 'none', stroke: EYE, 'stroke-width': 1.4, 'stroke-linecap': 'round' }, face);
    if (look.tongue) {
      el('rect', { x: 47.6, y: 64.2, width: 4.8, height: 5.6, rx: 2, fill: linear(0, 64, 0, 70, [[0, '#FF8FA3'], [1, '#E85C78']]) }, face);
      el('path', { d: 'M50 65 V67.8', stroke: '#C94763', 'stroke-width': 0.7, 'stroke-linecap': 'round' }, face);
    }
    if (look.teeth) {
      for (const x of [48, 50.1]) el('rect', { x, y: 64, width: 1.9, height: 2.8, fill: '#fff', stroke: OUTLINE, 'stroke-opacity': 160 / 255, 'stroke-width': 0.5 }, face);
    }

    // glossy headphones: shadow on the fur, band with a shine line, cushions and lit cups
    const band = 'M77.57 49.83 A28 24 0 0 0 22.43 49.83';
    const round = { fill: 'none', 'stroke-linecap': 'round' };
    el('path', { d: 'M77.168 49.694 A28 24 0 0 0 22.832 49.694', ...round, stroke: '#000', 'stroke-opacity': 40 / 255, 'stroke-width': 7.5 }, head);
    el('path', { d: band, ...round, stroke: PHONES_DARK, 'stroke-width': 6.5 }, head);
    el('path', { d: band, ...round, stroke: linear(0, 28, 0, 52, [[0, lighten(PHONES, 0.25)], [1, PHONES]]), 'stroke-width': 4.4 }, head);
    el('path', { d: 'M65.487 33.759 A27 23 0 0 0 32.645 34.982', ...round, stroke: '#fff', 'stroke-opacity': 140 / 255, 'stroke-width': 1.2 }, head);
    for (const x of [17, 73]) {
      const inner = x < 50 ? x + 7 : x - 2;
      el('rect', { x: inner, y: 46.5, width: 5, height: 14, rx: 2, fill: linear(inner, 0, inner + 5, 0, [[0, '#3A3F44'], [1, '#22262A']]) }, head);
      el('rect', { x, y: 45, width: 10, height: 17, rx: 3.5, stroke: darken(PHONES_DARK, 0.2), 'stroke-width': 1.2,
        fill: radial(x + 3, 49, 12, [[0, lighten(PHONES, 0.35)], [0.5, PHONES], [1, darken(PHONES_DARK, 0.15)]]) }, head);
      el('ellipse', { cx: x + 3.5, cy: 50.5, rx: 1.3, ry: 3, fill: '#fff', 'fill-opacity': 180 / 255 }, head);
    }
    return { look, svg, stage, ground, feet, body, tail, earsG, earL, earR, pawL, pawR, head, face, open, closed, happy, z, sparkles };
  }

  /** Applies a pose; mirrors the transform order in MascotPainter.paint. */
  function apply(p, parts) {
    const sx = p.squash * p.breathe * (parts.look.bodyW || 1);
    const sy = (2 - p.squash) * p.breathe * (parts.look.bodyH || 1);
    parts.body.setAttribute('transform',
      `translate(${p.shiftX} ${-p.hop * 16}) translate(50 93) scale(${sx} ${sy}) translate(-50 -93) rotate(${p.rotation} 50 62)`);
    parts.tail.setAttribute('transform', `rotate(${p.tail} 72 76)`);
    parts.feet[0].setAttribute('transform', `translate(0 ${-5 * p.footLeft})`);
    parts.feet[1].setAttribute('transform', `translate(0 ${-5 * p.footRight})`);
    parts.earsG.setAttribute('transform', `rotate(${p.headTilt} 50 62)`);
    parts.head.setAttribute('transform', `rotate(${p.headTilt} 50 62)`);
    parts.face.setAttribute('transform', `translate(${p.lookX} 0)`);
    parts.stage.setAttribute('opacity', String(p.alpha));
    // the right ear is drawn mirrored, so its angle is negated in its own space (as in MascotPainter.ear)
    for (const [e, deg] of [[parts.earL, p.earLeft], [parts.earR, p.earRight]]) {
      const a = (e.mirrored ? -deg : deg) * (e.damp || 1) + e.extra;
      e.g.setAttribute('transform', `rotate(${a} ${e.pivot[0]} ${e.pivot[1]})`);
    }
    // rotate about the wrist, then lift (the same as drawing the paw higher, as MascotPainter.paw does)
    const paw = (o, lift, side) => o.g.setAttribute('transform', `rotate(${side * 35 * lift} ${o.x} 77) translate(0 ${-8 * lift})`);
    paw(parts.pawL, p.pawLeft, -1);
    paw(parts.pawR, p.pawRight, 1);
    // floor shadow: smaller and lighter the higher it jumps (MascotPainter.groundShadow)
    const up = Math.min(1, Math.max(0, p.hop / 1.35));
    const w = 48 * (1 - 0.4 * up);
    parts.ground.setAttribute('cx', String(50 + p.shiftX));
    parts.ground.setAttribute('rx', String(w / 2));
    parts.ground.setAttribute('ry', String(w / 2 * 0.16));
    parts.ground.setAttribute('opacity', String(Math.trunc(95 * (1 - 0.55 * up)) / 255));
    parts.open.setAttribute('display', !p.happy && !p.eyesClosed ? 'inline' : 'none');
    parts.closed.setAttribute('display', !p.happy && p.eyesClosed ? 'inline' : 'none');
    parts.happy.setAttribute('display', p.happy ? 'inline' : 'none');
    const spots = [[12, 40], [88, 34], [22, 14], [80, 10]];
    parts.sparkles.forEach((e, i) => {
      const r = p.sparkle < 0 ? 0 : 7.5 * Math.sin(Math.PI * ((p.sparkle * 2 + i * 0.25) % 1));
      if (r <= 0.2) { e.setAttribute('display', 'none'); return; }
      const [x, y] = spots[i];
      e.setAttribute('display', 'inline');
      e.setAttribute('d', `M${x} ${y - r} Q${x} ${y} ${x + r} ${y} Q${x} ${y} ${x} ${y + r} Q${x} ${y} ${x - r} ${y} Q${x} ${y} ${x} ${y - r} Z`);
    });
    parts.z.forEach((t, k) => {
      if (p.zPhase < 0) { t.setAttribute('display', 'none'); return; }
      const q = (p.zPhase + k * 0.5) % 1;
      const alpha = Math.max(0, Math.min(1, q < 0.2 ? q / 0.2 : 1 - (q - 0.2) / 0.8));
      t.setAttribute('display', 'inline');
      t.setAttribute('x', String(76 + 10 * q));
      t.setAttribute('y', String(42 - 24 * q));
      t.setAttribute('font-size', String(9 + 7 * q));
      t.setAttribute('opacity', String(alpha));
    });
  }

  const root = document.createElement('div');
  root.className = 'bop hidden';
  root.title = 'Dances while music plays (Spotyy: Choose Mascot…)';
  document.body.appendChild(root);
  let character = 'bear';
  let parts = build(root, LOOKS.bear);
  const img = document.createElement('img');
  img.className = 'bop-img hidden';
  img.alt = '';
  root.appendChild(img);
  const zImg = document.createElement('div');
  zImg.className = 'bop-z hidden';
  zImg.textContent = 'z';
  root.appendChild(zImg);

  let state = { enabled: false, running: false, playing: false, track: null, bpm: Motion.DEFAULT_BPM, mood: 'groove', preview: false, image: null, roaming: true };
  /** Roaming: x px from the left end of the lane along the bottom of the view; null until placed. */
  let roam = null;
  const ROAM_MARGIN = 12; // clear of the scrollbar; same as .bop right in main.css
  // small steps near its corner: at most twice its own width, and never outside the view
  const laneWidth = () => Math.max(0, Math.min(window.innerWidth - root.offsetWidth - 2 * ROAM_MARGIN, 2 * root.offsetWidth));
  // body.mascot-left (Spotyy view in the right-hand Side Bar): the lane starts at the left edge
  const onLeft = () => document.body.classList.contains('mascot-left');
  const laneLeft = () => onLeft() ? ROAM_MARGIN : Math.max(ROAM_MARGIN, window.innerWidth - root.offsetWidth - ROAM_MARGIN - laneWidth());
  function place() {
    if (!state.roaming) { roam = null; root.style.left = ''; root.style.right = ''; return; }
    const lane = laneWidth();
    if (!roam) roam = onLeft() ? { x: 0, dir: 1 } : { x: lane, dir: -1 }; // starts in its usual corner, heading inwards
    root.style.right = 'auto';
    root.style.left = `${laneLeft() + Math.min(Math.max(roam.x, 0), lane)}px`;
  }
  const director = new Motion.Director();
  let sizePct = 100;
  let beats = 0;
  /** Swaps the drawn character; the image and z elements stay. */
  function setCharacter(id) {
    const look = Object.prototype.hasOwnProperty.call(LOOKS, id) ? LOOKS[id] : LOOKS.bear;
    const next = look === LOOKS[id] ? id : 'bear';
    if (next === character) return;
    character = next;
    parts.svg.remove();
    parts = build(root, look);
    root.insertBefore(parts.svg, root.firstChild);
  }
  const start = Date.now();
  let lastFrame = 0;

  function frame(now) {
    requestAnimationFrame(frame);
    if (!state.enabled || document.hidden) return;
    const wall = Date.now();
    const st = director.update(wall, state.running, state.playing, state.track, state.preview);
    // ~30 fps while awake, ~11 fps asleep
    if (now - lastFrame < (st === 'SLEEPING' || st === 'CLOSED' ? 90 : 33)) return;
    if (st === 'DANCING' && lastFrame > 0) {
      const db = Math.min(Math.max(now - lastFrame, 0), 250) / (60000 / state.bpm);
      beats += db;
      if (state.roaming && roam) {
        roam = Motion.advanceRoam(roam, db, Motion.walkWeight(beats), Motion.stepPerBeat(state.mood) * root.offsetWidth, laneWidth());
      }
    }
    lastFrame = now;
    if (state.roaming) place();
    const p = Motion.pose(st, beats, wall - start, director.sinceMs(wall), state.mood, state.roaming ? (roam ? roam.dir : -1) : 0);
    if (state.image) {
      const box = 52 * sizePct / 100;
      img.style.opacity = String(p.alpha);
      img.style.transform = `translate(${p.shiftX / 100 * box}px, ${-p.hop * box * 0.16}px) scale(${p.squash * p.breathe}, ${(2 - p.squash) * p.breathe}) rotate(${p.rotation}deg)`;
      img.classList.toggle('asleep', p.eyesClosed && p.zPhase >= 0);
      zImg.classList.toggle('hidden', p.zPhase < 0);
      if (p.zPhase >= 0) zImg.style.transform = `translate(${p.zPhase * 6}px, ${-p.zPhase * 14}px)`;
      if (p.zPhase >= 0) zImg.style.opacity = String(p.zPhase < 0.2 ? p.zPhase / 0.2 : 1 - (p.zPhase - 0.2) / 0.8);
    } else {
      apply(p, parts);
    }
  }
  requestAnimationFrame(frame);

  window.spotyyPane('lyrics').onMessage(ev => {
    const m = ev.data;
    if (!m || m.type !== 'mascot') return;
    const image = typeof m.image === 'string' && m.image.startsWith('data:image/') ? m.image : null;
    const bpm = typeof m.bpm === 'number' && m.bpm >= 60 && m.bpm <= 200 ? m.bpm : Motion.DEFAULT_BPM;
    state = {
      enabled: !!m.enabled, running: !!m.running, playing: !!m.playing,
      track: typeof m.track === 'string' ? m.track : null, bpm, preview: !!m.preview, image,
      mood: m.mood === 'chill' || m.mood === 'hype' ? m.mood : 'groove',
      roaming: m.movement !== 'fixed',
    };
    if (typeof m.character === 'string') setCharacter(m.character);
    // size in percent (50–200) of the normal 56 px; it grows up and to the left from the corner
    const size = typeof m.size === 'number' && m.size >= 50 && m.size <= 200 ? m.size : 100;
    if (size !== sizePct) {
      sizePct = size;
      root.style.width = root.style.height = `${Math.round(56 * size / 100)}px`;
      img.style.width = img.style.height = `${Math.round(52 * size / 100)}px`;
    }
    place();
    root.classList.toggle('hidden', !state.enabled);
    parts.svg.classList.toggle('hidden', !!image);
    img.classList.toggle('hidden', !image);
    if (!image) zImg.classList.add('hidden');
    if (image && img.src !== image) img.src = image;
    if (!image) img.removeAttribute('src');
  });
})();
