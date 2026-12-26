import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { readFileSync } from 'fs';
import { join } from 'path';
import { convert, LyricsScript } from '../lyrics/script/transliterator';

// Same fixture the JetBrains plugin's TransliterationParityTest checks, so both editors show
// identical lyrics. Regenerate it from Kotlin (see that test) after changing the Kotlin engine.
const fixture = JSON.parse(readFileSync(join(__dirname, '../../src/test/fixtures/translit-parity.json'), 'utf8')) as {
  cases: { name: string; target: LyricsScript; lines: string[]; out: string[] }[];
};

test('TypeScript transliterator matches the Kotlin output on every fixture line', () => {
  let lines = 0;
  const failures: string[] = [];
  for (const c of fixture.cases) {
    const got = convert(c.lines, c.target);
    c.out.forEach((want, i) => {
      if (got[i] !== want) failures.push(`${c.name} → ${c.target}\n  in:   ${JSON.stringify(c.lines[i])}\n  want: ${JSON.stringify(want)}\n  got:  ${JSON.stringify(got[i])}`);
    });
    assert.equal(got.length, c.lines.length);
    lines += c.lines.length;
  }
  assert.ok(lines > 1000, `fixture unexpectedly small: ${lines}`);
  assert.deepEqual(failures.slice(0, 15), [], `${failures.length} mismatches`);
});

test('original script returns the lines untouched', () => {
  const lines = ['میں دل لکھوں', 'तू दिल थामे', 'hello'];
  assert.equal(convert(lines, 'ORIGINAL'), lines);
});
