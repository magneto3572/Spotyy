// @ts-check
// Renderer for the Lyrics view (src/lyricsView.ts). Lyrics come from LRCLIB and are untrusted:
// they are only ever inserted via textContent.
(function () {
  'use strict';
  const vscode = window.spotyyPane('lyrics'); // see main.js
  const app = vscode.root;

  /** @type {any} */ let model = null;
  /** @type {{positionMs:number,isPlaying:boolean,at:number}|null} */ let pos = null;
  /** @type {HTMLElement[]} */ let lineEls = [];
  /** @type {HTMLElement|null} */ let linesEl = null;
  let current = -2;
  let userScrolledAt = 0;
  let menuOpen = false;

  function el(tag, cls, text) {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined) e.textContent = text;
    return e;
  }

  function render(keepPosition) {
    const prevKey = model && model.lines ? model.lines.length + '|' + model.title : '';
    app.replaceChildren();
    const header = el('div', 'header');
    const titles = el('div', 'titles');
    titles.append(el('div', 'title', model.title), el('div', 'subtitle', model.subtitle));
    header.append(titles);

    const scriptLabel = model.scripts.find(s => s.id === model.script).label;
    const btn = el('button', 'script-btn' + (model.script !== 'ORIGINAL' ? ' active' : ''));
    btn.append(el('span', '', 'Aa'), el('span', 'chev', '▾'));
    btn.title = 'Lyrics script: ' + scriptLabel;
    btn.setAttribute('aria-label', 'Lyrics script');
    btn.setAttribute('aria-haspopup', 'menu');
    btn.setAttribute('aria-expanded', String(menuOpen));
    btn.addEventListener('click', () => { menuOpen = !menuOpen; render(true); });
    header.append(btn);
    app.append(header);

    if (menuOpen) {
      const menu = el('div', 'menu');
      menu.setAttribute('role', 'menu');
      menu.append(el('div', 'menu-head', 'Show lyrics in'));
      for (const s of model.scripts) {
        const item = el('button', 'menu-item');
        item.setAttribute('role', 'menuitemradio');
        item.setAttribute('aria-checked', String(s.id === model.script));
        item.append(el('span', 'dot'), el('span', '', s.label));
        item.addEventListener('click', () => { menuOpen = false; vscode.postMessage({ type: 'setScript', script: s.id }); });
        menu.append(item);
      }
      app.append(menu);
      const first = menu.querySelector('.menu-item[aria-checked="true"]');
      if (first instanceof HTMLElement) first.focus();
    }

    if (model.message) {
      const m = el('div', 'message');
      m.append(el('div', 'm-title', model.message.title));
      if (model.message.body) m.append(el('div', 'm-body', model.message.body));
      app.append(m);
      linesEl = null; lineEls = []; current = -2;
      return;
    }
    const oldScroll = linesEl ? linesEl.scrollTop : 0;
    linesEl = el('div', 'lines' + (model.times ? '' : ' plain'));
    linesEl.addEventListener('wheel', () => { userScrolledAt = Date.now(); }, { passive: true });
    linesEl.addEventListener('touchmove', () => { userScrolledAt = Date.now(); }, { passive: true });
    lineEls = model.lines.map(t => {
      const d = el('div', 'line' + (t.trim() === '' ? ' empty' : ''), t);
      linesEl && linesEl.append(d);
      return d;
    });
    app.append(linesEl);
    const sameSong = prevKey === model.lines.length + '|' + model.title;
    const prevCurrent = current;
    current = -2;
    if (keepPosition && !model.times) linesEl.scrollTop = oldScroll;
    // A script switch re-renders the same song: jump straight to the line, no animation.
    tick(sameSong && prevCurrent >= -1);
  }

  function positionNow() {
    if (!pos) return 0;
    return pos.isPlaying ? pos.positionMs + Math.max(0, Date.now() - pos.at) : pos.positionMs;
  }

  function indexAt(times, ms) {
    if (!times.length || ms < times[0]) return -1;
    let lo = 0, hi = times.length - 1;
    while (lo < hi) { const mid = (lo + hi + 1) >> 1; if (times[mid] <= ms) lo = mid; else hi = mid - 1; }
    return lo;
  }

  function tick(instant) {
    if (!model || model.message || !model.times || !linesEl) return;
    const idx = indexAt(model.times, positionNow());
    if (idx === current) return;
    current = idx;
    lineEls.forEach((e, i) => {
      e.classList.toggle('current', i === idx);
      e.classList.toggle('past', i < idx);
    });
    if (Date.now() - userScrolledAt < 4000) return; // the user is reading elsewhere
    const target = lineEls[Math.max(0, idx)];
    if (!target) return;
    const top = target.offsetTop - linesEl.clientHeight / 2 + target.offsetHeight / 2;
    if (instant) { linesEl.classList.add('instant'); linesEl.scrollTop = top; linesEl.classList.remove('instant'); }
    else linesEl.scrollTo({ top });
  }

  vscode.onMessage(ev => {
    const msg = ev.data;
    if (!msg || typeof msg !== 'object') return;
    if (msg.type === 'lyrics' && msg.model) {
      const keep = !!model && !!msg.model.lines && !!model.lines && model.title === msg.model.title;
      model = msg.model;
      render(keep);
    } else if (msg.type === 'position') {
      pos = { positionMs: Number(msg.positionMs) || 0, isPlaying: !!msg.isPlaying, at: Number(msg.at) || Date.now() };
      tick(false);
    }
  });
  document.addEventListener('keydown', e => { if (e.key === 'Escape' && menuOpen) { menuOpen = false; render(true); } });
  document.addEventListener('click', e => {
    if (menuOpen && e.target instanceof Element && !e.target.closest('.menu, .script-btn')) { menuOpen = false; render(true); }
  });
  setInterval(() => tick(false), 250);
  vscode.postMessage({ type: 'ready' });
})();
