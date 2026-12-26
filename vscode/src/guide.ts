/**
 * "How to use Spotyy": one page that explains every feature and where to find it in VS Code. Opened from the
 * ⓘ button on the Spotyy views and the "Spotyy: How to Use" command. Lists (scripts, characters, history size)
 * come from the code so the guide never falls out of date. No `vscode` import (unit-tested); JetBrains mirror:
 * SpotyyGuide.kt.
 */
import { SCRIPTS } from './lyrics/script/transliterator';
import { MASCOT_CHARACTERS } from './mascot';
import { MAX_ENTRIES } from './history';

const esc = (s: string): string => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

/** The guide's body HTML (static text only; nothing from the network or the user). */
export function guideBody(): string {
  const scripts = SCRIPTS.filter(s => s.id !== 'ORIGINAL').map(s => esc(s.label)).join(', ');
  const characters = MASCOT_CHARACTERS.map(c => `${c.name} (${c.animal})`).join(', ');
  return `
<h1>How to use Spotyy</h1>
<p>Start the <b>Spotify desktop app</b> and play a song. Spotyy finds it on its own; no login or setup is needed.</p>

<h2>▶ Status bar controls (bottom of the window)</h2>
<ul>
  <li><b>Song name</b>: the artist and song playing now.</li>
  <li><b>⏮ ⏯ ⏭</b>: previous, play/pause and next. The ring around play shows how far into the song you are.</li>
  <li><b>Volume</b>: click to change it (setting <code>spotyy.showVolume</code> hides it).</li>
  <li>Press play while Spotify is closed and Spotyy opens it.</li>
</ul>

<h2>👥 Team music (same Wi-Fi)</h2>
<p>Click the <b>Spotyy</b> logo in the Activity Bar. The Spotyy view has three tabs: <b>Nearby</b>, <b>Lyrics</b> and <b>History</b>. Team music is on the <b>Nearby</b> tab.</p>
<ul>
  <li><b>Listening nearby</b>: teammates on your network running Spotyy (VS Code or JetBrains) and what they play.</li>
  <li><b>Vibe match</b>: ✦ when you play the same song as a teammate, ∼ for the same artist.</li>
  <li><b>Focus Room</b>: pick 25, 45 or 60 minutes, then <b>Invite</b> a teammate. Only they get the invite. The host can remove people or end the room.</li>
  <li><b>Ghost mode</b>: stop sharing what you listen to (you still see others). Locked while you're in a Focus Room.</li>
</ul>

<h2>🎤 Lyrics (Lyrics tab)</h2>
<ul>
  <li>Open it from the Spotyy icon in the Activity Bar, or run <b>Spotyy: Show Lyrics</b>.</li>
  <li>On macOS and Linux the line being sung is highlighted and the lyrics scroll along. Scroll yourself and it pauses for a few seconds. Windows shows the full lyrics without the highlight.</li>
  <li><b>Aa button</b>: read the lyrics in another script. Only the letters change, not the words: ${scripts}. English songs stay as they are.</li>
</ul>

<h2>🕘 History (History tab)</h2>
<ul>
  <li>Keeps your <b>last ${MAX_ENTRIES} songs</b> from the past 7 days, grouped by day. Older songs drop off as you play new ones.</li>
  <li>Click a song to copy “Artist - Title”. <b>Clear</b> (or <b>Spotyy: Clear Song History</b>) deletes it.</li>
  <li>History stays on your computer and is never uploaded.</li>
</ul>

<h2>🐻 Dancing mascot</h2>
<ul>
  <li>Dances in the bottom corner of the Spotyy view, on every tab, while music plays, jumps when the song changes, and naps when you pause.</li>
  <li>Run <b>Spotyy: Choose Mascot…</b> to pick ${characters}, or <b>your own image or GIF</b>.</li>
  <li>The same command sets the size (small, medium, large or any percent), movement (roaming or fixed), or turns it off.</li>
  <li><b>Spotyy: Preview Mascot Dance</b> makes it dance for 15 seconds without music.</li>
</ul>

<h2>🔧 If something doesn't work</h2>
<ul>
  <li><b>macOS</b>: allow VS Code in System Settings → Privacy &amp; Security → Automation → Spotify.</li>
  <li><b>Linux</b>: install <code>playerctl</code>. The Snap version of Spotify can't be read; Spotyy shows how to switch.</li>
  <li><b>Windows</b>: needs Windows 10 version 1903 or later. Volume changes the system volume.</li>
  <li><b>Team features</b>: everyone must be on the same network, with UDP port 57372 allowed.</li>
  <li>The Spotify web player isn't supported, only the desktop app.</li>
</ul>

<h2>🔒 Privacy</h2>
<p>Team features share your computer username and current song on your local network only (Ghost mode turns this off).
The only internet request is the lyrics lookup on <a href="https://lrclib.net">LRCLIB</a> while the Spotyy view is open.</p>

<p><a href="https://github.com/magneto3572/Spotyy">Spotyy on GitHub</a> · <a href="https://github.com/magneto3572/Spotyy/issues">Report a problem</a></p>`;
}

/** A full page for a webview panel; inline styles are allowed by nonce only. */
export function guidePage(cspSource: string, nonce: string): string {
  return `<!DOCTYPE html>
<html lang="en"><head><meta charset="UTF-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'nonce-${nonce}' ${cspSource};">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>How to Use Spotyy</title>
<style nonce="${nonce}">
  body { font-family: var(--vscode-font-family); font-size: var(--vscode-font-size); color: var(--vscode-foreground); max-width: 760px; margin: 0 auto; padding: 8px 24px 32px; line-height: 1.55; }
  h1 { font-size: 1.6em; margin: 0.6em 0 0.3em; }
  h2 { font-size: 1.15em; margin: 1.4em 0 0.3em; padding-bottom: 4px; border-bottom: 1px solid var(--vscode-panel-border, rgba(128,128,128,.3)); }
  li { margin: 3px 0; }
  code { font-family: var(--vscode-editor-font-family); background: var(--vscode-textCodeBlock-background); padding: 1px 4px; border-radius: 3px; }
  a { color: var(--vscode-textLink-foreground); }
</style></head>
<body>${guideBody()}</body></html>`;
}
