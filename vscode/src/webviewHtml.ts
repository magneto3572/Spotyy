import * as vscode from 'vscode';

/** Shared CSP'd shell for Spotyy's sidebar webviews: one stylesheet, one nonce'd script, no inline styles. */
export function webviewHtml(webview: vscode.Webview, mediaRoot: vscode.Uri, name: string, title: string, extraScripts: string[] = []): string {
  const nonce = makeNonce();
  const cssUri = webview.asWebviewUri(vscode.Uri.joinPath(mediaRoot, `${name}.css`));
  const jsUri = webview.asWebviewUri(vscode.Uri.joinPath(mediaRoot, `${name}.js`));
  const extra = extraScripts.map(n => webview.asWebviewUri(vscode.Uri.joinPath(mediaRoot, `${n}.js`)));
  // img-src data: only for a user's own mascot image, which the extension sends as a data URI
  const csp = ["default-src 'none'", `style-src ${webview.cspSource}`, `script-src 'nonce-${nonce}'`, 'img-src data:'].join('; ');
  return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta http-equiv="Content-Security-Policy" content="${csp}">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<link rel="stylesheet" href="${cssUri}">
<title>${title}</title>
</head>
<body>
<div id="app" class="app"></div>
<script nonce="${nonce}" src="${jsUri}"></script>
${extra.map(u => `<script nonce="${nonce}" src="${u}"></script>`).join('\n')}
</body>
</html>`;
}

export function makeNonce(): string {
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  let s = '';
  for (let i = 0; i < 32; i++) s += chars.charAt(Math.floor(Math.random() * chars.length));
  return s;
}

export function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null;
}
