import * as vscode from 'vscode';
import { MAX_ENTRIES, SongHistory } from './history';
import { isRecord, webviewHtml } from './webviewHtml';

interface HistoryModel { groups: { label: string; items: { title: string; artist: string; time: string }[] }[]; count: number; max: number }

/** "History" sidebar view: the last 50 songs from the past 7 days, grouped by day. Click a song to copy it. */
export class HistoryViewProvider implements vscode.WebviewViewProvider {
  static readonly viewId = 'spotyy.history';
  private view: vscode.WebviewView | undefined;

  constructor(private readonly extensionUri: vscode.Uri, private readonly history: SongHistory) {}

  resolveWebviewView(view: vscode.WebviewView): void {
    this.view = view;
    const mediaRoot = vscode.Uri.joinPath(this.extensionUri, 'media');
    view.webview.html = webviewHtml(view.webview, mediaRoot, 'history', 'History');
    view.webview.options = { enableScripts: true, localResourceRoots: [mediaRoot] };
    view.webview.onDidReceiveMessage(async (msg: unknown) => {
      if (!isRecord(msg)) return;
      if (msg.type === 'ready') this.refresh();
      else if (msg.type === 'clear') await this.confirmClear();
      else if (msg.type === 'copy' && typeof msg.text === 'string' && msg.text.length < 2000) {
        await vscode.env.clipboard.writeText(msg.text);
        void vscode.window.setStatusBarMessage('Spotyy: copied “' + msg.text + '”', 2500);
      }
    });
    view.onDidChangeVisibility(() => { if (view.visible) this.refresh(); });
    view.onDidDispose(() => { if (this.view === view) this.view = undefined; });
  }

  async confirmClear(): Promise<void> {
    const choice = await vscode.window.showWarningMessage(
      'Delete your Spotyy song history from the last 7 days?', { modal: true }, 'Clear');
    if (choice === 'Clear') { this.history.clear(); this.refresh(); }
  }

  refresh(): void {
    if (!this.view?.visible) return;
    void this.view.webview.postMessage({ type: 'history', model: buildHistoryModel(this.history, Date.now()) });
  }
}

export function buildHistoryModel(history: SongHistory, now: number): HistoryModel {
  const dayStart = (t: number): number => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
  const today = dayStart(now);
  const yesterday = dayStart(today - 1);
  const groups: HistoryModel['groups'] = [];
  const entries = history.newestFirst(now);
  for (const e of entries) {
    const day = dayStart(e.playedAt);
    const label = day === today ? 'Today' : day === yesterday ? 'Yesterday'
      : new Date(e.playedAt).toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'short' });
    if (groups[groups.length - 1]?.label !== label) groups.push({ label, items: [] });
    groups[groups.length - 1].items.push({
      title: e.title,
      artist: e.artist || 'Unknown artist',
      time: new Date(e.playedAt).toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' }),
    });
  }
  return { groups, count: entries.length, max: MAX_ENTRIES };
}
