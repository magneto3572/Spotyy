/** Port of Lexicon.kt. The word lists themselves are generated from Lexicon.kt (lexiconData.ts). */
import * as data from './lexiconData';

export const nfc = (s: string): string => s.normalize('NFC');

/** "a=b, c=d" lines → map; later duplicates win (like Kotlin's associate). Values are NFC. */
function table(src: string): Map<string, string> {
  const m = new Map<string, string>();
  for (const line of src.split(/\r\n|\r|\n/)) {
    for (const raw of line.split(',')) {
      const e = raw.trim();
      const eq = e.indexOf('=');
      if (eq < 0) continue;
      m.set(e.slice(0, eq).trim(), nfc(e.slice(eq + 1).trim()));
    }
  }
  return m;
}

/** Common lyric words, Urdu spelling (no diacritics) → Devanagari. */
export const URDU: Map<string, string> = table(data.URDU_SRC);
/** Words before میں that mean it's "main" (I) rather than "mein" (in). */
export const URDU_BEFORE_MAIN: string[] = data.URDU_BEFORE_MAIN;
const ROMAN_MANUAL: Map<string, string> = table(data.ROMAN_MANUAL_SRC);
/** Devanagari words whose casual Roman spelling isn't what the rules produce. */
export const DEVANAGARI_TO_ROMAN: Map<string, string> = new Map(
  [...table(data.DEVANAGARI_TO_ROMAN_SRC)].map(([k, v]) => [nfc(k), v]));

/** Roman → Devanagari lookup: the manual list plus every Devanagari word above as RomanWriter spells it. */
export function romanToDevanagari(romanOf: (deva: string) => string): Map<string, string> {
  const m = new Map(ROMAN_MANUAL);
  for (const deva of URDU.values()) {
    const k = romanOf(deva);
    if (!m.has(k)) m.set(k, deva);
  }
  return m;
}

export const HINDI_MARKERS = new Set(data.HINDI_MARKERS);
export const ENGLISH = new Set(data.ENGLISH);
export const HINDI_ALSO_ENGLISH = new Set(data.HINDI_ALSO_ENGLISH);
