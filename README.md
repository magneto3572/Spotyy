<p align="center">
  <img src="src/main/resources/META-INF/pluginIcon.svg" alt="Spotyy logo" width="96"/>
</p>

<h1 align="center">Spotyy</h1>

<p align="center">
  <b>Spotify controls in your IDE status bar, plus a local-network music layer for your team.</b><br/>
  See what teammates on the same Wi-Fi are listening to, catch vibe matches, and focus together in shared Focus Rooms.
</p>

<p align="center">
  <a href="https://plugins.jetbrains.com/plugin/27332-spotyy"><img src="https://img.shields.io/jetbrains/plugin/v/27332-spotyy?label=JetBrains%20Marketplace" alt="JetBrains Marketplace version"/></a>
  <a href="https://plugins.jetbrains.com/plugin/27332-spotyy"><img src="https://img.shields.io/jetbrains/plugin/d/27332-spotyy" alt="JetBrains Marketplace downloads"/></a>
  <img src="https://img.shields.io/badge/platform-macOS%20%7C%20Linux%20%7C%20Windows-lightgrey" alt="macOS, Linux and Windows"/>
  <img src="https://img.shields.io/badge/Spotify-desktop%20app-1DB954" alt="Spotify desktop app"/>
  <img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT license"/>
</p>

<p align="center">
  <code>spotify</code> · <code>music</code> · <code>productivity</code>
</p>

<p align="center">
  <a href="#features">Features</a> •
  <a href="#installation">Installation</a> •
  <a href="#usage">Usage</a> •
  <a href="#platform-support">Platform support</a> •
  <a href="#privacy">Privacy</a> •
  <a href="#development">Development</a>
</p>

---

Spotyy works in every JetBrains IDE (IntelliJ IDEA, Android Studio, PyCharm, WebStorm, GoLand, CLion, Rider and the rest) and, through a separate extension, in VS Code, Cursor, Windsurf and VSCodium. It talks to the **Spotify desktop app through your operating system's own media controls**. It doesn't use the Spotify Web API, so you don't need a Spotify login, developer key or Premium account.

## Screenshots

<p align="center">
  <img src="src/main/resources/screenshot/screenshot1.png" alt="Spotyy playback controls in the status bar" width="600"/>
</p>

<p align="center">
  <img src="src/main/resources/screenshot/screenshot3.png" alt="Listening nearby, Focus Room and Ghost mode" width="600"/>
</p>

<!-- SCREENSHOT PLACEHOLDER: vibe match highlight in the "Listening nearby" popup -->
<!-- SCREENSHOT PLACEHOLDER: Focus Room in progress (member list + countdown) -->
<!-- SCREENSHOT PLACEHOLDER: Spotyy for VS Code (status bar + sidebar) -->

## Features

### Playback in the status bar

- **Spotyy logo and Now Playing**: the artist and track name, refreshed every 3 seconds
- **Previous / Play-Pause / Next**: with a progress ring around the play button that shows how far into the song you are
- **Volume**: click the volume icon for an inline slider. It closes by itself after 5 seconds.
- **Auto-launch**: press play while Spotify is closed and Spotyy starts it and begins playback
- **Theme-aware**: icons and colours follow your IDE's light or dark theme
- **Off the UI thread**: all Spotify communication runs on background threads, so the editor never stalls

### Lyrics and song history (side panel)

Open the **Spotyy** tool window on the right edge of the IDE (one click on its stripe button, or **Tools → Spotyy: Toggle Lyrics Panel**). The status bar stays exactly as it is.

- **Lyrics**: lyrics for the current song from [LRCLIB](https://lrclib.net), a free lyrics service that needs no login or API key
  - On **macOS and Linux** the line being sung is highlighted in green and the panel scrolls along karaoke-style. Scroll by hand and auto-scroll pauses for a few seconds.
  - On **Windows** the media controls don't report a reliable song position, so you get the full lyrics without live sync.
  - If no lyrics exist, the track is instrumental or you're offline, the panel says so plainly.
  - **Switch script**: the **Aa** button next to the song title shows lyrics in the **original script** or in **Roman (English letters), Devanagari, Bengali, Gurmukhi (Punjabi), Gujarati, Odia, Tamil, Telugu, Kannada and Malayalam**. Lyrics written in Hindi (Devanagari), Urdu, Roman Hindi, Punjabi (Gurmukhi), Bengali, Gujarati, Odia, Tamil, Telugu, Kannada or Malayalam can be read in any of them, so a Punjabi song can be read in Roman, a Hindi song in Tamil letters, and so on. Only the letters change, not the words, and the karaoke highlight keeps going. Each script follows its own spelling rules (a virama for silent final consonants in Tamil, Telugu, Kannada and Malayalam, tippi and addak in Gurmukhi, and so on). The choice is remembered. English lyrics are never changed. It all runs inside the plugin with no extra service. Urdu doesn't write short vowels, so rare Urdu words are a best guess.
- **History**: your **last 50 songs** from the past 7 days, grouped by day with the time you played it. A song is logged as soon as it starts playing; older songs drop off as new ones are played, and anything older than 7 days is removed automatically. The History tab shows how many of the 50 are used. Double-click a song to copy "Artist - Title". History stays on your machine and isn't synced.

<!-- SCREENSHOT PLACEHOLDER: Lyrics panel with the current line highlighted -->
<!-- SCREENSHOT PLACEHOLDER: History panel (last 50 songs) -->

### Dancing mascots

A small, fluffy mascot floats just above the Spotyy part of the status bar. The status bar itself doesn't change. There are eight original characters, all round, big-eyed and wearing green headphones. They are shaded to look 3D even when small: soft fur, round lit shapes, a shadow on the floor and glossy headphones:

| Toffee (default) | Miso | Mochi | Bao | Biscuit | Jalebi | Laddoo | Kulfi |
|---|---|---|---|---|---|---|---|
| fluffy bear | cat | bunny | panda | puppy | fox | hamster | koala |

![Spotyy mascots dancing and sleeping](mascot-preview.gif)

- **Music playing**: a 24-beat dance routine. It bobs its head and looks around, waves a paw, spins, side-steps with paws up, does little hops and a big jump, claps and twists, with its ears flapping and tail wagging the whole time.
- **Roaming or fixed**: by default the mascot takes small steps left and right while it dances, staying right above the Spotyy name and the song name, never past the widget. Pick **Fixed** in Settings → Tools → Spotyy Mascot → Movement to keep it in one place above the Spotyy logo.
- **The dance follows the song**: Spotify doesn't tell apps a song's genre or BPM, so Spotyy guesses from the title and artist. Party, remix, rap and EDM tracks get a **hype** dance: faster, higher jumps, bigger moves. Sufi, romantic, lofi or "slowed + reverb" tracks get a **chill** sway: slow, no jumps, paws gently up and eyes closed in bliss. Everything else gets the normal groove. The tempo comes from the synced lyrics (how quickly the words come, about 90 to 150 BPM), and that pace also picks the style when the name gives no clue. The mascot settings page shows what it made of the song that's playing.
- **New song**: it jumps for joy, with happy ^^ eyes and sparkles.
- **Paused**: it sits and waits (blinking, looking around, tapping a paw), and after 15 seconds it falls asleep (little "z z").
- **Spotify closed**: fast asleep and faded.
- **Choose your mascot** in **Settings → Tools → Spotyy Mascot**: click a character (the picked one dances right there), or pick **Your image** to use your own PNG, GIF or JPG (up to 8 MB). Your own image hops and sways along the same way, and an animated GIF keeps its own animation too. The choice is saved.
- **Size**: Small (75%), Medium (100%) or Large (140%), or drag the slider anywhere from 50% to 200%. The choice is saved.
- **Turn it off**: untick the checkbox on the same page.
- **Tools → Spotyy: Preview Mascot Dance** makes the mascot dance for 15 seconds without music, then it follows Spotify again (sits down when the song is paused).
- The mascot never catches clicks: everything passes through to the editor underneath.

### Team music layer (local network)

Click the team button in the Spotyy status bar widget to open the **Listening nearby** panel.

- **Listening nearby**: everyone on your Wi-Fi or LAN running Spotyy (JetBrains or VS Code) and what they're playing right now
- **Vibe match**: a highlight when you and a teammate play the **same song** (✦) or the **same artist** (∼), plus a "vibe matches today" counter that resets at midnight
- **Focus Rooms**: start a shared 25, 45 or 60 minute countdown and invite teammates by name. Invites are private: only the person you invite gets the notification.
  - Live member list and countdown for everyone in the room
  - The host can remove members or **End Room**, which closes it for everyone
  - **Nearby rooms**: rooms you weren't invited to still show who's hosting, how many people are inside and how much time is left
- **Ghost mode**: stop broadcasting what you listen to. You can still see others. It's locked while you're in a Focus Room so room members stay visible to each other.

### Spotyy for VS Code

A TypeScript port in [`vscode/`](vscode/) brings the same status bar controls, team layer, lyrics (with the same script switch), song history, How to Use guide, review prompt, What's New popup and the dancing mascots to **VS Code, Cursor, Windsurf and VSCodium**, on macOS, Linux and Windows. VS Code has no API for drawing above the status bar, so there the mascot dances in the corner of the Lyrics view. Both plugins use the same network protocol, so JetBrains and VS Code users on the same network see each other and can share Focus Rooms. See [`vscode/README.md`](vscode/README.md).

### Small extras

- **How to Use guide**: the **ⓘ** button in the Spotyy panel's title bar (or **Tools → Spotyy: How to Use**) opens one page that explains every feature and where to find it. In VS Code: the ⓘ button on any Spotyy view, or **Spotyy: How to Use**.
- **First-run setup guide**: OS-aware onboarding that checks Spotify (and `playerctl` on Linux) and walks you through Automation permission on macOS, with one-click copy commands
- **What's New**: the first time Spotyy runs after an update, a small popup lists what's new, with a button that opens the Lyrics panel. It shows once per version.
- **Review prompt**: after about a week of use, Spotyy asks once whether you'd like to rate it on the JetBrains Marketplace. "Don't show again" turns it off for good.

## Installation

### JetBrains IDEs

1. Open **Settings / Preferences → Plugins → Marketplace**
2. Search for **Spotyy** and click **Install**
3. Restart the IDE

Or install it from the [JetBrains Marketplace page](https://plugins.jetbrains.com/plugin/27332-spotyy).

### VS Code and forks

Install **Spotyy** from the VS Code Marketplace or Open VSX, or install the `.vsix` from the [GitHub releases](https://github.com/magneto3572/Spotyy/releases).

## Usage

1. Start the **Spotify desktop app** and play something.
2. Open any project. The Spotyy widget appears in the **bottom status bar**: logo, track name, previous / play-pause / next and volume.
3. Click the **team button** next to the controls to see who's listening nearby, start a Focus Room or turn on Ghost mode.
4. Click **Spotyy** on the right tool window bar for lyrics and your song history (last 50 songs). Click **ⓘ** in its title bar for the full **How to Use** guide.
5. To focus with a teammate, start a room (25, 45 or 60 min) and click **Invite** next to their name. They get a notification with a **Join** button.

No configuration is needed. Spotyy detects your OS and picks the right integration automatically.

## Platform support

| | macOS | Linux | Windows |
|---|---|---|---|
| Mechanism | AppleScript | MPRIS2 over D-Bus (`playerctl` if installed) | System Media Transport Controls (SMTC) + Core Audio |
| Play / pause / next / previous | ✅ | ✅ | ✅ |
| Now Playing + progress ring | ✅ | ✅ | ✅ |
| Volume | Spotify volume | Spotify volume | System master volume (SMTC has no app-volume API) |
| Lyrics | ✅ synced (karaoke) | ✅ synced (karaoke) | ✅ plain text |
| Song history (last 50 songs) | ✅ | ✅ | ✅ |
| Lyrics script switch, dancing mascots, What's New | ✅ | ✅ | ✅ |
| Team layer, Focus Rooms, Ghost mode | ✅ | ✅ | ✅ |

### Requirements

- **Spotify desktop app**, installed and running. The web player isn't supported.
- **macOS** 10.15+. On first use, allow your IDE in *System Settings → Privacy & Security → Automation → Spotify*.
- **Linux** with D-Bus (any modern distro). `playerctl` is recommended (`sudo apt install playerctl`). Snap Spotify blocks D-Bus access from IDEs; Spotyy detects this and offers the commands to switch to the official `.deb`.
- **Windows 10** version 1903 (May 2019 Update) or later. Works with both the direct-download and Microsoft Store builds of Spotify.
- **JetBrains IDE** 2023.1 or later (Android Studio Giraffe+).
- For team features, everyone must be on the **same subnet** with UDP port **57372** allowed.

## Privacy

The team layer broadcasts your **OS username and current track** over UDP to your **local subnet only**, with no account or server. Turn on **Ghost mode** to stop broadcasting.

The only internet request Spotyy makes is the lyrics lookup: when the Lyrics panel is open, the current song's title, artist and length are sent to LRCLIB. Song history is stored locally in the IDE's config folder and is never uploaded or synced.

## Development

Requires JDK 17.

```bash
git clone https://github.com/magneto3572/Spotyy.git
cd Spotyy

./gradlew compileKotlin     # compile
./gradlew check             # run tests
./gradlew runIde            # sandbox IDE with the plugin loaded
./gradlew buildPlugin       # plugin zip in build/distributions/
```

For the VS Code extension see [`vscode/README.md`](vscode/README.md). Architecture notes for contributors are in [`CLAUDE.md`](CLAUDE.md).

## Contributing

Bug reports and pull requests are welcome. [Open an issue](https://github.com/magneto3572/Spotyy/issues).

## License

MIT. See [LICENSE](LICENSE).

---

<p align="center">Made with ❤️ for developers who code to music</p>
