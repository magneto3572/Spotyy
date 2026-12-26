/**
 * Windows backend: port of SpotifyWindowsService.kt, same PowerShell scripts.
 * - Track/playback/position: System Media Transport Controls (SMTC, Windows 10 1903+)
 * - Volume: system master volume through Core Audio (WASAPI) via an inline Add-Type C# stub
 * Each script is written to a temp .ps1 file and run with -File, so quotes survive verbatim.
 */
import { execFile } from 'child_process';
import { promises as fs } from 'fs';
import * as os from 'os';
import * as path from 'path';
import { splitLimit } from './mac';
import { NOT_RUNNING, SpotifyPermissionProblem, SpotifyService, SpotifyState } from './types';

const AUDIO_TYPE_DEF = `Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;

[ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
class MMDeviceEnumerator {}

[Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IMMDeviceEnumerator {
    void EnumAudioEndpoints(uint dataFlow, uint dwStateMask, IntPtr ppDevices);
    void GetDefaultAudioEndpoint(uint dataFlow, uint role, out IMMDevice ppEndpoint);
}

[Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IMMDevice {
    void Activate(ref Guid iid, uint dwClsCtx, IntPtr pActivationParams,
        [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);
}

[Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IAudioEndpointVolume {
    void RegisterControlChangeNotify(IntPtr pNotify);
    void UnregisterControlChangeNotify(IntPtr pNotify);
    void GetChannelCount(out uint pnChannelCount);
    void SetMasterVolumeLevel(float fLevelDB, ref Guid pguidEventContext);
    void SetMasterVolumeLevelScalar(float fLevel, ref Guid pguidEventContext);
    void GetMasterVolumeLevel(out float pfLevelDB);
    void GetMasterVolumeLevelScalar(out float pfLevel);
}

public static class AudioManager {
    static readonly Guid AEV_IID = new Guid("5CDF2C82-841E-4546-9722-0CF74078229A");

    static IAudioEndpointVolume GetAEV() {
        var en = (IMMDeviceEnumerator)new MMDeviceEnumerator();
        IMMDevice device;
        en.GetDefaultAudioEndpoint(0 /* eRender */, 1 /* eMultimedia */, out device);
        var iid = AEV_IID;
        object aevObj;
        device.Activate(ref iid, 23 /* CLSCTX_ALL */, IntPtr.Zero, out aevObj);
        return (IAudioEndpointVolume)aevObj;
    }

    public static int GetVolume() {
        float level;
        GetAEV().GetMasterVolumeLevelScalar(out level);
        return (int)(level * 100);
    }

    public static void SetVolume(int percent) {
        var aev = GetAEV();
        float level = Math.Max(0f, Math.Min(1f, percent / 100f));
        var ctx = Guid.Empty;
        aev.SetMasterVolumeLevelScalar(level, ref ctx);
    }
}
'@`;

// Loads WinRT, defines Await, and sets $session to Spotify's SMTC session (or $null).
const SMTC_SETUP = `Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and
    $_.GetParameters().Count -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation\`1'
})[0]
function Await($Op, $T) {
    $task = $asTaskGeneric.MakeGenericMethod($T).Invoke($null, @($Op))
    $task.Wait(-1) | Out-Null
    $task.Result
}
[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$session = $null
foreach ($s in $mgr.GetSessions()) {
    if ($s.SourceAppUserModelId -like '*spotify*') { $session = $s; break }
}`;

// Format: isRunning|status|trackInfo|positionMs|durationMs
export const GET_TRACK_SCRIPT = `# Track names in Hindi/Urdu/etc. need UTF-8 output; no BOM, or it would prefix the first field.
try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false } catch {}
${SMTC_SETUP}
if (-not $session) {
    Write-Output "0|stopped||0|0"
    exit
}
try {
    $smgrAsm   = ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]).Assembly
    $propsType = $smgrAsm.GetType('Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties')
    $props     = Await ($session.TryGetMediaPropertiesAsync()) $propsType
    $timeline  = $session.GetTimelineProperties()
    $playback  = $session.GetPlaybackInfo()
    $playing   = $playback.PlaybackStatus.ToString() -eq 'Playing'
    $posMs     = [long]$timeline.Position.TotalMilliseconds
    $endMs     = [long]$timeline.EndTime.TotalMilliseconds
    if ($endMs -eq 0) { $endMs = [long]$timeline.MaxSeekTime.TotalMilliseconds }
    $status    = if ($playing) { 'playing' } else { 'paused' }
    $artist    = $props.Artist
    $title     = $props.Title
    $track     = if ($artist) { "$artist - $title" } else { $title }
    Write-Output "1|$status|$track|$posMs|$endMs"
} catch {
    Write-Output "1|paused||0|0"
}`;

const GET_VOLUME_SCRIPT = `${AUDIO_TYPE_DEF}
try { Write-Output ([AudioManager]::GetVolume()) } catch { Write-Output 50 }`;

const setVolumeScript = (v: number): string => `${AUDIO_TYPE_DEF}
[AudioManager]::SetVolume(${Math.round(v)})`;

const controlScript = (method: 'TryTogglePlayPauseAsync' | 'TrySkipNextAsync' | 'TrySkipPreviousAsync'): string => `${SMTC_SETUP}
if ($session) { Await ($session.${method}()) ([bool]) | Out-Null }`;

const HAS_SESSION_SCRIPT = `${SMTC_SETUP}
if ($session) { Write-Output "1" } else { Write-Output "0" }`;

/** Parses GET_TRACK_SCRIPT output. */
export function parseWindowsTrack(result: string | null, volume: number): SpotifyState {
  if (result === null) return { ...NOT_RUNNING, volume };
  const parts = splitLimit(result.replace(/^﻿/, ''), '|', 5);
  if (parts.length < 3) return { ...NOT_RUNNING, volume };
  const num = (s: string | undefined): number => {
    const n = Number((s ?? '').trim());
    return s !== undefined && s.trim() !== '' && Number.isFinite(n) ? Math.trunc(n) : 0;
  };
  const track = parts[2].trim();
  return {
    isRunning: parts[0] === '1',
    isPlaying: parts[1] === 'playing',
    trackInfo: track !== '' ? track : null,
    volume,
    positionMs: num(parts[3]),
    durationMs: num(parts[4]),
  };
}

export class SpotifyWindowsService implements SpotifyService {
  readonly permissionProblem: SpotifyPermissionProblem = null; // SMTC needs no permission
  private cachedVolume = 50;
  private volumePollTick = 0;
  /** A controllable Spotify SMTC session existed at the last poll (not just a spotify process). */
  private lastKnownHasSession = false;

  async getCurrentTrack(): Promise<SpotifyState> {
    // Volume every ~30 s, separately, so the Add-Type compile never delays the track poll.
    if (this.volumePollTick++ % 10 === 0) {
      void runPowerShell(GET_VOLUME_SCRIPT).then(r => {
        const v = r === null ? NaN : parseInt(r, 10);
        if (Number.isFinite(v)) this.cachedVolume = v;
      });
    }
    const state = parseWindowsTrack(await runPowerShell(GET_TRACK_SCRIPT), this.cachedVolume);
    this.lastKnownHasSession = state.isRunning;
    return state;
  }

  async playPause(): Promise<void> {
    if (this.lastKnownHasSession || (await runPowerShell(HAS_SESSION_SCRIPT)) === '1') {
      await runPowerShell(controlScript('TryTogglePlayPauseAsync'));
      this.lastKnownHasSession = true;
      return;
    }
    await this.launchSpotifyAndPlay();
  }

  async nextTrack(): Promise<void> {
    if (this.lastKnownHasSession) await runPowerShell(controlScript('TrySkipNextAsync'));
  }

  async previousTrack(): Promise<void> {
    if (this.lastKnownHasSession) await runPowerShell(controlScript('TrySkipPreviousAsync'));
  }

  async getVolume(): Promise<number> {
    return this.cachedVolume;
  }

  async setVolume(volume: number): Promise<void> {
    const safe = Math.round(Math.min(100, Math.max(0, volume)));
    this.cachedVolume = safe;
    await runPowerShell(setVolumeScript(safe));
  }

  async increaseVolume(amount = 10): Promise<void> { await this.setVolume(this.cachedVolume + amount); }
  async decreaseVolume(amount = 10): Promise<void> { await this.setVolume(this.cachedVolume - amount); }

  /** Spotify closed: open it via its URI handler, then toggle once a media session appears (≤ 20 s). */
  private async launchSpotifyAndPlay(): Promise<void> {
    const appData = process.env.APPDATA;
    const exe = appData ? path.join(appData, 'Spotify', 'Spotify.exe') : null;
    const started = exe && (await fs.stat(exe).then(() => true, () => false))
      ? spawnDetached(exe, [])
      : spawnDetached('cmd.exe', ['/c', 'start', '', 'spotify:']);
    if (!started) return;
    const deadline = Date.now() + 20_000;
    while (Date.now() < deadline) {
      await new Promise(r => setTimeout(r, 1500));
      if ((await runPowerShell(HAS_SESSION_SCRIPT)) === '1') {
        await runPowerShell(controlScript('TryTogglePlayPauseAsync'));
        this.lastKnownHasSession = true;
        return;
      }
    }
  }
}

function spawnDetached(cmd: string, args: string[]): boolean {
  try {
    const child = execFile(cmd, args, { windowsHide: true });
    child.on('error', () => undefined);
    child.unref();
    return true;
  } catch {
    return false;
  }
}

/** Runs a script through `powershell.exe -File`; resolves trimmed stdout or null. Never rejects. */
export async function runPowerShell(script: string): Promise<string | null> {
  let dir: string | null = null;
  try {
    dir = await fs.mkdtemp(path.join(os.tmpdir(), 'spotyy-'));
    const file = path.join(dir, 'script.ps1');
    // BOM so Windows PowerShell 5.1 reads the file as UTF-8
    await fs.writeFile(file, '﻿' + script, 'utf8');
    return await new Promise<string | null>(resolve => {
      execFile('powershell.exe',
        // -MTA: STA deadlocks when a WinRT completion marshals back to the blocked thread.
        ['-MTA', '-WindowStyle', 'Hidden', '-NonInteractive', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', file],
        { timeout: 10_000, windowsHide: true, encoding: 'utf8', maxBuffer: 1024 * 1024 },
        (err, stdout) => {
          const out = (stdout ?? '').trim();
          resolve(err && out === '' ? null : out === '' ? null : out);
        });
    });
  } catch {
    return null;
  } finally {
    if (dir) void fs.rm(dir, { recursive: true, force: true }).catch(() => undefined);
  }
}
