// @ts-check
// Tab shell for the Spotyy sidebar view (src/mainView.ts). Loaded before the pane scripts
// (peers.js, lyrics.js, history.js, mascot.js). VS Code allows acquireVsCodeApi() only once per
// webview, so each pane gets its own small API from window.spotyyPane(name): messages to and from
// the extension carry the pane's name, and each pane keeps its own slice of the saved state.
(function () {
  'use strict';
  // eslint-disable-next-line no-undef
  const api = acquireVsCodeApi();
  const TABS = ['nearby', 'lyrics', 'history'];
  /** @type {Record<string, Array<(ev: {data: any}) => void>>} */
  const listeners = {};
  /** @type {Record<string, any>} */
  const saved = api.getState() || {};

  function save() { api.setState(saved); }

  /** @param {string} name */
  window.spotyyPane = function (name) {
    if (!listeners[name]) listeners[name] = [];
    const panes = saved.panes || (saved.panes = {});
    return {
      root: /** @type {HTMLElement} */ (document.getElementById('pane-' + name)),
      postMessage: msg => api.postMessage({ pane: name, msg }),
      getState: () => panes[name],
      setState: s => { panes[name] = s; save(); },
      /** Handlers get {data} like a window 'message' event. */
      onMessage: fn => { listeners[name].push(fn); },
    };
  };

  const tabButtons = /** @type {HTMLButtonElement[]} */ (Array.from(document.querySelectorAll('.tab')));
  /** @param {string} tab @param {boolean} tell */
  function show(tab, tell) {
    if (!TABS.includes(tab)) return;
    saved.tab = tab; save();
    for (const b of tabButtons) {
      const on = b.dataset.tab === tab;
      b.setAttribute('aria-selected', String(on));
      b.tabIndex = on ? 0 : -1;
    }
    for (const t of TABS) {
      const pane = document.getElementById('pane-' + t);
      if (pane) pane.hidden = t !== tab;
    }
    if (tell) api.postMessage({ type: 'tab', tab });
  }
  for (const b of tabButtons) {
    b.addEventListener('click', () => show(b.dataset.tab || 'nearby', true));
    b.addEventListener('keydown', e => {
      if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
      const i = TABS.indexOf(b.dataset.tab || '');
      const next = TABS[(i + (e.key === 'ArrowRight' ? 1 : TABS.length - 1)) % TABS.length];
      show(next, true);
      const nb = tabButtons.find(x => x.dataset.tab === next);
      if (nb) nb.focus();
    });
  }
  // the extension renders the page on its current tab; it answers 'shellReady' with the tab again,
  // in case it was switched while this page was still loading
  show(document.body.dataset.tab || (typeof saved.tab === 'string' ? saved.tab : 'lyrics'), false);

  window.addEventListener('message', ev => {
    const m = ev.data;
    if (!m || typeof m !== 'object') return;
    if (m.type === 'tab' && typeof m.tab === 'string') { show(m.tab, false); return; }
    if (m.type === 'mascotRoom') { document.body.classList.toggle('no-mascot', !m.on); return; }
    if (typeof m.pane === 'string' && listeners[m.pane]) {
      for (const fn of listeners[m.pane]) fn({ data: m.msg });
    }
  });
  api.postMessage({ type: 'shellReady' });
})();
