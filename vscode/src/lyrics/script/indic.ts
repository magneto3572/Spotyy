/**
 * Port of IndicScripts.kt (JetBrains plugin): the other Indian (Brahmic) scripts. Unicode lays them all
 * out like Devanagari, so most letters convert by a fixed offset from the Devanagari block; `mask` says
 * which offsets mean the same letter in each script. Keep in step with the Kotlin version (parity test).
 */

export interface Indic {
  id: 'BENGALI' | 'GURMUKHI' | 'GUJARATI' | 'ODIA' | 'TAMIL' | 'TELUGU' | 'KANNADA' | 'MALAYALAM';
  base: number;
  /** Bit per offset 0x00..0x63: '1' = same letter as Devanagari at that offset. */
  mask: string;
  /** The inherent vowel is said at the end of a word (Telugu ప్రేమ → "prema"), so Roman keeps it. */
  keepsFinalVowel: boolean;
  /** Uses the danda (।) as its full stop; the others use ".". */
  usesDanda: boolean;
  /** A silent final consonant needs a virama: Hindi तुम → Tamil தும். */
  writesFinalVirama: boolean;
}

const mk = (id: Indic['id'], base: number, mask: string, keepsFinalVowel: boolean, usesDanda: boolean, writesFinalVirama: boolean): Indic =>
  ({ id, base, mask, keepsFinalVowel, usesDanda, writesFinalVirama });

export const INDIC = {
  BENGALI: mk('BENGALI', 0x0980, '0111011111111001100111111111111111111111101111111010001111001111111110011001110000000000000001011111', false, true, false),
  GURMUKHI: mk('GURMUKHI', 0x0a00, '0011011111100001100111111111111111111111101111111011011011001011111000011001110000000000011100100000', false, true, false),
  GUJARATI: mk('GUJARATI', 0x0a80, '0111011111111101110111111111111111111111101111111011011111001111111111011101110010000000000000001111', false, false, false),
  ODIA: mk('ODIA', 0x0b00, '0111011111111001100111111111111111111111101111111011011111001111111110011001110000000000000001011111', true, true, false),
  TAMIL: mk('TAMIL', 0x0b80, '0001011111100011101111000110101100011000111000111111111111000011111000111011110010000000000000000000', true, false, true),
  TELUGU: mk('TELUGU', 0x0c00, '0111011111111011101111111111111111111111101111111111111111000111111110111011110000000000000000001111', true, false, true),
  KANNADA: mk('KANNADA', 0x0c80, '0111011111111011101111111111111111111111101111111111011111001111111110111011110000000000000000101111', true, false, true),
  MALAYALAM: mk('MALAYALAM', 0x0d00, '0111011111111011101111111111111111111111111111111111111111000111111110111011110000000000000000001111', true, false, true),
} as const;

const ALL: Indic[] = Object.values(INDIC);

function same(s: Indic, offset: number): boolean {
  return offset >= 0 && offset < 0x64 && s.mask[offset] === '1';
}

export function indicOf(c: string): Indic | null {
  const n = c.charCodeAt(0);
  return ALL.find(s => n >= s.base && n < s.base + 0x80) ?? null;
}

const DEVA = 0x0900;
const VIRAMA = '्';
const ch = (n: number): string => String.fromCharCode(n);

const EXTRA_LETTERS: Partial<Record<Indic['id'], Set<number>>> = {
  GURMUKHI: new Set([0x70, 0x71, 0x72, 0x73, 0x75]),
  BENGALI: new Set([0x70, 0x71]),
  ODIA: new Set([0x71]),
  MALAYALAM: new Set([0x7a, 0x7b, 0x7c, 0x7d, 0x7e, 0x7f]),
};

/** True for a letter or sign of `script` that belongs inside a word (not a digit or symbol). */
export function isLetter(c: string, script: Indic): boolean {
  const o = c.charCodeAt(0) - script.base;
  return (o >= 0x01 && o < 0x64) || (EXTRA_LETTERS[script.id]?.has(o) ?? false);
}

// ── Devanagari → other script ────────────────────────────────────────────────────────────────

const SUBSTITUTE = new Map<string, string>([
  ['ँ', 'ं'], ['ऍ', 'ए'], ['ऎ', 'ए'], ['ऑ', 'ओ'], ['ऒ', 'ओ'], ['ॅ', 'े'], ['ॆ', 'े'], ['ॉ', 'ो'], ['ॊ', 'ो'],
  ['ऩ', 'न'], ['ऱ', 'र'], ['ऴ', 'ळ'], ['ळ', 'ल'], ['व', 'ब'], ['ष', 'श'],
  ['ऋ', 'रि'], ['ृ', '्रि'], ['ॠ', 'री'], ['ॄ', '्री'], ['ऌ', 'लि'], ['ॢ', '्लि'], ['ॡ', 'ली'], ['ॣ', '्ली'],
  ['ॐ', 'ओम्'], ['ऽ', ''], ['़', ''],
  ['ख', 'क'], ['ग', 'क'], ['घ', 'क'], ['छ', 'च'], ['झ', 'ज'], ['ठ', 'ट'], ['ड', 'ट'], ['ढ', 'ट'],
  ['थ', 'त'], ['द', 'त'], ['ध', 'त'], ['फ', 'प'], ['ब', 'प'], ['भ', 'प'], ['ं', 'ऩ्'],
]);

const OWN_LETTER: Partial<Record<Indic['id'], Map<string, string>>> = {
  ODIA: new Map([['व', '\u0B71']]),
};

const isDevaConsonant = (c: string | undefined): boolean => c !== undefined && c >= 'क' && c <= 'ह';

/** Rewrites a Devanagari word in `to`. `hindiSpelling`: a final consonant is silent (तुम = "tum"). */
export function fromDevanagari(word: string, to: Indic, hindiSpelling = true): string {
  let w = word.normalize('NFD');
  if (to.id === 'GURMUKHI') w = w.split('ड़').join('\u0A5C').split('ढ़').join('\u0A5C');
  if (hindiSpelling && to.writesFinalVirama) {
    let end = w.length;
    while (end > 0 && w[end - 1] === '़') end--;
    const core = w.substring(0, end);
    let syllables = 0;
    for (let i = 0; i < w.length; i++) if (isDevaConsonant(w[i]) || (w[i] >= 'अ' && w[i] <= 'औ')) syllables++;
    if (core.length > 0 && isDevaConsonant(core[core.length - 1]) && syllables >= 2) w += VIRAMA;
  }
  let sb = '';
  for (let i = 0; i < w.length; i++) sb = append(sb, w[i], to, 0);
  let out: string;
  switch (to.id) {
    case 'GURMUKHI': out = gurmukhiSpelling(sb); break;
    case 'BENGALI': out = yaSound(sb, '\u09AF', '\u09AF\u09BC', '\u09CD'); break;
    case 'ODIA': out = yaSound(sb, '\u0B2F', '\u0B5F', '\u0B4D'); break;
    case 'MALAYALAM': out = malayalamChillu(sb); break;
    case 'TAMIL': out = tamilNa(sb); break;
    default: out = sb;
  }
  return out.normalize('NFC');
}

function append(sb: string, c: string, to: Indic, depth: number): string {
  const o = c.charCodeAt(0) - DEVA;
  if (o < 0 || o >= 0x80) return sb + c;
  const own = OWN_LETTER[to.id]?.get(c);
  if (own !== undefined) return sb + own;
  if (same(to, o)) return sb + ch(to.base + o);
  const sub = SUBSTITUTE.get(c);
  if (sub !== undefined && depth < 3) for (let i = 0; i < sub.length; i++) sb = append(sb, sub[i], to, depth + 1);
  return sb;
}

function yaSound(s: string, ya: string, y: string, virama: string): string {
  let sb = '';
  for (let i = 0; i < s.length; i++) sb += s[i] === ya && s[i - 1] !== virama ? y : s[i];
  return sb;
}

const isGurmukhiConsonant = (c: string | undefined): boolean =>
  c !== undefined && ((c >= '\u0A15' && c <= '\u0A39') || (c >= '\u0A59' && c <= '\u0A5E'));
const GURMUKHI_NUKTA_OK = new Set(['\u0A38', '\u0A16', '\u0A17', '\u0A1C', '\u0A2B', '\u0A32']);

function gurmukhiSpelling(s: string): string {
  let sb = '';
  let i = 0;
  while (i < s.length) {
    const c = s[i];
    const p = sb.length > 0 ? sb[sb.length - 1] : undefined;
    if (c === '\u0A02') {
      sb += p !== undefined && (isGurmukhiConsonant(p) || p === '\u0A3F' || p === '\u0A41' || p === '\u0A42') ? '\u0A70' : c;
    } else if (c === '\u0A3C') {
      if (p !== undefined && GURMUKHI_NUKTA_OK.has(p)) sb += c;
    } else if (c === '\u0A4D') {
      const next = s[i + 1];
      if (next !== undefined && next === p && isGurmukhiConsonant(next)) {
        sb = sb.substring(0, sb.length - 1) + '\u0A71' + p;
        i++;
      } else if (next === '\u0A30' || next === '\u0A39' || next === '\u0A35') {
        sb += c;
      }
    } else {
      sb += c;
    }
    i++;
  }
  return sb;
}

function tamilNa(s: string): string {
  let sb = '';
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    const keep = c !== 'ந' || i === 0 || (s[i + 1] === '்' && s[i + 2] === 'த');
    sb += keep ? c : 'ன';
  }
  return sb;
}

const CHILLU = new Map([['ണ', 'ൺ'], ['ന', 'ൻ'], ['ര', 'ർ'], ['ല', 'ൽ'], ['ള', 'ൾ'], ['ക', 'ൿ'], ['മ', 'ം']]);

function malayalamChillu(s: string): string {
  if (s.length < 2 || s[s.length - 1] !== '്') return s;
  const chillu = CHILLU.get(s[s.length - 2]);
  return chillu === undefined ? s : s.substring(0, s.length - 2) + chillu;
}

// ── Other script → Devanagari ────────────────────────────────────────────────────────────────

const TO_DEVANAGARI: Partial<Record<Indic['id'], Map<number, string>>> = {
  GURMUKHI: new Map([[0x01, 'ँ'], [0x70, 'ं'], [0x5c, 'ड़'], [0x75, '्य']]),
  BENGALI: new Map([[0x4e, 'त्'], [0x70, 'र'], [0x71, 'व'], [0x5c, 'ड़']]),
  ODIA: new Map([[0x71, 'व'], [0x5f, 'य'], [0x5c, 'ड़']]),
  TAMIL: new Map([[0x02, 'ं']]),
  TELUGU: new Map([[0x00, 'ँ'], [0x04, 'ं'], [0x3c, ''], [0x58, 'च'], [0x59, 'ज'], [0x5a, 'र'], [0x5d, 'न्']]),
  KANNADA: new Map([[0x00, 'ँ'], [0x5d, 'न्']]),
  MALAYALAM: new Map([
    [0x00, 'ं'], [0x3a, 'ट'], [0x3b, '्'], [0x3c, '्'], [0x4e, 'र्'], [0x54, 'म्'], [0x55, 'य्'], [0x56, 'ऴ्'],
    [0x7a, 'ण्'], [0x7b, 'न्'], [0x7c, 'र्'], [0x7d, 'ल्'], [0x7e, 'ळ्'], [0x7f, 'क्'],
  ]),
};

const CARRIED = new Map([[0x3f, 'इ'], [0x40, 'ई'], [0x41, 'उ'], [0x42, 'ऊ'], [0x47, 'ए'], [0x48, 'ऐ'], [0x4b, 'ओ'], [0x4c, 'औ']]);

/** Rewrites a word in `from` as Devanagari, so the Devanagari reader can spell it in Roman. */
export function toDevanagari(word: string, from: Indic): string {
  let w = word.normalize('NFC');
  if (from.id === 'MALAYALAM') w = w.split('ന്റ').join('ന്ട').split('റ്റ').join('ട്ട');
  const own = TO_DEVANAGARI[from.id];
  let sb = '';
  let i = 0;
  while (i < w.length) {
    const c = w[i];
    const o = c.charCodeAt(0) - from.base;
    if (c === '\u200C' || c === '\u200D') {
      // dropped
    } else if (o < 0 || o >= 0x80) {
      sb += c;
    } else if (from.id === 'GURMUKHI' && o === 0x71) {
      const next = w[i + 1];
      const n = next !== undefined ? next.charCodeAt(0) - from.base : -1;
      if (n >= 0x15 && n <= 0x39 && same(from, n)) sb += ch(DEVA + n) + VIRAMA;
    } else if (from.id === 'GURMUKHI' && (o === 0x72 || o === 0x73)) {
      const next = w[i + 1];
      const carried = next !== undefined ? CARRIED.get(next.charCodeAt(0) - from.base) : undefined;
      if (carried !== undefined) { sb += carried; i++; } else sb += o === 0x72 ? 'इ' : 'उ';
    } else if (own?.has(o)) {
      sb += own.get(o)!;
    } else if (same(from, o)) {
      sb += ch(DEVA + o);
    } else {
      sb += c;
    }
    i++;
  }
  return sb;
}
