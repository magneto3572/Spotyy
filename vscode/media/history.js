// @ts-check
// Renderer for the History view (src/historyView.ts). Song names are inserted via textContent only.
(function () {
  'use strict';
  const vscode = window.spotyyPane('history'); // see main.js
  const app = vscode.root;

  function el(tag, cls, text) {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined) e.textContent = text;
    return e;
  }

  function render(model) {
    app.replaceChildren();
    const header = el('div', 'header');
    const titles = el('div', 'titles');
    titles.append(el('div', 'title', 'Recently played'),
      el('div', 'subtitle', 'Keeps your last ' + model.max + ' songs from the past 7 days'));
    header.append(titles);
    if (model.groups.length) {
      const count = el('span', 'subtitle', model.count + ' / ' + model.max);
      count.title = model.count + ' of the last ' + model.max + ' songs kept';
      header.append(count);
      const clear = el('button', 'clear', 'Clear');
      clear.addEventListener('click', () => vscode.postMessage({ type: 'clear' }));
      header.append(clear);
    }
    app.append(header);
    if (!model.groups.length) {
      const m = el('div', 'message');
      m.append(el('div', 'm-title', 'No songs yet'), el('div', 'm-body', 'Songs you play in Spotify show up here'));
      app.append(m);
      return;
    }
    for (const g of model.groups) {
      app.append(el('div', 'day', g.label));
      for (const s of g.items) {
        const row = el('button', 'song');
        row.title = 'Click to copy “' + (s.artist ? s.artist + ' - ' : '') + s.title + '”';
        const text = el('div', 'song-text');
        text.append(el('div', 'song-title', s.title), el('div', 'song-artist', s.artist));
        row.append(el('div', 'note', '♪'), text, el('div', 'time', s.time));
        row.addEventListener('click', () => vscode.postMessage({ type: 'copy', text: (s.artist && s.artist !== 'Unknown artist' ? s.artist + ' - ' : '') + s.title }));
        app.append(row);
      }
    }
  }

  vscode.onMessage(ev => {
    if (ev.data && ev.data.type === 'history' && ev.data.model) render(ev.data.model);
  });
  vscode.postMessage({ type: 'ready' });
})();
