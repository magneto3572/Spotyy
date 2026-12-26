/**
 * Port of Transliterator.kt (JetBrains plugin): transliterates lyrics between Urdu, Devanagari and
 * Roman Hindi entirely offline. It changes letters, never words. Line count and order never change,
 * so synced timestamps stay aligned. Keep in step with the Kotlin version (see the parity test).
 */
import { writeDevanagari, writeRoman } from './phonemes';
import { readDevanagari, readRoman, readUrdu, urduKey } from './readers';
import * as Lexicon from './lexicon';
import { fromDevanagari as indicFromDevanagari, Indic, INDIC, indicOf, isLetter as isIndicLetter, toDevanagari as indicToDevanagari } from './indic';

/** Persisted by name, so don't rename the values. Same names as the JetBrains enum. */
export type LyricsScript = 'ORIGINAL' | 'ROMAN' | 'DEVANAGARI' | 'BENGALI' | 'GURMUKHI' | 'GUJARATI' | 'ODIA' | 'TAMIL' | 'TELUGU' | 'KANNADA' | 'MALAYALAM';

export const SCRIPTS: { id: LyricsScript; label: string; shortLabel: string; indic?: Indic }[] = [
  { id: 'ORIGINAL', label: 'Original script', shortLabel: 'Original' },
  { id: 'ROMAN', label: 'Roman (English letters)', shortLabel: 'Roman' },
  { id: 'DEVANAGARI', label: 'Devanagari (हिन्दी)', shortLabel: 'Devanagari' },
  { id: 'BENGALI', label: 'Bengali (বাংলা)', shortLabel: 'Bengali', indic: INDIC.BENGALI },
  { id: 'GURMUKHI', label: 'Gurmukhi / Punjabi (ਗੁਰਮੁਖੀ)', shortLabel: 'Gurmukhi', indic: INDIC.GURMUKHI },
  { id: 'GUJARATI', label: 'Gujarati (ગુજરાતી)', shortLabel: 'Gujarati', indic: INDIC.GUJARATI },
  { id: 'ODIA', label: 'Odia (ଓଡ଼ିଆ)', shortLabel: 'Odia', indic: INDIC.ODIA },
  { id: 'TAMIL', label: 'Tamil (தமிழ்)', shortLabel: 'Tamil', indic: INDIC.TAMIL },
  { id: 'TELUGU', label: 'Telugu (తెలుగు)', shortLabel: 'Telugu', indic: INDIC.TELUGU },
  { id: 'KANNADA', label: 'Kannada (ಕನ್ನಡ)', shortLabel: 'Kannada', indic: INDIC.KANNADA },
  { id: 'MALAYALAM', label: 'Malayalam (മലയാളം)', shortLabel: 'Malayalam', indic: INDIC.MALAYALAM },
];

const indicOfTarget = (t: LyricsScript): Indic | undefined => SCRIPTS.find(s => s.id === t)?.indic;
/** Every Indian-script target (Devanagari included) is reached through Devanagari. */
const viaDevanagari = (t: LyricsScript): boolean => t === 'DEVANAGARI' || indicOfTarget(t) !== undefined;

export function scriptFromName(name: unknown): LyricsScript {
  return SCRIPTS.find(s => s.id === name)?.id ?? 'ORIGINAL';
}

type Kind = 'DEVANAGARI' | 'URDU' | 'LATIN' | 'INDIC' | 'OTHER';
interface Run { kind: Kind; text: string; indic: Indic | null }

let urduLexicon: Map<string, string> | undefined;
let beforeMain: Set<string> | undefined;
let romanLexicon: Map<string, string> | undefined;

const getUrduLexicon = (): Map<string, string> =>
  (urduLexicon ??= new Map([...Lexicon.URDU].map(([k, v]) => [urduKey(k), v])));
const getBeforeMain = (): Set<string> => (beforeMain ??= new Set(Lexicon.URDU_BEFORE_MAIN.map(urduKey)));
const getRomanLexicon = (): Map<string, string> =>
  (romanLexicon ??= Lexicon.romanToDevanagari(devanagariWordToRoman));

export function convert(lines: string[], target: LyricsScript): string[] {
  if (target === 'ORIGINAL') return lines;
  const romanHindiSong = viaDevanagari(target) && isRomanHindi(lines);
  return lines.map(l => convertLine(l, target, romanHindiSong));
}

/** True if Latin-script lyrics look like Roman Hindi/Urdu rather than English. */
export function isRomanHindi(lines: string[]): boolean {
  let hindi = 0;
  let english = 0;
  for (const line of lines) {
    for (const m of line.matchAll(/[A-Za-z']+/g)) {
      const word = m[0].toLowerCase();
      if (Lexicon.HINDI_MARKERS.has(word)) hindi++;
      else if (Lexicon.ENGLISH.has(word)) english++;
    }
  }
  return hindi >= 3 && hindi >= english;
}

const IZAFAT_ZER = 'ِ';

function convertLine(line: string, target: LyricsScript, romanHindiSong: boolean): string {
  const runs = split(line);
  if (!runs.some(r => r.kind === 'DEVANAGARI' || r.kind === 'URDU' || r.kind === 'INDIC' || (romanHindiSong && r.kind === 'LATIN'))) return line;

  let sb = '';
  let prevUrduWord: string | null = null;
  for (const run of runs) {
    switch (run.kind) {
      case 'DEVANAGARI':
        sb += target === 'ROMAN' ? devanagariWordToRoman(run.text) : fromDevanagari(run.text, target);
        prevUrduWord = null;
        break;
      case 'INDIC': {
        const from = run.indic!;
        if (indicOfTarget(target) === from) sb += run.text;
        else if (target === 'ROMAN') sb += devanagariWordToRoman(indicToDevanagari(run.text, from), from.keepsFinalVowel);
        else sb += fromDevanagari(indicToDevanagari(run.text, from), target, !from.keepsFinalVowel);
        prevUrduWord = null;
        break;
      }
      case 'URDU': {
        // A zer on the last letter is the izafat: تاجدارِ حرم → taajdaar-e haram
        const izafat = run.text.length > 1 && run.text[run.text.length - 1] === IZAFAT_ZER;
        const word = izafat ? run.text.slice(0, -1) : run.text;
        const deva = urduWordToDevanagari(word, prevUrduWord);
        sb += target === 'ROMAN' ? devanagariWordToRoman(deva) : fromDevanagari(deva, target);
        if (izafat) sb += target === 'ROMAN' ? '-e' : '-' + fromDevanagari('ए', target);
        prevUrduWord = urduKey(word);
        break;
      }
      case 'LATIN': {
        const lower = run.text.toLowerCase();
        const keepEnglish = Lexicon.ENGLISH.has(lower) && !Lexicon.HINDI_ALSO_ENGLISH.has(lower);
        sb += viaDevanagari(target) && romanHindiSong && !keepEnglish ? fromDevanagari(romanWordToDevanagari(run.text), target) : run.text;
        prevUrduWord = null;
        break;
      }
      default:
        sb += punctuation(run.text, target);
        // A clause break (comma, quote) means the next میں starts a clause: "main".
        if (/\S/.test(run.text)) prevUrduWord = null;
    }
  }
  // Capitalise like lyrics sites do, but only when the line starts with a word we wrote.
  const first = runs.find(r => r.kind !== 'OTHER')?.kind;
  return target === 'ROMAN' && (first === 'DEVANAGARI' || first === 'URDU' || first === 'INDIC') ? capitalizeFirstLetter(sb) : sb;
}

// ── Word converters ──────────────────────────────────────────────────────────────────────────

/** `keepVowels`: the source language says every written vowel (Tamil, Telugu…), so no Hindi schwa deletion. */
export function devanagariWordToRoman(word: string, keepVowels = false): string {
  const w = Lexicon.nfc(word);
  if (!keepVowels) {
    const hit = Lexicon.DEVANAGARI_TO_ROMAN.get(w);
    if (hit !== undefined) return hit;
  }
  return writeRoman(readDevanagari(w), keepVowels);
}

/** Devanagari text in `target`'s script (unchanged for Devanagari itself). */
function fromDevanagari(deva: string, target: LyricsScript, hindiSpelling = true): string {
  const indic = indicOfTarget(target);
  return indic ? indicFromDevanagari(deva, indic, hindiSpelling) : deva;
}

export function urduWordToDevanagari(word: string, prevWordKey: string | null = null): string {
  const key = urduKey(word);
  if (key === 'میں') return prevWordKey === null || getBeforeMain().has(prevWordKey) ? 'मैं' : 'में';
  const hit = getUrduLexicon().get(key);
  if (hit !== undefined) return hit;
  // Compound written without a space: بےچین → बे + चैन
  if (key.startsWith('بے') && key.length > 2) {
    const rest = getUrduLexicon().get(key.substring(2));
    if (rest !== undefined) return 'बे' + rest;
  }
  return Lexicon.nfc(writeDevanagari(readUrdu(word)));
}

export function romanWordToDevanagari(word: string): string {
  const lower = word.toLowerCase();
  return getRomanLexicon().get(lower) ?? Lexicon.nfc(writeDevanagari(readRoman(lower)));
}

// ── Helpers ──────────────────────────────────────────────────────────────────────────────────

const PUNCT_URDU = new Set(['،', '؛', '؟', '٪', '٫', '٬']);

function kindOf(c: string): Kind {
  const n = c.charCodeAt(0);
  if (n >= 0x0900 && n <= 0x097f && !(n >= 0x0964 && n <= 0x096f)) return 'DEVANAGARI'; // excluding danda and digits
  const arabic = (n >= 0x0600 && n <= 0x06ff) || (n >= 0x0750 && n <= 0x077f) ||
    (n >= 0xfb50 && n <= 0xfdff) || (n >= 0xfe70 && n <= 0xfeff);
  if (arabic && !PUNCT_URDU.has(c) && !(n >= 0x0660 && n <= 0x0669) && !(n >= 0x06f0 && n <= 0x06f9) && c !== '۔') return 'URDU';
  if (c === '‌' || c === '‍') return 'OTHER';
  if ((n >= 0x41 && n <= 0x5a) || (n >= 0x61 && n <= 0x7a)) return 'LATIN';
  const indic = indicOf(c);
  return indic && isIndicLetter(c, indic) ? 'INDIC' : 'OTHER';
}

/** Splits by UTF-16 code unit, like the Kotlin version, so both agree on every input. */
function split(line: string): Run[] {
  const runs: Run[] = [];
  let start = 0;
  while (start < line.length) {
    const kind = kindOf(line[start]);
    const indic = kind === 'INDIC' ? indicOf(line[start]) : null;
    let end = start + 1;
    while (end < line.length) {
      const k = kindOf(line[end]);
      // Keep apostrophes inside Latin words ("don't") and ZWNJ/ZWJ inside Urdu and Indian-script words.
      const glue = (kind === 'LATIN' && line[end] === "'" && end + 1 < line.length && kindOf(line[end + 1]) === 'LATIN') ||
        ((kind === 'URDU' || kind === 'INDIC') && (line[end] === '‌' || line[end] === '‍'));
      if ((k !== kind || (k === 'INDIC' && indicOf(line[end]) !== indic)) && !glue) break;
      end++;
    }
    runs.push({ kind, text: line.substring(start, end), indic });
    start = end;
  }
  return runs;
}

function punctuation(s: string, target: LyricsScript): string {
  let sb = '';
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    const n = s.charCodeAt(i);
    if (c === '،') sb += ',';
    else if (c === '؛') sb += ';';
    else if (c === '؟') sb += '?';
    else if (c === '۔') sb += usesDanda(target) ? '।' : '.';
    else if (c === '।' || c === '॥') sb += usesDanda(target) ? c : '.';
    else if (n >= 0x0660 && n <= 0x0669) sb += String.fromCharCode(0x30 + n - 0x0660);
    else if (n >= 0x06f0 && n <= 0x06f9) sb += String.fromCharCode(0x30 + n - 0x06f0);
    else if (n >= 0x0966 && n <= 0x096f) sb += target === 'ROMAN' ? String.fromCharCode(0x30 + n - 0x0966) : c;
    else {
      // digits of the other Indian scripts sit at the same place in every block
      const script = indicOf(c);
      const o = script ? n - script.base : -1;
      sb += target === 'ROMAN' && script && o >= 0x66 && o <= 0x6f ? String.fromCharCode(0x30 + o - 0x66) : c;
    }
  }
  return sb;
}

function usesDanda(target: LyricsScript): boolean {
  return target === 'DEVANAGARI' || indicOfTarget(target)?.usesDanda === true;
}

function capitalizeFirstLetter(s: string): string {
  for (let i = 0; i < s.length; i++) {
    if (/\p{L}/u.test(s[i])) {
      const up = s[i].toUpperCase();
      return s.substring(0, i) + (up.length === 1 ? up : s[i]) + s.substring(i + 1);
    }
  }
  return s;
}
