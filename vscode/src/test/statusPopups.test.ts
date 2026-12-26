import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { esc, peersPopup, volumePopup } from '../statusPopups';
import { viewOnLeft } from '../viewLocation';
import type { PeersViewModel } from '../viewModel';

const base: PeersViewModel = {
  localUsername: 'me', ghostMode: false, todayVibeCount: 0, peers: [], room: null, nearbyRooms: [], durations: [25, 45, 60],
};

test('volume popup marks the current level and offers the others as buttons', () => {
  const md = volumePopup(40);
  assert.ok(md.includes('▰▰▰▰▱▱▱▱▱▱ 40%'));
  assert.ok(md.includes('**40**'));
  assert.ok(md.includes(`command:spotyy.setVolumeTo?${encodeURIComponent('[80]')}`));
  assert.ok(!md.includes(`command:spotyy.setVolumeTo?${encodeURIComponent('[40]')}`));
  assert.ok(md.includes('command:spotyy.volumeUp') && md.includes('command:spotyy.volumeDown'));
  assert.ok(volumePopup(0).includes('$(mute)'));
});

test('peers popup: start buttons when not in a room, ghost toggle, and no invite links for guests', () => {
  const md = peersPopup({ ...base, peers: [{ username: 'aman', track: 'Arijit Singh - Tum Hi Ho', match: 'SAME_SONG', inMyRoom: false }] });
  assert.ok(md.includes('**Listening nearby** · 1'));
  assert.ok(md.includes('**Vibing!**'));
  for (const d of [25, 45, 60]) assert.ok(md.includes(`command:spotyy.startFocusRoomFor?${encodeURIComponent(`[${d}]`)}`), String(d));
  assert.ok(md.includes('command:spotyy.toggleGhostMode'));
  assert.ok(!md.includes('spotyy.inviteTeammate'));
});

test('peers popup for a host: invite, remove, end room, ghost locked', () => {
  const md = peersPopup({
    ...base,
    peers: [{ username: 'priya', track: 'x', match: 'NONE', inMyRoom: false }, { username: 'aman', track: 'y', match: 'NONE', inMyRoom: true }],
    room: { hostName: 'me', remaining: '24:10', isHost: true, members: [{ username: 'me', isMe: true, isHost: true }, { username: 'aman', isMe: false, isHost: false }] },
  });
  assert.ok(md.includes(`command:spotyy.inviteTeammate?${encodeURIComponent('["priya"]')}`));
  assert.ok(!md.includes(`command:spotyy.inviteTeammate?${encodeURIComponent('["aman"]')}`));
  assert.ok(md.includes(`command:spotyy.kickTeammate?${encodeURIComponent('["aman"]')}`));
  assert.ok(md.includes('End room') && md.includes('**24:10** left'));
  assert.ok(md.includes('locked while in a room') && !md.includes('command:spotyy.toggleGhostMode'));
  assert.ok(!md.includes('startFocusRoomFor'));
});

test('network text is escaped so it cannot make links or formatting', () => {
  const evil = '[click](command:workbench.action.terminal.new) *x*';
  const md = peersPopup({ ...base, peers: [{ username: evil, track: evil, match: 'NONE', inMyRoom: false }] });
  assert.ok(!md.includes('](command:workbench'));
  assert.equal(esc('a_b'), 'a\\_b');
});

test('view goes right from VS Code 1.106 unless set to left', () => {
  assert.equal(viewOnLeft('right', '1.151.1'), false);
  assert.equal(viewOnLeft('right', '1.106.0'), false);
  assert.equal(viewOnLeft('right', '1.105.2'), true);
  assert.equal(viewOnLeft('right', '1.75.0'), true);
  assert.equal(viewOnLeft('left', '1.151.1'), true);
  assert.equal(viewOnLeft('right', 'weird'), true);
});
