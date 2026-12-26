import type { PeersViewModel } from './viewModel';

/**
 * Markdown for the status bar hover popups, the VS Code stand-in for the JetBrains widget's popups
 * (VS Code doesn't let extensions open their own popups over the status bar, but an item's hover
 * is a popup right above it, and its command links work as buttons).
 *
 * Pure strings (no vscode import) so they're unit-tested. Peer names and tracks come from the
 * network: they're escaped, and the hover never renders HTML.
 */

/** Command link; args are passed to the command as JSON. */
export function cmd(label: string, command: string, args?: unknown[], title?: string): string {
  const q = args ? `?${encodeURIComponent(JSON.stringify(args))}` : '';
  const t = title ? ` "${title.replace(/"/g, '')}"` : '';
  return `[${label}](command:${command}${q}${t})`;
}

/** Escapes Markdown so untrusted text shows as typed and can't make links. */
export function esc(s: string): string {
  return s.replace(/[\\`*_{}[\]()#+\-.!|<>~]/g, c => `\\${c}`).replace(/\r?\n/g, ' ');
}

export const VOLUME_LEVELS = [0, 20, 40, 60, 80, 100];

/** Above the volume icon: a level bar and buttons for each level, like the JetBrains volume slider popup. */
export function volumePopup(volume: number): string {
  const v = Math.max(0, Math.min(100, Math.round(volume)));
  const filled = Math.round(v / 10);
  const bar = '▰'.repeat(filled) + '▱'.repeat(10 - filled);
  const levels = VOLUME_LEVELS
    .map(l => (Math.abs(l - v) < 5 ? `**${l}**` : cmd(String(l), 'spotyy.setVolumeTo', [l], `Set volume to ${l}%`)))
    .join(' · ');
  return [
    `**Volume** ${v === 0 ? '$(mute)' : '$(unmute)'} ${bar} ${v}%`,
    '',
    `${cmd('$(remove) 10', 'spotyy.volumeDown', undefined, 'Volume down')} · ${levels} · ${cmd('$(add) 10', 'spotyy.volumeUp', undefined, 'Volume up')}`,
  ].join('\n');
}

/** Above the Spotyy logo and the peers item: the JetBrains peers popup (Listening nearby, Focus Room, Ghost mode). */
export function peersPopup(m: PeersViewModel): string {
  const out: string[] = [];
  const n = m.peers.length;
  out.push(`**Listening nearby**${n ? ` · ${n}` : ''}`, '');
  if (m.todayVibeCount > 0) {
    out.push(`$(sparkle) ${m.todayVibeCount} vibe match${m.todayVibeCount === 1 ? '' : 'es'} today`, '');
  }
  if (n === 0) {
    out.push(m.ghostMode ? "_You're in Ghost mode: others can't see you_" : '_No one else is listening right now_', '');
  }
  const canInvite = m.room?.isHost ?? false;
  for (const p of m.peers) {
    const badge = p.match === 'SAME_SONG' ? ' · $(sparkle) **Vibing!**' : p.match === 'SAME_ARTIST' ? ' · same artist' : '';
    const action = canInvite && !p.inMyRoom ? ` · ${cmd('Invite', 'spotyy.inviteTeammate', [p.username], `Invite ${p.username} to your Focus Room`)}` : '';
    out.push(`- **${esc(p.username)}** — ${p.track ? esc(p.track) : '_paused_'}${badge}${action}`);
  }
  if (n) out.push('');
  out.push('---', '', '**Focus Room**', '');
  if (m.room) {
    const r = m.room;
    out.push(`$(watch) **${esc(r.remaining)}** left · hosted by ${r.isHost ? 'you' : esc(r.hostName)}`, '');
    for (const mem of r.members) {
      const who = mem.isMe ? `${esc(mem.username)} (you)` : esc(mem.username);
      const kick = r.isHost && !mem.isMe ? ` · ${cmd('Remove', 'spotyy.kickTeammate', [mem.username], `Remove ${mem.username} from the room`)}` : '';
      out.push(`- ${who}${mem.isHost ? ' · host' : ''}${kick}`);
    }
    out.push('', r.isHost ? cmd('$(close) End room', 'spotyy.leaveFocusRoom') : cmd('$(sign-out) Leave room', 'spotyy.leaveFocusRoom'));
    if (r.isHost) out.push('', '_Invite teammates from the list above_');
  } else {
    for (const r of m.nearbyRooms) {
      out.push(`- ${esc(r.hostName)}'s room · ${r.memberCount} in · ${esc(r.remaining)} left · _invite only_`);
    }
    if (m.nearbyRooms.length) out.push('');
    out.push(`Start: ${m.durations.map(d => cmd(`${d}m`, 'spotyy.startFocusRoomFor', [d], `Start a ${d}-minute Focus Room`)).join(' · ')}`);
  }
  out.push('', '---', '');
  const ghost = `$(eye-closed) Ghost mode: **${m.ghostMode ? 'on' : 'off'}**`;
  out.push(m.room ? `${ghost} · _locked while in a room_` : `${ghost} · ${cmd(m.ghostMode ? 'Turn off' : 'Turn on', 'spotyy.toggleGhostMode')}`);
  out.push('', `${cmd('$(layout-sidebar-right) Open Spotyy', 'spotyy.showPeers')} · ${cmd('$(info) How to Use', 'spotyy.showGuide')}`);
  return out.join('\n');
}
