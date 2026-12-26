import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { guideBody, guidePage } from '../guide';
import { SCRIPTS } from '../lyrics/script/transliterator';
import { MASCOT_CHARACTERS } from '../mascot';

test('guide lists every script, every character and the history limit', () => {
  const html = guideBody();
  for (const s of SCRIPTS.filter(s => s.id !== 'ORIGINAL')) assert.ok(html.includes(s.label), s.label);
  for (const c of MASCOT_CHARACTERS) assert.ok(html.includes(c.name), c.name);
  assert.ok(html.includes('last 50 songs'));
});

test('guide page runs no scripts', () => {
  const page = guidePage('vscode-resource:', 'abc');
  assert.ok(!/<script/i.test(page));
  assert.ok(page.includes("default-src 'none'"));
});
