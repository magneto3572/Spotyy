/**
 * Port of Phonemes.kt (JetBrains plugin). Keep the two in step: the parity test
 * (src/test/translitParity.test.ts) checks both produce identical output.
 *
 * Script-neutral sound units. Every reader (Devanagari, Urdu, Roman) turns a word into these,
 * and every writer renders them, so the scripts only need to agree on this small vocabulary.
 * Consonant ids: k kh g gh ng ch chh j jh ny T Th D Dh N t th d dh n p ph b bh m y r l v sh Sh s h
 * plus q x Gh z f R Rh rh. Vowel ids: a aa i ii u uu e ai o au ri. `inherent` marks the implicit
 * "a" of a bare consonant (Devanagari) or a guessed short vowel (Urdu); Roman output may drop it.
 */
export type Ph =
  | { t: 'C'; id: string }
  | { t: 'V'; id: string; inherent: boolean }
  | { t: 'N' };

export const cons = (id: string): Ph => ({ t: 'C', id });
export const vow = (id: string, inherent = false): Ph => ({ t: 'V', id, inherent });
export const NASAL: Ph = { t: 'N' };

export const isCons = (p: Ph | undefined): p is { t: 'C'; id: string } => p?.t === 'C';
export const isVow = (p: Ph | undefined): p is { t: 'V'; id: string; inherent: boolean } => p?.t === 'V';
export const isNasal = (p: Ph | undefined): boolean => p?.t === 'N';

const VIRAMA = '्';
const ANUSVARA = 'ं';
const CHANDRABINDU = 'ँ';
const NUKTA = '़';

export const DEVA_CONS: Record<string, string> = {
  k: 'क', kh: 'ख', g: 'ग', gh: 'घ', ng: 'ङ',
  ch: 'च', chh: 'छ', j: 'ज', jh: 'झ', ny: 'ञ',
  T: 'ट', Th: 'ठ', D: 'ड', Dh: 'ढ', N: 'ण',
  t: 'त', th: 'थ', d: 'द', dh: 'ध', n: 'न',
  p: 'प', ph: 'फ', b: 'ब', bh: 'भ', m: 'म',
  y: 'य', r: 'र', l: 'ल', v: 'व',
  sh: 'श', Sh: 'ष', s: 'स', h: 'ह',
  q: 'क' + NUKTA, x: 'ख' + NUKTA, Gh: 'ग' + NUKTA, z: 'ज' + NUKTA, f: 'फ' + NUKTA,
  R: 'ड' + NUKTA, Rh: 'ढ' + NUKTA, rh: 'र' + VIRAMA + 'ह',
};
const DEVA_INDEPENDENT: Record<string, string> = {
  a: 'अ', aa: 'आ', i: 'इ', ii: 'ई', u: 'उ', uu: 'ऊ', e: 'ए', ai: 'ऐ', o: 'ओ', au: 'औ', ri: 'ऋ',
};
const DEVA_MATRA: Record<string, string> = {
  a: '', aa: 'ा', i: 'ि', ii: 'ी', u: 'ु', uu: 'ू', e: 'े', ai: 'ै', o: 'ो', au: 'ौ', ri: 'ृ',
};
/** Vowels with nothing above the headline take chandrabindu (हाँ, हूँ); the rest anusvara (मैं, नहीं). */
const CHANDRABINDU_VOWELS = new Set(['a', 'aa', 'u', 'uu']);

const get = (m: Record<string, string>, k: string): string | undefined =>
  Object.prototype.hasOwnProperty.call(m, k) ? m[k] : undefined;

/** Writes phonemes as Devanagari, following modern Hindi spelling. */
export function writeDevanagari(w: Ph[]): string {
  let sb = '';
  w.forEach((t, i) => {
    if (t.t === 'C') {
      sb += get(DEVA_CONS, t.id) ?? '';
      if (isCons(w[i + 1])) sb += VIRAMA;
    } else if (t.t === 'V') {
      sb += isCons(w[i - 1]) ? get(DEVA_MATRA, t.id) ?? '' : get(DEVA_INDEPENDENT, t.id) ?? '';
    } else {
      const next = w[i + 1];
      const prev = w[i - 1];
      const vowel = isVow(prev) ? prev.id : 'a';
      sb += isCons(next) || !CHANDRABINDU_VOWELS.has(vowel) ? ANUSVARA : CHANDRABINDU;
    }
  });
  return sb;
}

const ROMAN_CONS: Record<string, string> = {
  k: 'k', kh: 'kh', g: 'g', gh: 'gh', ng: 'n',
  ch: 'ch', chh: 'chh', j: 'j', jh: 'jh', ny: 'n',
  T: 't', Th: 'th', D: 'd', Dh: 'dh', N: 'n',
  t: 't', th: 'th', d: 'd', dh: 'dh', n: 'n',
  p: 'p', ph: 'ph', b: 'b', bh: 'bh', m: 'm',
  y: 'y', r: 'r', l: 'l', sh: 'sh', Sh: 'sh', s: 's', h: 'h',
  q: 'q', x: 'kh', Gh: 'gh', z: 'z', f: 'f', R: 'd', Rh: 'dh', rh: 'rh',
};
const LABIALS = new Set(['p', 'ph', 'b', 'bh', 'm']);

/** Writes phonemes as everyday Roman Hindi: "likhoon", "jaaye", "teri", "deewaana", "mein". */
/** `keepVowels`: say every inherent "a", for languages without Hindi's schwa deletion. */
export function writeRoman(w: Ph[], keepVowels = false): string {
  const deleted = keepVowels ? new Array<boolean>(w.length).fill(false) : schwaDeletions(w);
  let sb = '';
  for (let i = 0; i < w.length; i++) {
    const t = w[i];
    if (t.t === 'C') {
      if (t.id === 'v') {
        // "veena", "vishwaas" but "wo", "deewaana", "wafa"
        const nv = w[i + 1];
        sb += isVow(nv) && (nv.id === 'i' || nv.id === 'ii' || nv.id === 'e') ? 'v' : 'w';
      } else {
        sb += get(ROMAN_CONS, t.id) ?? '';
      }
    } else if (t.t === 'V') {
      if (deleted[i]) continue;
      let final = true;
      for (let k = i + 1; k < w.length; k++) if (!isNasal(w[k])) { final = false; break; }
      const nasal = isNasal(w[i + 1]);
      const prev = w[i - 1];
      const prevSpoken = isVow(prev) && !deleted[i - 1];
      // जाए → "jaaye", गए → "gaye": a glide between two vowels
      if (prevSpoken && (t.id === 'e' || t.id === 'ai')) sb += 'y';
      switch (t.id) {
        case 'aa': sb += final && !nasal && i > 0 ? 'a' : 'aa'; break;
        case 'ii': sb += final ? 'i' : 'ee'; break;
        // after another vowel ऊ is "u": जाऊँ → jaaun, लगाऊँ → lagaaun
        case 'uu': sb += (final && !nasal && i > 0) || prevSpoken ? 'u' : 'oo'; break;
        case 'e': sb += final && nasal ? 'ei' : 'e'; break;
        default: sb += t.id;
      }
    } else {
      const next = w[i + 1];
      sb += isCons(next) && LABIALS.has(next.id) ? 'm' : 'n';
    }
  }
  return sb;
}

/**
 * Hindi drops the inherent "a" in speech: कमल → kamal, देखना → dekhna. Scanning right to left:
 * drop it word-finally (unless it's the word's only vowel) and in a vowel-consonant _ consonant-vowel context.
 */
function schwaDeletions(w: Ph[]): boolean[] {
  const deleted = new Array<boolean>(w.length).fill(false);
  const vowels = w.filter(p => p.t === 'V').length;
  for (let p = w.length - 1; p >= 0; p--) {
    const t = w[p];
    if (t.t !== 'V') continue;
    if (!t.inherent || p === 0) continue;
    const next = w[p + 1];
    if (next === undefined) {
      if (vowels > 1) deleted[p] = true;
      continue;
    }
    const before = w[p - 2];
    const after = w[p + 2];
    if (isVow(before) && !deleted[p - 2] && isCons(next) && isVow(after) && !deleted[p + 2]) deleted[p] = true;
  }
  return deleted;
}
