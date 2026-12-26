import { DEFAULT_BPM, estimateTempo, songVibe } from './mascot';
import * as vscode from 'vscode';
import { SpotifyState } from './spotify/types';
import { parseTrack, TrackMeta, trackKey } from './trackMeta';
import { LyricsResult, LyricsService } from './lyrics/lrclib';
import { convert, LyricsScript, SCRIPTS, scriptFromName } from './lyrics/script/transliterator';
import { isRecord, webviewHtml } from './webviewHtml';
import { KeyValueStore } from './store';

export const SCRIPT_KEY = 'spotyy.lyrics.script';
const RETRY_FAILED_MS = 30_000;

/** What the webview renders. Lyrics text is untrusted (LRCLIB): the webview uses textContent only. */
interface LyricsModel {
  title: string;
  subtitle: string;
  script: LyricsScript;
  scripts: { id: LyricsScript; label: string }[];
  message: { title: string; body: string } | null;
  lines: string[];
  /** Line start times when synced; null for plain lyrics (Windows, or no synced version). */
  times: number[] | null;
}

/**
 * "Lyrics" sidebar view. Reads the 3 s poll the status bar already does (no extra Spotify calls) and
 * only talks to LRCLIB while the view is visible. Synced highlight on macOS/Linux; Windows gets
 * plain lyrics because SMTC only updates Spotify's position sporadically.
 */
export class LyricsViewProvider implements vscode.WebviewViewProvider {
  static readonly viewId = 'spotyy.lyrics';
  readonly positionSync = process.platform !== 'win32';

  private view: vscode.WebviewView | undefined;
  private state: SpotifyState | null = null;
  private stateAt = 0;
  private track: TrackMeta | null = null;
  private result: LyricsResult | null = null;
  private loadingKey: string | null = null;
  private failedAt = 0;
  private lastModelJson = '';
  private lastMascotJson = '';
  private mascot: { enabled: boolean; preview: boolean; character: string; size: number; image: string | null; movement: string } = { enabled: true, preview: false, character: 'bear', size: 100, image: null, movement: 'roaming' };

  /** Mascot settings; dancing follows playback (or the preview toggle). */
  setMascot(m: { enabled: boolean; preview: boolean; character: string; size: number; image: string | null; movement: string }): void {
    this.mascot = m;
    this.postMascot();
  }

  private postMascot(): void {
    if (!this.view?.visible) return;
    const st = this.state;
    // the song's feel: party/rap dances bigger and faster, sufi/romantic sways (title, artist, lyrics' pace)
    const vibe = this.track
      ? songVibe(this.track.artist, this.track.title, this.result?.kind === 'found' ? estimateTempo(this.result.synced) : null)
      : { mood: 'groove', bpm: DEFAULT_BPM };
    const msg = {
      type: 'mascot',
      enabled: this.mascot.enabled,
      preview: this.mascot.preview,
      running: !!st?.isRunning,
      playing: !!st && st.isRunning && st.isPlaying,
      track: this.track ? trackKey(this.track) : null,
      bpm: vibe.bpm,
      mood: vibe.mood,
      character: this.mascot.character,
      size: this.mascot.size,
      movement: this.mascot.movement,
      image: this.mascot.image,
    };
    const json = JSON.stringify(msg);
    if (json === this.lastMascotJson) return;
    this.lastMascotJson = json;
    void this.view.webview.postMessage(msg);
  }

  constructor(
    private readonly extensionUri: vscode.Uri,
    private readonly store: KeyValueStore,
    private readonly lyrics: LyricsService = new LyricsService(),
    private readonly blockedReason: () => string | null = () => null,
  ) {}

  get script(): LyricsScript {
    return scriptFromName(this.store.get<string>(SCRIPT_KEY, 'ORIGINAL'));
  }

  async setScript(s: LyricsScript): Promise<void> {
    await this.store.update(SCRIPT_KEY, s);
    this.render(true);
  }

  resolveWebviewView(view: vscode.WebviewView): void {
    this.view = view;
    const mediaRoot = vscode.Uri.joinPath(this.extensionUri, 'media');
    view.webview.html = webviewHtml(view.webview, mediaRoot, 'lyrics', 'Lyrics', ['mascotMotion', 'mascot']);
    view.webview.options = { enableScripts: true, localResourceRoots: [mediaRoot] };
    view.webview.onDidReceiveMessage((msg: unknown) => {
      if (!isRecord(msg)) return;
      if (msg.type === 'ready') { this.lastModelJson = ''; this.lastMascotJson = ''; this.update(); }
      else if (msg.type === 'setScript' && SCRIPTS.some(s => s.id === msg.script)) void this.setScript(msg.script as LyricsScript);
    });
    view.onDidChangeVisibility(() => { if (view.visible) { this.lastModelJson = ''; this.lastMascotJson = ''; this.update(); } });
    view.onDidDispose(() => { if (this.view === view) this.view = undefined; });
  }

  /** Every poll. Cheap when the view is hidden: nothing is fetched or posted. */
  onPoll(state: SpotifyState): void {
    this.state = state;
    this.stateAt = Date.now();
    this.update();
  }

  private update(): void {
    if (!this.view?.visible) return;
    const st = this.state;
    const track = st?.isRunning ? parseTrack(st.trackInfo) : null;
    if (track && (!this.track || trackKey(track) !== trackKey(this.track))) {
      this.track = track;
      this.result = this.lyrics.cached(track) ?? null;
    } else if (!track) {
      this.track = null;
      this.result = null;
    }
    const failedRetry = this.result?.kind === 'failed' && Date.now() - this.failedAt > RETRY_FAILED_MS;
    if (this.track && (!this.result || failedRetry)) this.load(this.track);
    this.render(false);
    this.postPosition();
    this.postMascot();
  }

  private load(track: TrackMeta): void {
    const key = trackKey(track);
    if (this.loadingKey === key) return;
    this.loadingKey = key;
    void this.lyrics.fetch(track, this.state?.durationMs ?? 0).then(result => {
      if (this.loadingKey === key) this.loadingKey = null;
      if (result.kind === 'failed') this.failedAt = Date.now();
      if (this.track && trackKey(this.track) === key) {
        this.result = result;
        this.render(false);
        this.postPosition();
      }
    });
  }

  private model(): LyricsModel {
    const script = this.script;
    const scripts = SCRIPTS.map(s => ({ id: s.id, label: s.label }));
    const scripted = (s: string): string => convert([s], script)[0];
    const base = { script, scripts, lines: [] as string[], times: null as number[] | null };
    const st = this.state;
    const msg = (title: string, body: string, header?: string, sub?: string): LyricsModel =>
      ({ ...base, title: header ?? 'Lyrics', subtitle: sub ?? 'Powered by LRCLIB', message: { title, body } });

    if (!st) return msg('Waiting for Spotify…', '');
    const blocked = !st.isRunning || !st.trackInfo ? this.blockedReason() : null;
    if (blocked) return msg("Spotyy can't read Spotify", blocked);
    if (!st.isRunning) return msg("Spotify isn't running", 'Start the Spotify desktop app to see lyrics here.');
    const track = this.track;
    if (!track) return msg('Nothing playing', 'Play a song in Spotify to see its lyrics.');

    const title = scripted(track.title);
    const artist = track.artist ? scripted(track.artist) : '';
    const sub = (mode: string): string => [artist, mode, script !== 'ORIGINAL' ? SCRIPTS.find(s => s.id === script)!.shortLabel : '']
      .filter(Boolean).join(' · ');
    const r = this.result;
    if (!r) return msg('Looking up lyrics…', '', title, sub(''));
    switch (r.kind) {
      case 'instrumental': return msg('♪ Instrumental', 'This track has no lyrics.', title, sub(''));
      case 'notFound': return msg('No lyrics found',
        `LRCLIB doesn't have lyrics for “${track.title}”${track.artist ? ` by ${track.artist}` : ''} yet.`, title, sub(''));
      case 'failed': return msg('Lyrics unavailable', `${r.reason} Retrying shortly.`, title, sub(''));
    }
    const syncing = this.positionSync && r.synced.length > 0;
    const mode = syncing ? 'Synced lyrics'
      : r.synced.length > 0 ? "Plain lyrics (Windows doesn't report song position)"
      : 'Plain lyrics (no synced version available)';
    const raw = syncing ? r.synced.map(l => l.text) : r.plain.split(/\r\n|\r|\n/);
    return {
      ...base,
      title,
      subtitle: sub(mode),
      message: null,
      lines: convert(raw, script), // same line count, so timestamps stay aligned
      times: syncing ? r.synced.map(l => l.timeMs) : null,
    };
  }

  /** Posts the model only when it changed, so the webview keeps its scroll position otherwise. */
  private render(force: boolean): void {
    const view = this.view;
    if (!view?.visible) return;
    const model = this.model();
    const json = JSON.stringify(model);
    if (!force && json === this.lastModelJson) return;
    this.lastModelJson = json;
    void view.webview.postMessage({ type: 'lyrics', model });
  }

  private postPosition(): void {
    const st = this.state;
    if (!this.view?.visible || !st) return;
    // Webview interpolates between polls: position at `at`, advancing while playing.
    void this.view.webview.postMessage({ type: 'position', positionMs: st.positionMs, isPlaying: st.isPlaying, at: this.stateAt });
  }
}
