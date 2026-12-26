import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, rmSync } from 'fs';
import { tmpdir } from 'os';
import { join } from 'path';
import { loadMascotImage, MASCOT_MOVEMENTS, MAX_IMAGE_BYTES, resolveMovement } from '../mascot';

test('custom mascot image: data URI for images, clear errors otherwise', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'mascot-'));
  try {
    writeFileSync(join(dir, 'cat.GIF'), Buffer.from('GIF89a'));
    writeFileSync(join(dir, 'notes.txt'), 'x');
    writeFileSync(join(dir, 'big.png'), Buffer.alloc(MAX_IMAGE_BYTES + 1));
    assert.equal(await loadMascotImage('  '), null);
    assert.deepEqual(await loadMascotImage(join(dir, 'cat.GIF')), { dataUri: 'data:image/gif;base64,R0lGODlh' });
    assert.deepEqual(await loadMascotImage(join(dir, 'missing.png')), { error: 'File not found' });
    assert.deepEqual(await loadMascotImage(join(dir, 'notes.txt')), { error: 'Use a PNG, GIF or JPG image' });
    assert.deepEqual(await loadMascotImage(join(dir, 'big.png')), { error: 'Image is larger than 8 MB' });
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('mascot character choice, with the old custom-image-only setting still honoured', async () => {
  const { resolveMascot } = await import('../mascot');
  assert.deepEqual(resolveMascot(undefined, ''), { character: 'bear', useImage: false });
  assert.deepEqual(resolveMascot(undefined, '/x/cat.gif'), { character: 'bear', useImage: true });
  assert.deepEqual(resolveMascot('panda', '/x/cat.gif'), { character: 'panda', useImage: false });
  assert.deepEqual(resolveMascot('custom', '/x/cat.gif'), { character: 'bear', useImage: true });
  assert.deepEqual(resolveMascot('custom', ''), { character: 'bear', useImage: false });
  assert.deepEqual(resolveMascot('bop', ''), { character: 'bear', useImage: false });
  assert.deepEqual(resolveMascot('dragon', ''), { character: 'bear', useImage: false });
});

test('mascot size stays between 50% and 200%, same presets as JetBrains', async () => {
  const { clampSize, SIZE_PRESETS, DEFAULT_SIZE } = await import('../mascot');
  assert.equal(clampSize(10), 50);
  assert.equal(clampSize(999), 200);
  assert.equal(clampSize(130.4), 130);
  assert.equal(clampSize('big'), DEFAULT_SIZE);
  assert.equal(clampSize(Number.NaN), DEFAULT_SIZE);
  assert.deepEqual(SIZE_PRESETS.map(p => p.percent), [75, 100, 140]);
});

test('mascot movement: roaming by default, fixed when chosen', () => {
  assert.equal(resolveMovement(undefined), 'roaming');
  assert.equal(resolveMovement('fixed'), 'fixed');
  assert.equal(resolveMovement('nonsense'), 'roaming');
  assert.deepEqual([...MASCOT_MOVEMENTS], ['roaming', 'fixed']);
});
