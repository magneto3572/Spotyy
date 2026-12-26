import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import { convert, LyricsScript } from '../lyrics/script/transliterator';

// Mirrors IndicScriptsTest.kt (the parity fixture covers the rest).
const conv = (line: string, target: LyricsScript): string => convert([line], target)[0];

test('hindi lyrics in every indian script', () => {
  assert.equal(conv('तुम ही हो', 'BENGALI'), 'তুম হী হো');
  assert.equal(conv('तुम ही हो', 'GURMUKHI'), 'ਤੁਮ ਹੀ ਹੋ');
  assert.equal(conv('तुम ही हो', 'TAMIL'), 'தும் ஹீ ஹோ');
  assert.equal(conv('तुम ही हो', 'MALAYALAM'), 'തും ഹീ ഹോ');
  assert.equal(conv('दिल', 'MALAYALAM'), 'ദിൽ');
  assert.equal(conv('دل', 'TAMIL'), 'தில்');
});

test('indian scripts in roman', () => {
  assert.equal(conv('ਪੱਕਾ ਯਾਰ', 'ROMAN'), 'Pakka yaar');
  assert.equal(conv('ప్రేమ నేను నిన్ను', 'ROMAN'), 'Prema nenu ninnu');
  assert.equal(conv('എന്റെ', 'ROMAN'), 'Ente');
  assert.equal(conv('তুমি ৩', 'ROMAN'), 'Tumi 3');
});

test('script spelling rules', () => {
  assert.equal(conv('रंग पक्का इश्क़', 'GURMUKHI'), 'ਰੰਗ ਪੱਕਾ ਇਸ਼ਕ');
  assert.equal(conv('पिया', 'BENGALI'), 'পিয়া');
  assert.equal(conv('पिया', 'ODIA'), 'ପିୟା');
  assert.equal(conv('गाना', 'TAMIL'), 'கானா');
});
