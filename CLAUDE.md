# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Spotyy** is a JetBrains IDE plugin (Kotlin, IntelliJ Platform SDK) that embeds Spotify playback controls into the IDE status bar and adds a **local-network team music layer** — users on the same Wi-Fi can see what teammates are listening to, get vibe-match highlights, and collaborate in shared Focus Rooms.

- **Platform:** macOS (AppleScript), Linux (D-Bus / MPRIS2), Windows 10 1903+ (SMTC + WASAPI)
- **Plugin ID:** `com.github.magneto3572.spotyy`
- **Current version:** `0.0.8` (in `gradle.properties`); VS Code `0.0.9` (in `vscode/package.json`)
- **Supported IDEs:** IntelliJ 2022.3+ (`pluginSinceBuild = 231`), Android Studio Giraffe+, all JetBrains IDEs
- **Build tool:** Gradle + IntelliJ Platform Gradle Plugin (JDK 17)

---

## Build & Development Commands

```bash
# Compile Kotlin sources
./gradlew compileKotlin

# Build the jar only (safe when sandbox IDE is open)
./gradlew compileKotlin jar --no-daemon

# Build the full plugin zip for distribution
./gradlew buildPlugin --no-daemon

# Run tests
./gradlew check

# Launch a sandbox IDE instance with the plugin loaded (for manual testing)
./gradlew runIde
```

**Correct JetBrains plugin zip structure** (one root folder, no nested zips):
```
Spotyy-0.0.4.zip
└── Spotyy/
    └── lib/
        └── Spotyy-0.0.4.jar
```

`buildSearchableOptions`, `prepareJarSearchableOptions`, and `jarSearchableOptions` tasks are disabled in `build.gradle.kts` to prevent conflicts with running sandbox IDE instances.

---

## Architecture & Data Flow

### 1. Startup (`MyProjectActivity`)
Runs once per project open on an IO coroutine:
- Calls `NetworkDiscoveryService.start()` → starts background UDP listener thread
- Wires `NetworkDiscoveryService.roomMessageHandler = { FocusRoomService.handleMessage(it) }` to avoid circular imports
- Sets `FocusRoomService.project` and `onRoomInvite` callback
- Calls `ReviewNudgeService.maybeShowReviewNudge()`

### 2. Status Bar Widget (`MyStatusBarWidget`)
- Registered via `MyStatusBarWidgetFactory` as a `CustomStatusBarWidget`
- Creates a `JPanel` with playback buttons + "Now Playing" label + peers button
- A **3-second `javax.swing.Timer`** polls Spotify (via the platform `SpotifyService`) and broadcasts the track over UDP
- A **separate popup refresh timer** (1-second) ticks countdown timers and detects peer/room changes

### 3. Network Layer (`NetworkDiscoveryService`)
- **Port:** 57372 UDP, broadcast to all active subnet broadcast addresses (falls back to 255.255.255.255)
- **Peer broadcast format:** `SPOTYY|<username>|<track>|<isPlaying>`
- **Peer timeout:** 10 seconds — peers not seen are pruned from the active list
- `localUsername` = `System.getProperty("user.name")`
- Ghost mode: stored in `PropertiesComponent`, suppresses all broadcasts and clears local track
- Routes any packet starting with `SPOTYY_ROOM` to `FocusRoomService` via `roomMessageHandler` callback

### 4. Focus Room (`FocusRoomService`)
Singleton object. Manages one active room at a time.

**Room packet format:**
```
SPOTYY_ROOM|<ACTION>|<roomId>|<hostName>|<durationSecs>|<startTs>|<sender>|<target>
```

**Actions:** `INVITE`, `PING`, `JOIN`, `LEAVE`, `KICK`, `END`

**State:**
- `currentRoom: FocusRoom?` — the room this user is currently in
- `isHost: Boolean`
- `nearbyRooms: ConcurrentHashMap<String, NearbyRoom>` — rooms seen on the network that the user has NOT joined (populated from PING/JOIN packets when `currentRoom == null`)

**Key methods:**
- `startRoom(durationMinutes)` — creates a room, sets `isHost = true`, no auto-broadcast (invite-only)
- `invitePeer(targetUsername)` — sends `INVITE` packet; only the named target sees a notification
- `joinRoom(room)` — adds self to room, removes from `nearbyRooms`, sends `JOIN`
- `leaveRoom()` — sends `LEAVE`, clears `currentRoom`
- `kickPeer(targetUsername)` — host only; sends `KICK`, removes from member list
- `ping()` — called every 3s from widget timer; sends `PING`, prunes stale members, triggers `onRoomEnded` on expiry
- `getNearbyRooms()` — returns active `NearbyRoom` list (prunes expired rooms/members), used by popup for non-members

**Callbacks (set by `MyProjectActivity`):**
- `onRoomInvite: ((FocusRoom) -> Unit)?` — fires on EDT when an INVITE packet arrives for this user
- `onRoomEnded: (() -> Unit)?` — fires on EDT when room expires or END/KICK received

---

## UI: Peers Popup (`showPeersDialog`)

The popup is a `JDialog` (undecorated, MODELESS, transparent background) with a custom rounded-rect `root` panel.

**Critical layout rule:** The popup is a fixed **300px wide** `BoxLayout Y_AXIS` stack. Every direct child must have:
```kotlin
child.minimumSize = Dimension(popupWidth, 0)    // forces BoxLayout to allocate exactly 300px
child.maximumSize = Dimension(popupWidth, N)     // caps height
```
Without `minimumSize`, BoxLayout Y_AXIS computes `min(max(contentMinWidth, containerWidth), maxWidth)` — if `contentMinWidth > containerWidth`, the child overflows the container and gets clipped.

**Popup sections (top to bottom):**
1. **Header** — "Listening nearby" + peer count badge
2. **Vibe row** (conditional) — shown if `getTodayVibeCount() > 0`
3. **Peer list** — one row per active peer (avatar + name + truncated track + optional invite button); scrollable if > 5 peers
4. **Divider**
5. **Focus Room section** — one of three states:
   - User IS in a room: header with live countdown + member list + Leave/End Room button
   - User is NOT in a room but nearby rooms exist: "Focus Room Nearby" cards (host, member count, countdown) + Start Room buttons
   - User is NOT in a room and no nearby rooms: just Start Room duration buttons (25m / 45m / 60m)
6. **Divider**
7. **Ghost mode toggle** — locked (alpha 0.35) while in a room

**Popup refresh timer (1-second `javax.swing.Timer`):**
- Always updates `timerLbl` (active room countdown) and `nearbyTimerLabels` (nearby room countdowns)
- Every 3 ticks: checks `peerSnapshot`, `memberSnapshot`, `nearbySnapshot` — rebuilds popup on any change
- If `wasInRoom != nowInRoom`, rebuilds immediately

**Track label truncation** — pixel-accurate via `JLabel().getFontMetrics(font)`:
```kotlin
val maxTrackPx = popupWidth - 28 - 38 - 20 - (if (hasInviteBtn) 74 else 0) - 4
```

---

## Spotify Integration

All platform services implement `SpotifyService` and are created by `SpotifyServiceFactory` based on `os.name`.

**macOS — `SpotifyMacService`** (AppleScript / `osascript`)
- `getCurrentTrack()` → `SpotifyState(isRunning, isPlaying, trackInfo, volume)`
- `trackInfo` format: `"Artist - Track Name"`
- All AppleScript calls run on a daemon thread with a 3-second process timeout and 5-second future timeout
- `setVolume()` dispatches to a pooled thread to avoid blocking EDT

**Linux — `SpotifyLinuxService`** (D-Bus / MPRIS2, with `playerctl` preferred)
- Falls back from `playerctl` → raw `dbus-send` if playerctl is absent
- Snap Spotify is blocked by AppArmor; `snapPermissionBlocked` flag triggers an install-fix notification

**Windows — `SpotifyWindowsService`** (PowerShell subprocesses, no extra dependencies)
- Track/playback/progress — Windows System Media Transport Controls (SMTC) via WinRT, requires Windows 10 1903+
- Volume get/set — Windows Core Audio (WASAPI) via inline `Add-Type` C# COM stubs; controls system master volume (SMTC has no volume API)
- Filters SMTC sessions by `SourceAppUserModelId` containing `"spotify"` to avoid reading the wrong app
- `cachedVolume` is updated every 3 s by `getCurrentTrack()` so `getVolume()`/`increaseVolume()`/`decreaseVolume()` need no extra PowerShell round-trip

---

## Threading Model

| Thread | What runs there |
|---|---|
| EDT | All Swing UI, popup creation, timer callbacks (`invokeLater`) |
| `Spotyy-Discovery` daemon | UDP socket listen loop (`NetworkDiscoveryService`) |
| Pooled (IntelliJ) | AppleScript / PowerShell calls, UDP broadcast sends, `FocusRoomService.invitePeer()` |
| Coroutine IO (`Dispatchers.IO`) | `MyProjectActivity.execute()` startup |
| `javax.swing.Timer` | Status bar 3s poll + popup 1s refresh (fires on EDT) |

**Rule:** Never do network I/O, AppleScript, or PowerShell calls on the EDT. Always use `executeOnPooledThread` or a background thread, then `invokeLater` to update UI.

---

## Key Constraints & Gotchas

1. **Platform-specific backends** — macOS uses AppleScript, Linux uses D-Bus/playerctl, Windows uses SMTC + WASAPI via PowerShell; each spawns subprocesses on background threads
2. **UDP is unreliable** — always design for packet loss; PING every 3s + 10s timeout is the heartbeat
3. **Same subnet required** — most routers drop 255.255.255.255 limited broadcast; `NetworkDiscoveryService` iterates all active non-loopback interfaces to get subnet broadcast addresses (e.g. 192.168.1.255)
4. **BoxLayout Y_AXIS width** — child width = `min(max(child.minWidth, container.width), child.maxWidth)`. If `child.minWidth > container.width`, the child overflows. Always set BOTH `minimumSize` and `maximumSize` on every stack child to pin width to exactly `popupWidth = 300`
5. **Ghost mode** — when enabled, sends one empty broadcast and stops; `localTrack` is cleared; popup pill is locked at `alpha = 0.35` only when `isInRoom`
6. **Focus Room is invite-only** — `startRoom()` does NOT broadcast; `invitePeer()` sends a directed INVITE (only the named target sees it); non-members see the room via PING packets passively
7. **`preferredSize = Dimension(w, 0)`** causes `pack()` to create a zero-height dialog — use an anonymous subclass overriding `getPreferredSize()` instead
8. **Review nudge** — stored in `PropertiesComponent`; shows once, ≥7 days after first use and only if song history has entries (user actually listened); actions: Leave a Review (→ `https://plugins.jetbrains.com/plugin/27332-spotyy/reviews`) / Don't Show Again; keys: `spotyy.install.date`, `spotyy.review.shown`
9. **Side panel (tool window `Spotyy`)** — `toolwindow/` (Lyrics + History tabs). Reads playback via `NowPlayingService`, which the status bar's 3 s poll feeds (`NowPlayingService.publish(state)`), so it adds no extra AppleScript/D-Bus/PowerShell calls; it only polls itself if nothing published for 4.5 s while the panel is visible. Lyrics come from LRCLIB (`lyrics/LyricsService`, no key; only fetched while the panel is showing); synced highlight on macOS/Linux, plain text on Windows (`NowPlayingService.positionSyncSupported`). Song history is an app-level `PersistentStateComponent` (`history/SongHistoryService`, `spotyy-history.xml`, roaming disabled): last `SongHistory.MAX_ENTRIES` = 50 songs within 7 days (same in VS Code `history.ts`)
10. **Lyrics script switch** — "Aa" button in the Lyrics panel header (`LyricsPanel.ScriptButton`): Original / Roman / Devanagari / Bengali / Gurmukhi / Gujarati / Odia / Tamil / Telugu / Kannada / Malayalam, saved app-wide as `spotyy.lyrics.script` (`LyricsScriptPreference`). `lyrics/script/Transliterator` is pure Kotlin, offline, line-count preserving (timestamps stay aligned). Devanagari is the pivot: Urdu → Devanagari (lexicon in `Lexicon.URDU`, then `UrduReader` rules) → Roman (`RomanWriter`, with schwa deletion). Roman → Devanagari only when `isRomanHindi()` says the song is Roman Hindi; English words/songs are never touched. Script switch uses `LyricsView.replaceText` so the highlighted line and sync are kept. Other Indian scripts: `IndicScripts`/`Indic` (offset from the Devanagari block, per-script `MASK` generated from Unicode names, `SUBSTITUTE` for missing letters, per-script spelling rules: final virama in Tamil/Telugu/Kannada/Malayalam for Hindi-spelled words, Malayalam chillu, Tamil ன, Gurmukhi tippi/bindi/addak, Bengali/Odia য়/ୟ); Roman of Dravidian/Odia sources keeps every vowel (`keepsFinalVowel`). In Kotlin use `getAccessibleContext()` on Swing components — the bare `accessibleContext` resolves to the null protected field
11. **What's New** — `whatsnew/WhatsNewService`: sticky balloon (`Spotyy Updates` group) once per plugin version, only for existing users (detected by `spotyy.install.date`/onboarding keys, so it must run before `ReviewNudgeService`, which writes the install date). Key `spotyy.whatsnew.version`. Update `NOTES` each release (blank = silent). Only one startup prompt: if What's New shows, the review nudge waits for the next start. VS Code mirror: `src/prompts.ts`
12. **Mascots** — `mascot/`: eight original characters in `MascotCharacter` (ids `bear` (default, Toffee)/`cat`/`bunny`/`panda`/`dog` (Biscuit)/`fox` (Jalebi)/`hamster` (Laddoo)/`koala` (Kulfi), each with its own features: ear/tail style, eye spot, tongue, bib, chest, cheek pouches, teeth, body width/height; the pre-release `bop` falls back to the bear; saved as `spotyy.mascot.character`, `custom` = own image; same ids as VS Code `spotyy.mascot.character`); per-character `MascotLook` (colours, ear/tail style, panda patches…) mirrored in `LOOKS` in `vscode/media/mascot.js`. Settings page shows animated picture tiles (`MascotConfigurable.Tile`, which needs its own `AccessibleContext`), the `SleekSlider` size slider (custom `BasicSliderUI`, re-installed in `updateUI`) and the current song's mood. `SPOTYY_MASCOT_FRAMES=/dir ./gradlew test --tests '*Mascot*'` writes frames for a preview GIF (`mascot-preview.gif`). `MascotOverlay` sits in the frame's `JLayeredPane` (PALETTE_LAYER) above the widget's Spotyy logo, `contains()` is false so clicks pass through; attached from `MyStatusBarWidget.install()`. `MascotMotion` (24-beat routine; states DANCING/CELEBRATING/WAITING/SLEEPING/CLOSED picked by `MascotDirector`; style `MascotMood` CHILL (sway)/GROOVE/HYPE (bigger) and tempo from `MascotTempo`: mood guessed from title/artist word lists (`guessMood`, mirrored in `vscode/src/mascot.ts`, fixture `mascot-mood.json`), else from the synced-lyrics word rate fed by `LyricsPanel`) is ported 1:1 to `vscode/media/mascotMotion.js`, checked against `vscode/src/test/fixtures/mascot-motion.json` (regenerate: `SPOTYY_REGEN_MASCOT=1 ./gradlew test --tests '*MascotTest*'`). `MascotPainter` (Java2D, 100×100 grid; 3D look from shading only: `ballPaint` radial gradients lit from the top left, fur tufts, floor shadow, glossy headphones) is mirrored in `vscode/media/mascot.js` (SVG gradients, ids unique per build). Settings: `spotyy.mascot.enabled`, `spotyy.mascot.character`, `spotyy.mascot.size` (percent 50–200, presets 75/100/140, same in VS Code), `spotyy.mascot.movement` (`roaming` default / `fixed`; roaming walks during routine beats 0–4 and 16–20 via `MascotRoam`, small steps, lane = Spotyy logo's left edge to the track label's right edge (`MascotOverlay.laneEnd`), never outside the widget; VS Code: within 2× its width near the Spotyy view corner; fixture `mascot-roam.json`; `MascotDirector` ignores missed Spotify readings for `CLOSE_GRACE_MS`), `spotyy.mascot.image` (Settings → Tools → Spotyy Mascot); Tools → Spotyy: Preview Mascot Dance (`MascotSettings.preview`, not saved, ends by itself after `PREVIEW_MS` = 15 s so the mascot never keeps dancing over a paused song; VS Code `spotyy.previewMascot` the same). VS Code can't draw above its status bar, so there the mascot lives in the Spotyy view's bottom-right corner (every tab); `spotyy.chooseMascot` quick pick
13. **Transliteration parity** — the VS Code port (`vscode/src/lyrics/script/`) must match Kotlin: both test against `vscode/src/test/fixtures/translit-parity.json`. After changing the Kotlin engine: `SPOTYY_REGEN_PARITY=1 ./gradlew test --tests '*TransliterationParityTest*'`, then port until `npm test` passes. Word lists come from Kotlin: after editing `Lexicon.kt`, run `node scripts/gen-lexicon.mjs` in `vscode/`
14. **How to Use guide** — `help/SpotyyGuide` (dialog, HTML built from `LyricsScript`, `MascotCharacter`, `SongHistory.MAX_ENTRIES`), action `Spotyy.ShowGuide` in Tools and as the ⓘ title action of the `Spotyy` tool window; What's New has a How to Use button. VS Code: `src/guide.ts` + command `spotyy.showGuide` (ⓘ in every Spotyy view title)

---

## Extension Points (plugin.xml)

```xml
<statusBarWidgetFactory id="..." implementation="MyStatusBarWidgetFactory"/>
<postStartupActivity implementation="MyProjectActivity"/>
<notificationGroup id="Spotyy" displayType="BALLOON"/>
```

---

## GitHub & Releases

- **Repo:** `magneto3572/Spotyy`
- **Release convention:** tag = version string (e.g. `0.0.4`), asset = `Spotyy-0.0.4.zip`
- **Marketplace upload:** use the zip from the GitHub release assets page

**Automated publishing** (GitHub Actions, triggered by pushing a tag):

| Tag | Workflow | Publishes | Secrets |
|---|---|---|---|
| `0.0.7` (plain version) | `.github/workflows/publish.yml` | JetBrains Marketplace + release zip | `PUBLISH_TOKEN` |
| `vscode-0.0.7` | `.github/workflows/publish-vscode.yml` | Release `.vsix`; Open VSX if `OVSX_PAT` set; VS Code Marketplace if `VSCE_PAT` set | `OVSX_PAT`, `VSCE_PAT` (both optional) |

The VS Code workflow fails if the tag doesn't match `vscode/package.json` `version`. No `VSCE_PAT` is configured (Azure DevOps now requires an Azure subscription to issue one), so the VS Code Marketplace release is a manual upload of the release `.vsix` at https://marketplace.visualstudio.com/manage/publishers/magneto3572.

---

## VS Code Extension (`vscode/`)

TypeScript port of the plugin for VS Code and forks (Cursor, Windsurf, VSCodium). **Wire-compatible** with the JetBrains plugin — any change to packet formats must be made on both sides.

| Kotlin | TypeScript |
|---|---|
| `SpotifyMacService` / `SpotifyLinuxService` / `SpotifyWindowsService` | `src/spotify/mac.ts` / `linux.ts` / `windows.ts` (async, `execFile`; Windows runs the same PowerShell scripts) |
| Lyrics/History tool window, `Transliterator` | `src/lyricsView.ts` + `media/lyrics.*`, `src/historyView.ts` + `media/history.*`, `src/lyrics/` |
| `WhatsNewService` / `ReviewNudgeService` | `src/prompts.ts` (pure rules) + `showStartupPrompt` in `extension.ts` |
| `mascot/` | `media/mascot.js` (bottom-right of the Spotyy view, every tab; fed by the Lyrics pane), `src/mascot.ts` (custom image loading) |
| `NetworkDiscoveryService` | `src/network.ts` (Node `dgram`, `reuseAddr`) |
| `FocusRoomService` | `src/focusRoom.ts` |
| `MyStatusBarWidget` | `src/statusBar.ts` (status bar items) + `src/peersView.ts` / `media/peers.{js,css}` (Nearby tab) |
| Tool window tabs | `src/mainView.ts`: the one sidebar view `spotyy.main` with tabs Nearby/Lyrics/History (`media/main.{js,css}`). The three providers get a `PaneView` stand-in; messages carry the pane name, `media/main.js` routes them (`window.spotyyPane(name)`, since `acquireVsCodeApi()` works once per page). Each pane's CSS is scoped to `.pane-<name>`. Activity Bar icon `media/activity.svg` = the Spotyy logo |
| `PropertiesComponent` | `context.globalState` via `KeyValueStore` (`src/store.ts`) |

```bash
cd vscode
npm run typecheck && npm test   # node:test protocol tests, no real sockets
npm run build                   # esbuild → dist/extension.js
npm run package                 # → spotyy-<version>.vsix
```
`network.ts` / `focusRoom.ts` must not import `vscode` (they're unit-tested under plain Node). Webview renders untrusted peer data with `textContent` only.
