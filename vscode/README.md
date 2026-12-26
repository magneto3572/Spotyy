# Spotyy for VS Code

Spotify controls in your status bar, plus a **local-network team music layer**: see what teammates on the same Wi-Fi are listening to, get vibe-match highlights, and focus together in Focus Rooms.

Works in **VS Code, Cursor, Windsurf, VSCodium** and other VS Code–based editors. It interoperates with the [Spotyy JetBrains plugin](https://plugins.jetbrains.com/plugin/27332-spotyy), so IntelliJ and VS Code users on the same network see each other and can share Focus Rooms.

![Spotyy in the VS Code status bar](media/screenshots/statusbar.png)

![Listening Nearby and Focus Room](media/screenshots/sidebar.png)

## Features

- **Playback controls**: previous / play-pause / next, now-playing track and volume in the status bar, with a live progress ring around the play button (same look as the JetBrains plugin)
- **One Spotyy view with tabs**: click the Spotyy logo in the Activity Bar for **Nearby**, **Lyrics** and **History** tabs
- **Listening nearby** (Nearby tab): teammates on your LAN and what they're playing
- **Vibe match**: highlights when you and a teammate play the same song (✦) or the same artist (∼)
- **Focus Rooms**: start a 25 / 45 / 60 minute shared countdown and invite teammates; the host can remove members
- **Ghost mode**: stop broadcasting what you listen to
- **Lyrics** (Lyrics tab): lyrics for the current song from [LRCLIB](https://lrclib.net), free and with no login
  - On macOS and Linux the line being sung is highlighted in green and the view auto-scrolls karaoke-style. On Windows you get plain lyrics, because the OS doesn't report a reliable song position.
  - The **Aa** button switches the script: **original** or **Roman (English letters), Devanagari, Bengali, Gurmukhi (Punjabi), Gujarati, Odia, Tamil, Telugu, Kannada and Malayalam**. For example, Urdu or Punjabi lyrics can be read in Roman, and Hindi lyrics in Tamil letters. The words stay the same, the highlight keeps going and English lyrics are never touched. This runs offline, with the same engine as the JetBrains plugin.
- **History** (History tab): your last 50 songs from the past 7 days, grouped by day. Click a song to copy it. Older songs drop off automatically.
- **How to Use guide**: the **ⓘ** button on any Spotyy view, or **Spotyy: How to Use**, opens a page that explains every feature.
- **Dancing mascot** in the bottom corner of the Spotyy view, on every tab: Toffee the fluffy bear by default, or pick Miso (cat), Mochi (bunny), Bao (panda), Biscuit (puppy), Jalebi (fox), Laddoo (hamster) or Kulfi (koala), all fluffy and in headphones, or your own image or GIF, in small, medium, large or any size from 50% to 200% (**Spotyy: Choose Mascot…**). It dances a 24-beat routine while music plays, bigger and faster for party or rap songs and a slow sway for sufi or romantic ones (guessed from the title, artist and lyrics' pace), takes small steps along the bottom of the view near its corner (or stays put: **Choose Mascot…** → Movement → Fixed), jumps for joy when the song changes, sits and waits when paused, then falls asleep, and can be turned off.
- **What's New** after an update, and a one-time **review prompt** after about a week of use

## Requirements

- The **Spotify desktop app** (the web player isn't supported)
- **macOS**: uses AppleScript. On first use, allow your editor to control Spotify in *System Settings → Privacy & Security → Automation*.
- **Linux**: uses MPRIS over D-Bus. Installing `playerctl` is recommended. Snap-packaged Spotify blocks D-Bus access; use the official `.deb`.
- **Windows**: Windows 10 1903 or later. Uses the System Media Transport Controls through PowerShell, the same way as the JetBrains plugin. Volume is the system master volume.
- Team features need everyone on the **same subnet**, with UDP port **57372** open for broadcasts.

## Commands

All commands are under **Spotyy:** in the Command Palette: Play / Pause, Next Track, Previous Track, Volume Up/Down, Set Volume…, Show Listening Nearby, Toggle Ghost Mode, Start Focus Room…, Leave Focus Room, Show Lyrics, Show Song History, Clear Song History, Choose Mascot…, Preview Mascot Dance.

## Settings

| Setting | Default | Description |
|---|---|---|
| `spotyy.statusBar.maxTrackLength` | `40` | Max characters of the track name in the status bar |
| `spotyy.statusBar.showVolume` | `true` | Show the volume item |
| `spotyy.mascot.enabled` | `true` | Show the dancing mascot in the Spotyy view |
| `spotyy.mascot.character` | `bear` | `bear`, `cat`, `bunny`, `panda`, `dog`, `fox`, `hamster`, `koala`, or `custom` for your own image |
| `spotyy.mascot.size` | `100` | Size in percent: `75` small, `100` medium, `140` large, `50`–`200` (also **Choose Mascot… → Size…**) |
| `spotyy.mascot.customImage` | `""` | Path to your own PNG, GIF or JPG (up to 8 MB), used when the character is `custom` |

## Privacy

Spotyy broadcasts your OS username and current track over UDP to your local subnet only. The only internet request is the lyrics lookup: while the Spotyy view is open, the current song's title, artist and length go to LRCLIB. Song history stays in the editor's local storage. Turn on Ghost mode to stop broadcasting.

## Development

```bash
npm install
npm run build        # bundle to dist/extension.js
npm test             # protocol/unit tests
npm run package      # produce spotyy-x.y.z.vsix
npm run icons        # rebuild media/spotyy-icons.woff (needs: python3 -m pip install fonttools)
```

Press F5 from the `vscode/` folder (with `.vscode/launch.json`) to launch an Extension Development Host.
