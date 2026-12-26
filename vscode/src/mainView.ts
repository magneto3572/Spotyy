import * as vscode from 'vscode';
import { isRecord, makeNonce } from './webviewHtml';

/** The tabs of the Spotyy sidebar view, in order. */
export const TABS = ['nearby', 'lyrics', 'history'] as const;
export type Tab = typeof TABS[number];
const TAB_LABELS: Record<Tab, string> = { nearby: 'Nearby', lyrics: 'Lyrics', history: 'History' };
const TAB_KEY = 'spotyy.view.tab';

/** Each tab's stylesheet and script in media/; the mascot scripts load once, after them. */
const PANE_FILES: Record<Tab, string> = { nearby: 'peers', lyrics: 'lyrics', history: 'history' };

/**
 * The one "Spotyy" sidebar view: a tab bar (Nearby, Lyrics, History) over three panes, like the
 * JetBrains tool window. The three providers (PeersViewProvider, LyricsViewProvider,
 * HistoryViewProvider) are unchanged: each is handed a PaneView, a small stand-in for a
 * vscode.WebviewView whose messages are tagged with the pane's name (media/main.js routes them).
 * A pane counts as visible whenever the Spotyy view is, so the mascot (fed by the Lyrics pane)
 * keeps up on every tab.
 */
export class MainViewProvider implements vscode.WebviewViewProvider {
  /** In the Secondary Side Bar (right), the default: the mascot then sits above Spotyy's status bar controls. */
  static readonly viewId = 'spotyy.main';
  /** In the Activity Bar (left): setting spotyy.view.location = left, or VS Code older than 1.106. */
  static readonly leftViewId = 'spotyy.mainLeft';

  private view: vscode.WebviewView | undefined;
  private readonly panes = new Map<Tab, PaneView>();
  private mascotOn = true;

  constructor(
    private readonly extensionUri: vscode.Uri,
    private readonly store: { get<T>(key: string, fallback: T): T; update(key: string, value: unknown): Thenable<void> },
    private readonly providers: Record<Tab, vscode.WebviewViewProvider>,
  ) {}

  get tab(): Tab {
    const t = this.store.get<string>(TAB_KEY, 'lyrics');
    return (TABS as readonly string[]).includes(t) ? t as Tab : 'lyrics';
  }

  /** Which of the two views is in use; set from the spotyy.viewLeft context key. */
  left = false;

  /** Opens the Spotyy view on the given tab. */
  async show(tab: Tab): Promise<void> {
    await this.store.update(TAB_KEY, tab);
    void this.view?.webview.postMessage({ type: 'tab', tab });
    await vscode.commands.executeCommand(`${this.left ? MainViewProvider.leftViewId : MainViewProvider.viewId}.focus`);
  }

  /** Whether the mascot is shown, so the panes keep room for it at the bottom. */
  setMascotShown(on: boolean): void {
    this.mascotOn = on;
    void this.view?.webview.postMessage({ type: 'mascotRoom', on });
  }

  resolveWebviewView(view: vscode.WebviewView): void {
    // only one of the two views is shown at a time (when clauses); a new one replaces the old
    for (const p of this.panes.values()) p.dispose();
    this.panes.clear();
    this.view = view;
    const mediaRoot = vscode.Uri.joinPath(this.extensionUri, 'media');
    // html before options: setting options first loads an empty document, which VS Code
    // reports as "created a webview without a content security policy"
    view.webview.html = this.buildHtml(view, mediaRoot);
    view.webview.options = { enableScripts: true, localResourceRoots: [mediaRoot] };

    for (const tab of TABS) {
      const pane = new PaneView(tab, view);
      this.panes.set(tab, pane);
      this.providers[tab].resolveWebviewView(pane as unknown as vscode.WebviewView, {} as vscode.WebviewViewResolveContext, new vscode.CancellationTokenSource().token);
    }

    view.webview.onDidReceiveMessage((msg: unknown) => {
      if (!isRecord(msg)) return;
      if (msg.type === 'shellReady') { void view.webview.postMessage({ type: 'tab', tab: this.tab }); return; }
      if (msg.type === 'tab' && typeof msg.tab === 'string' && (TABS as readonly string[]).includes(msg.tab)) {
        void this.store.update(TAB_KEY, msg.tab);
        return;
      }
      if (typeof msg.pane === 'string') this.panes.get(msg.pane as Tab)?.receive(msg.msg);
    });
    view.onDidChangeVisibility(() => { for (const p of this.panes.values()) p.visibilityChanged(); });
    view.onDidDispose(() => {
      for (const p of this.panes.values()) p.dispose();
      this.panes.clear();
      if (this.view === view) this.view = undefined;
    });
  }

  private buildHtml(view: vscode.WebviewView, mediaRoot: vscode.Uri): string {
    const webview = view.webview;
    const nonce = makeNonce();
    const uri = (file: string) => webview.asWebviewUri(vscode.Uri.joinPath(mediaRoot, file));
    // img-src data: only for a user's own mascot image, which the extension sends as a data URI
    const csp = ["default-src 'none'", `style-src ${webview.cspSource}`, `script-src 'nonce-${nonce}'`, 'img-src data:'].join('; ');
    const styles = ['main.css', ...TABS.map(t => `${PANE_FILES[t]}.css`)];
    const scripts = ['main.js', ...TABS.map(t => `${PANE_FILES[t]}.js`), 'mascotMotion.js', 'mascot.js'];
    const tab = this.tab;
    // In the right-hand Side Bar the mascot keeps to the view's left edge, the side nearest Spotyy's
    // status bar controls (they sit left of VS Code's own Ln/Col, encoding… items).
    const side = view.viewType === MainViewProvider.viewId ? 'mascot-left' : '';
    return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta http-equiv="Content-Security-Policy" content="${csp}">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
${styles.map(s => `<link rel="stylesheet" href="${uri(s)}">`).join('\n')}
<title>Spotyy</title>
</head>
<body data-tab="${tab}" class="${[this.mascotOn ? '' : 'no-mascot', side].filter(Boolean).join(' ')}">
<div class="tabs" role="tablist" aria-label="Spotyy">
${TABS.map(t => `<button class="tab" role="tab" id="tab-${t}" data-tab="${t}" aria-controls="pane-${t}" aria-selected="${t === tab}">${TAB_LABELS[t]}</button>`).join('\n')}
</div>
${TABS.map(t => `<div id="pane-${t}" class="pane pane-${t}" role="tabpanel" aria-labelledby="tab-${t}"${t === tab ? '' : ' hidden'}></div>`).join('\n')}
${scripts.map(s => `<script nonce="${nonce}" src="${uri(s)}"></script>`).join('\n')}
</body>
</html>`;
  }
}

/**
 * Stands in for a vscode.WebviewView for one tab: the provider's own html/options are ignored
 * (MainViewProvider builds the page), and its messages go to and from that tab's pane only.
 */
class PaneView {
  private readonly receivers = new vscode.EventEmitter<unknown>();
  private readonly visibility = new vscode.EventEmitter<void>();
  private readonly disposed = new vscode.EventEmitter<void>();
  readonly webview: Pick<vscode.Webview, 'html' | 'options' | 'cspSource' | 'asWebviewUri' | 'postMessage' | 'onDidReceiveMessage'>;

  constructor(private readonly tab: Tab, private readonly host: vscode.WebviewView) {
    const self = this;
    this.webview = {
      get html() { return ''; },
      set html(_: string) { /* the page is MainViewProvider's */ },
      get options() { return host.webview.options; },
      set options(_: vscode.WebviewOptions) { /* set by MainViewProvider */ },
      get cspSource() { return host.webview.cspSource; },
      asWebviewUri: (u: vscode.Uri) => host.webview.asWebviewUri(u),
      postMessage: (msg: unknown) => host.webview.postMessage({ pane: self.tab, msg }),
      onDidReceiveMessage: this.receivers.event,
    };
  }

  get visible(): boolean { return this.host.visible; }
  readonly onDidChangeVisibility = this.visibility.event;
  readonly onDidDispose = this.disposed.event;

  receive(msg: unknown): void { this.receivers.fire(msg); }
  visibilityChanged(): void { this.visibility.fire(); }
  dispose(): void {
    this.disposed.fire();
    this.receivers.dispose();
    this.visibility.dispose();
    this.disposed.dispose();
  }
}
