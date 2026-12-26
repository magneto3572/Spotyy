import * as vscode from 'vscode';
import { createSpotifyService, NOT_RUNNING, SpotifyService, SpotifyState } from './spotify';
import { NetworkDiscoveryService } from './network';
import { FocusRoom, FocusRoomService } from './focusRoom';
import { SpotyyStatusBar, PeersStatus } from './statusBar';
import { PeersViewProvider } from './peersView';
import { PeersViewAction, PeersViewModel } from './viewModel';
import { LyricsViewProvider } from './lyricsView';
import { HistoryViewProvider } from './historyView';
import { MainViewProvider } from './mainView';
import { viewOnLeft } from './viewLocation';
import { guidePage } from './guide';
import { SongHistory } from './history';
import { parseTrack } from './trackMeta';
import { clampSize, CUSTOM_CHARACTER, DEFAULT_SIZE, loadMascotImage, MASCOT_CHARACTERS, resolveMascot, resolveMovement, SIZE_PRESETS } from './mascot';
import {
  FIRST_USE_KEY, REVIEW_SHOWN_KEY, WHATS_NEW_KEY, WHATS_NEW_NOTES, WHATS_NEW_TITLE,
  REVIEW_URL, shouldShowReview, shouldShowWhatsNew,
} from './prompts';

const POLL_MS = 3000;
const REFRESH_MS = 1000;
const DURATIONS = [25, 45, 60];

/** Returned from activate() — read by the integration tests via `extension.exports`. */
export interface SpotyyTestApi {
  getModel(): PeersViewModel;
  getTab(): string | undefined;
  getStatusBar(): string[];
  getSpotifyState(): SpotifyState;
  poll(): Promise<void>;
  act(action: PeersViewAction): void;
  rooms: FocusRoomService;
  network: NetworkDiscoveryService;
}

export function activate(context: vscode.ExtensionContext): SpotyyTestApi {
  // Read before anything below writes to globalState: tells an update from a fresh install.
  const existingUser = context.globalState.keys().some(k => k.startsWith('spotyy.'));
  const spotify = createSpotifyService();
  const history = new SongHistory(context.globalState);
  const lyricsView = new LyricsViewProvider(context.extensionUri, context.globalState, undefined, () => blockedReason(spotify));
  const historyView = new HistoryViewProvider(context.extensionUri, history);
  // SPOTYY_USERNAME overrides the broadcast name (dev/testing: run alongside a JetBrains IDE as the same OS user)
  const network = new NetworkDiscoveryService(context.globalState, { username: process.env.SPOTYY_USERNAME || undefined });
  const rooms = new FocusRoomService(network);
  network.roomMessageHandler = msg => rooms.handleMessage(msg);
  network.start();

  const statusBar = new SpotyyStatusBar();
  let lastState: SpotifyState = NOT_RUNNING;

  const peersStatus = (): PeersStatus => {
    const peers = network.getActivePeers();
    return {
      ghostMode: network.isGhostMode(),
      peers,
      songMatches: peers.filter(p => network.vibeMatch(p) === 'SAME_SONG'),
      room: rooms.currentRoom,
    };
  };

  const buildModel = (): PeersViewModel => {
    const room = rooms.currentRoom;
    const me = network.localUsername;
    return {
      localUsername: me,
      ghostMode: network.isGhostMode(),
      todayVibeCount: network.getTodayVibeCount(),
      peers: network.getActivePeers().map(p => ({
        username: p.username,
        track: p.track,
        match: network.vibeMatch(p),
        inMyRoom: room?.members.has(p.username) ?? false,
      })),
      room: room && {
        hostName: room.hostName,
        remaining: room.formattedTime(),
        isHost: rooms.isHost,
        members: [...room.members.values()]
          .map(m => ({ username: m.username, isMe: m.username === me, isHost: m.username === room.hostName }))
          .sort((a, b) => Number(b.isHost) - Number(a.isHost) || a.username.localeCompare(b.username)),
      },
      nearbyRooms: room ? [] : rooms.getNearbyRooms().map(r => ({
        roomId: r.roomId,
        hostName: r.hostName,
        memberCount: r.seenMembers.size,
        remaining: r.formattedTime(),
      })),
      durations: DURATIONS,
    };
  };

  const view = new PeersViewProvider(context.extensionUri, buildModel, action => handleAction(action));
  mainView = new MainViewProvider(context.extensionUri, context.globalState, { nearby: view, lyrics: lyricsView, history: historyView });

  let lastPollAt = Date.now();
  // Between 3 s polls, advance the position locally so the progress ring moves every second
  const displayState = (): SpotifyState => !lastState.isPlaying ? lastState : {
    ...lastState,
    positionMs: Math.min(lastState.durationMs, lastState.positionMs + (Date.now() - lastPollAt)),
  };

  const refresh = (): void => {
    statusBar.update(displayState(), peersStatus(), buildModel());
    view.refresh();
  };

  const handleAction = (action: PeersViewAction): void => {
    switch (action.type) {
      case 'invite': rooms.invitePeer(action.username); break;
      case 'kick': rooms.kickPeer(action.username); break;
      case 'leave': rooms.leaveRoom(); break;
      case 'startRoom': if (!rooms.isInRoom) rooms.startRoom(action.minutes); break;
      case 'toggleGhost': if (!rooms.isInRoom) void network.setGhostMode(!network.isGhostMode()); break;
    }
    refresh();
  };

  rooms.onRoomInvite = room => void showInvite(room, rooms, refresh);
  rooms.onRoomEnded = () => {
    void vscode.window.showInformationMessage('Spotyy: Focus Room ended.');
    refresh();
  };

  // ── 3 s poll: Spotify state → broadcast → room heartbeat (same order as the JetBrains widget) ──
  let warnedPermission = false;
  const pollOnce = async (): Promise<void> => {
    lastState = await spotify.getCurrentTrack();
    lastPollAt = Date.now();
    // Side panels reuse this poll: no extra AppleScript / D-Bus / PowerShell calls
    if (history.observe(parseTrack(lastState.trackInfo), lastState.isRunning && lastState.isPlaying, lastPollAt)) historyView.refresh();
    lyricsView.onPoll(lastState);
    network.broadcast(lastState.trackInfo ?? '', lastState.isPlaying);
    rooms.ping();
    // Record new song-level vibe matches (deduped inside the service)
    for (const p of network.getActivePeers()) {
      if (network.vibeMatch(p) === 'SAME_SONG') network.recordVibeMatch(p.username, p.track);
    }
    if (!warnedPermission && spotify.permissionProblem) {
      warnedPermission = true;
      void showPermissionWarning(spotify);
    }
    refresh();
  };

  // A poll already in flight may have read Spotify before the caller's change (e.g. a
  // play/pause click), so callers wait for it and then share one fresh poll queued after it.
  let inflight: Promise<void> | null = null;
  let queued: Promise<void> | null = null;
  const poll = (): Promise<void> => {
    if (!inflight) {
      inflight = pollOnce().finally(() => { inflight = null; });
      return inflight;
    }
    queued ??= inflight.catch(() => undefined).then(() => { queued = null; return poll(); });
    return queued;
  };

  // Run a control action, then re-poll so the status bar reflects it immediately
  const control = (fn: (s: SpotifyService) => Promise<void>) => async () => {
    await fn(spotify);
    await poll();
  };

  const pollTimer = setInterval(() => void poll(), POLL_MS);
  const refreshTimer = setInterval(refresh, REFRESH_MS);
  // Rolls "Today"/"Yesterday" over and drops entries past 7 days while the view is open
  const historyTimer = setInterval(() => historyView.refresh(), 60_000);
  void poll();
  // The mascot: settings spotyy.mascot.enabled / .character / .customImage
  let mascotPreview = false;
  // a preview dance ends by itself, so the mascot never keeps dancing over a paused song (same 15 s as JetBrains)
  let previewTimer: ReturnType<typeof setTimeout> | undefined;
  const PREVIEW_MS = 15_000;
  let warnedImage = '';
  const updateMascot = async (): Promise<void> => {
    const cfg = vscode.workspace.getConfiguration('spotyy.mascot');
    const imagePath = cfg.get<string>('customImage', '');
    const ins = cfg.inspect<string>('character');
    const set = ins?.workspaceFolderValue ?? ins?.workspaceValue ?? ins?.globalValue;
    const pick = resolveMascot(set, imagePath);
    const image = pick.useImage ? await loadMascotImage(imagePath) : null;
    if (image && 'error' in image && warnedImage !== imagePath) {
      warnedImage = imagePath;
      void vscode.window.showWarningMessage(`Spotyy mascot image: ${image.error}. Showing the bear instead.`);
    }
    mainView?.setMascotShown(cfg.get<boolean>('enabled', true));
    lyricsView.setMascot({
      enabled: cfg.get<boolean>('enabled', true),
      preview: mascotPreview,
      character: pick.character,
      size: clampSize(cfg.get<number>('size', DEFAULT_SIZE)),
      movement: resolveMovement(cfg.get<string>('movement', 'roaming')),
      image: image && 'dataUri' in image ? image.dataUri : null,
    });
  };
  void updateMascot();
  /** Right (Secondary Side Bar) by default; left on request or where VS Code can't put views on the right. */
  const updateViewLocation = (): void => {
    const left = viewOnLeft(vscode.workspace.getConfiguration('spotyy.view').get<string>('location', 'right'), vscode.version);
    mainView!.left = left;
    void vscode.commands.executeCommand('setContext', 'spotyy.viewLeft', left);
  };
  updateViewLocation();
  const promptTimer = setTimeout(() => void showStartupPrompt(context, existingUser, history), 4000);

  context.subscriptions.push(
    statusBar,
    vscode.window.registerWebviewViewProvider(MainViewProvider.viewId, mainView, { webviewOptions: { retainContextWhenHidden: false } }),
    vscode.window.registerWebviewViewProvider(MainViewProvider.leftViewId, mainView, { webviewOptions: { retainContextWhenHidden: false } }),
    vscode.commands.registerCommand('spotyy.showLyrics', () => showLyrics()),
    vscode.commands.registerCommand('spotyy.showGuide', () => showGuide()),
    vscode.commands.registerCommand('spotyy.showHistory', () => mainView?.show('history')),
    vscode.commands.registerCommand('spotyy.clearHistory', () => historyView.confirmClear()),
    vscode.commands.registerCommand('spotyy.playPause', control(s => s.playPause())),
    vscode.commands.registerCommand('spotyy.next', control(s => s.nextTrack())),
    vscode.commands.registerCommand('spotyy.previous', control(s => s.previousTrack())),
    vscode.commands.registerCommand('spotyy.volumeUp', control(s => s.increaseVolume(10))),
    vscode.commands.registerCommand('spotyy.volumeDown', control(s => s.decreaseVolume(10))),
    vscode.commands.registerCommand('spotyy.setVolume', async () => {
      const picks = [100, 80, 60, 40, 20, 0].map(v => ({ label: `${v}%`, value: v }));
      const pick = await vscode.window.showQuickPick(picks, { placeHolder: `Volume (now ${lastState.volume}%)` });
      if (pick) await control(s => s.setVolume(pick.value))();
    }),
    vscode.commands.registerCommand('spotyy.showPeers', () => mainView?.show('nearby')),
    vscode.commands.registerCommand('spotyy.toggleGhostMode', () => handleAction({ type: 'toggleGhost' })),
    vscode.commands.registerCommand('spotyy.startFocusRoom', async () => {
      if (rooms.isInRoom) {
        void vscode.window.showInformationMessage('Spotyy: You are already in a Focus Room.');
        return;
      }
      const pick = await vscode.window.showQuickPick(
        DURATIONS.map(m => ({ label: `${m} minutes`, minutes: m })),
        { placeHolder: 'Focus Room length — invite teammates from the Listening Nearby view' });
      if (pick) handleAction({ type: 'startRoom', minutes: pick.minutes });
    }),
    vscode.commands.registerCommand('spotyy.leaveFocusRoom', () => handleAction({ type: 'leave' })),
    // Buttons in the status bar hover popups (src/statusPopups.ts); not in the Command Palette
    vscode.commands.registerCommand('spotyy.setVolumeTo', (v: unknown) => {
      if (typeof v === 'number' && v >= 0 && v <= 100) return control(s => s.setVolume(Math.round(v)))();
    }),
    vscode.commands.registerCommand('spotyy.startFocusRoomFor', (m: unknown) => {
      if (typeof m === 'number' && DURATIONS.includes(m)) handleAction({ type: 'startRoom', minutes: m });
    }),
    vscode.commands.registerCommand('spotyy.inviteTeammate', (u: unknown) => {
      if (typeof u === 'string' && u.length > 0 && u.length <= 256) handleAction({ type: 'invite', username: u });
    }),
    vscode.commands.registerCommand('spotyy.kickTeammate', (u: unknown) => {
      if (typeof u === 'string' && u.length > 0 && u.length <= 256) handleAction({ type: 'kick', username: u });
    }),
    vscode.workspace.onDidChangeConfiguration(e => {
      if (e.affectsConfiguration('spotyy')) refresh();
      if (e.affectsConfiguration('spotyy.mascot')) void updateMascot();
      if (e.affectsConfiguration('spotyy.view.location')) updateViewLocation();
    }),
    vscode.commands.registerCommand('spotyy.previewMascot', async () => {
      mascotPreview = !mascotPreview;
      if (previewTimer) clearTimeout(previewTimer);
      previewTimer = mascotPreview ? setTimeout(() => { mascotPreview = false; previewTimer = undefined; void updateMascot(); }, PREVIEW_MS) : undefined;
      await updateMascot();
      if (mascotPreview) await showLyrics();
      void vscode.window.setStatusBarMessage(mascotPreview ? 'Spotyy: the mascot dances for 15 seconds (run the command again to stop)' : 'Spotyy: mascot preview off', 3000);
    }),
    vscode.commands.registerCommand('spotyy.chooseMascot', () => chooseMascot()),
    vscode.window.onDidChangeActiveColorTheme(() => refresh()),
    {
      dispose: () => {
        clearInterval(pollTimer);
        clearInterval(refreshTimer);
        clearInterval(historyTimer);
        clearTimeout(promptTimer);
        if (rooms.isInRoom) rooms.leaveRoom();
        network.stop();
      },
    },
  );

  return {
    getModel: buildModel,
    getTab: () => mainView?.tab,
    getStatusBar: () => statusBar.snapshot(),
    getSpotifyState: () => lastState,
    poll,
    act: handleAction,
    rooms,
    network,
  };
}

export function deactivate(): void {
  // Cleanup runs through context.subscriptions
}

/** Quick pick: a character, your own image/GIF, or off. Saved in user settings, so it's remembered. */
async function chooseMascot(): Promise<void> {
  const cfg = vscode.workspace.getConfiguration('spotyy.mascot');
  const on = cfg.get<boolean>('enabled', true);
  const current = resolveMascot(cfg.inspect<string>('character')?.globalValue, cfg.get<string>('customImage', ''));
  type Item = vscode.QuickPickItem & { value: string };
  const items: Item[] = [
    ...MASCOT_CHARACTERS.map(c => ({
      label: c.name, description: `the ${c.animal}`, value: c.id,
      detail: on && !current.useImage && current.character === c.id ? 'Current' : undefined,
    })),
    { label: 'Your image or GIF…', description: 'PNG, GIF or JPG up to 8 MB', value: CUSTOM_CHARACTER,
      detail: on && current.useImage ? 'Current' : undefined },
    { label: 'Size…', description: `now ${clampSize(cfg.get<number>('size', DEFAULT_SIZE))}%`, value: 'size' },
    { label: 'Movement…', description: resolveMovement(cfg.get<string>('movement', 'roaming')) === 'fixed' ? 'now fixed' : 'now roaming', value: 'movement' },
    { label: on ? 'Turn the mascot off' : 'Turn the mascot on', value: 'toggle' },
  ];
  const pick = await vscode.window.showQuickPick(items, { placeHolder: 'Choose your Spotyy mascot (it dances in the corner of the Spotyy view)' });
  if (!pick) return;
  const target = vscode.ConfigurationTarget.Global;
  if (pick.value === 'toggle') { await cfg.update('enabled', !on, target); return; }
  if (pick.value === 'size') { await chooseMascotSize(cfg); return; }
  if (pick.value === 'movement') { await chooseMascotMovement(cfg); return; }
  if (pick.value === CUSTOM_CHARACTER) {
    const files = await vscode.window.showOpenDialog({
      canSelectMany: false, openLabel: 'Use as mascot', filters: { Images: ['png', 'gif', 'jpg', 'jpeg'] },
    });
    if (!files?.length) return;
    const loaded = await loadMascotImage(files[0].fsPath);
    if (loaded && 'error' in loaded) { void vscode.window.showWarningMessage(`Spotyy mascot image: ${loaded.error}.`); return; }
    await cfg.update('customImage', files[0].fsPath, target);
  }
  await cfg.update('character', pick.value, target);
  if (!on) await cfg.update('enabled', true, target);
  await showLyrics();
}

/** Roaming (walks along the bottom of the Spotyy view while dancing) or fixed in the corner. Saved in user settings. */
async function chooseMascotMovement(cfg: vscode.WorkspaceConfiguration): Promise<void> {
  const now = resolveMovement(cfg.get<string>('movement', 'roaming'));
  type Item = vscode.QuickPickItem & { value: 'roaming' | 'fixed' };
  const items: Item[] = [
    { label: 'Roaming', description: 'walks left and right while it dances', detail: now === 'roaming' ? 'Current' : undefined, value: 'roaming' },
    { label: 'Fixed', description: 'dances in one place, in the corner', detail: now === 'fixed' ? 'Current' : undefined, value: 'fixed' },
  ];
  const pick = await vscode.window.showQuickPick(items, { placeHolder: 'How the mascot moves' });
  if (!pick) return;
  await cfg.update('movement', pick.value, vscode.ConfigurationTarget.Global);
  await showLyrics();
}

/** Small / Medium / Large, or any size from 50% to 200%. Saved in user settings. */
async function chooseMascotSize(cfg: vscode.WorkspaceConfiguration): Promise<void> {
  const now = clampSize(cfg.get<number>('size', DEFAULT_SIZE));
  type Item = vscode.QuickPickItem & { percent: number | null };
  const items: Item[] = [
    ...SIZE_PRESETS.map(p => ({ label: p.name, description: `${p.percent}%`, detail: p.percent === now ? 'Current' : undefined, percent: p.percent })),
    { label: 'Custom size…', description: '50% to 200%', detail: SIZE_PRESETS.some(p => p.percent === now) ? undefined : `Current: ${now}%`, percent: null },
  ];
  const pick = await vscode.window.showQuickPick(items, { placeHolder: `Mascot size (now ${now}%)` });
  if (!pick) return;
  let percent = pick.percent;
  if (percent === null) {
    const typed = await vscode.window.showInputBox({
      prompt: 'Mascot size in percent (50 to 200)', value: String(now),
      validateInput: v => /^\d{2,3}$/.test(v.trim()) && clampSize(Number(v)) === Number(v) ? null : 'Enter a number from 50 to 200',
    });
    if (typed === undefined) return;
    percent = clampSize(Number(typed));
  }
  await cfg.update('size', percent, vscode.ConfigurationTarget.Global);
  await showLyrics();
}

/** The Spotyy sidebar view (set in activate). */
let mainView: MainViewProvider | undefined;

function showLyrics(): Thenable<unknown> {
  return mainView ? mainView.show('lyrics') : Promise.resolve();
}

function blockedReason(spotify: SpotifyService): string | null {
  switch (spotify.permissionProblem) {
    case 'macAutomation':
      return 'macOS is blocking your editor from reading Spotify. Allow it in System Settings → Privacy & Security → Automation, then restart the editor.';
    case 'linuxSnap':
      return 'The Snap version of Spotify blocks access from your editor. Install Spotify from the official package (the Spotyy notification has the commands).';
    default:
      return null;
  }
}

/**
 * One prompt per start: What's New (first run of a new version), otherwise the review prompt
 * (about 7 days after first use, once, only if Spotyy has seen music playing).
 */
let guidePanel: vscode.WebviewPanel | undefined;

/** Opens (or brings back) the "How to Use Spotyy" guide in an editor tab. */
function showGuide(): void {
  if (guidePanel) { guidePanel.reveal(); return; }
  guidePanel = vscode.window.createWebviewPanel('spotyy.guide', 'How to Use Spotyy', vscode.ViewColumn.Active,
    { enableScripts: false, localResourceRoots: [] });
  const nonce = Array.from({ length: 24 }, () => 'abcdefghijklmnopqrstuvwxyz0123456789'[Math.floor(Math.random() * 36)]).join('');
  guidePanel.webview.html = guidePage(guidePanel.webview.cspSource, nonce);
  guidePanel.onDidDispose(() => { guidePanel = undefined; });
}

async function showStartupPrompt(context: vscode.ExtensionContext, existingUser: boolean, history: SongHistory): Promise<void> {
  const state = context.globalState;
  const now = Date.now();
  if (state.get<number | undefined>(FIRST_USE_KEY, undefined) === undefined) await state.update(FIRST_USE_KEY, now);

  const version = (context.extension?.packageJSON as { version?: string } | undefined)?.version;
  const lastSeen = state.get<string | undefined>(WHATS_NEW_KEY, undefined);
  if (version && lastSeen !== version) {
    // Recorded before showing, so several windows starting together show it once.
    await state.update(WHATS_NEW_KEY, version);
    if (shouldShowWhatsNew(lastSeen, version, existingUser)) {
      const choice = await vscode.window.showInformationMessage(`${WHATS_NEW_TITLE}. ${WHATS_NEW_NOTES}`, 'Open Lyrics Panel', 'How to Use');
      if (choice === 'How to Use') showGuide();
      else if (choice) await showLyrics();
      return;
    }
  }

  const firstUse = state.get<number | undefined>(FIRST_USE_KEY, undefined);
  const shown = state.get<boolean>(REVIEW_SHOWN_KEY, false);
  if (!shouldShowReview(firstUse, now, shown, !history.isEmpty(now))) return;
  await state.update(REVIEW_SHOWN_KEY, true);
  const choice = await vscode.window.showInformationMessage(
    'Enjoying Spotyy? If it keeps you in the zone, a quick review would mean a lot!', 'Leave a Review', "Don't Show Again");
  if (choice === 'Leave a Review') await vscode.env.openExternal(vscode.Uri.parse(REVIEW_URL));
}

async function showInvite(room: FocusRoom, rooms: FocusRoomService, refresh: () => void): Promise<void> {
  const mins = Math.floor(room.durationSeconds / 60);
  const choice = await vscode.window.showInformationMessage(
    `${room.hostName} started a Focus Room — ${mins} min session, join to code together.`, 'Join');
  // The invite may be stale by the time it's clicked
  if (choice === 'Join' && !rooms.isInRoom && !room.isExpired()) {
    rooms.joinRoom(room);
    refresh();
  }
}

async function showPermissionWarning(spotify: SpotifyService): Promise<void> {
  if (spotify.permissionProblem === 'macAutomation') {
    const steps =
      '1. Open System Settings\n' +
      '2. Go to Privacy & Security → Automation\n' +
      '3. Find Visual Studio Code (or your editor)\n' +
      '4. Enable the Spotify checkbox\n' +
      '5. Restart the editor';
    const choice = await vscode.window.showWarningMessage(
      'Spotyy: macOS is blocking AppleScript access to Spotify. Enable Spotify for your editor in System Settings → Privacy & Security → Automation.',
      'Copy steps');
    if (choice) await vscode.env.clipboard.writeText(steps);
  } else if (spotify.permissionProblem === 'linuxSnap') {
    // Snap Spotify's AppArmor policy blocks D-Bus from processes it doesn't trust;
    // the reliable fix is replacing the snap with the official .deb package.
    const commands = [
      'sudo snap remove spotify',
      'curl -sS https://download.spotify.com/debian/pubkey_6224F9941A8AA6D1.gpg | sudo gpg --dearmor -o /etc/apt/trusted.gpg.d/spotify.gpg',
      'echo "deb http://repository.spotify.com stable non-free" | sudo tee /etc/apt/sources.list.d/spotify.list',
      'sudo apt update && sudo apt install spotify-client',
    ].join('\n');
    const choice = await vscode.window.showWarningMessage(
      "Spotyy: Snap Spotify's AppArmor policy blocks D-Bus access. Reinstall Spotify from the official apt repository for full support.",
      'Copy fix commands');
    if (choice) await vscode.env.clipboard.writeText(commands);
  }
}
