/** Port of Readers.kt (JetBrains plugin). Keep the two in step; see the parity test. */
import { cons, isCons, isVow, NASAL, Ph, vow } from './phonemes';

const has = <V>(m: Map<string, V>, k: string | undefined): k is string => k !== undefined && m.has(k);

// ── Devanagari ────────────────────────────────────────────────────────────────────────────────

const D_NUKTA = '़';
const D_VIRAMA = '्';

const D_CONS = new Map<string, string>([
  ['क', 'k'], ['ख', 'kh'], ['ग', 'g'], ['घ', 'gh'], ['ङ', 'ng'],
  ['च', 'ch'], ['छ', 'chh'], ['ज', 'j'], ['झ', 'jh'], ['ञ', 'ny'],
  ['ट', 'T'], ['ठ', 'Th'], ['ड', 'D'], ['ढ', 'Dh'], ['ण', 'N'],
  ['त', 't'], ['थ', 'th'], ['द', 'd'], ['ध', 'dh'], ['न', 'n'], ['ऩ', 'n'],
  ['प', 'p'], ['फ', 'ph'], ['ब', 'b'], ['भ', 'bh'], ['म', 'm'],
  ['य', 'y'], ['र', 'r'], ['ऱ', 'r'], ['ल', 'l'], ['ळ', 'l'], ['ऴ', 'l'], ['व', 'v'],
  ['श', 'sh'], ['ष', 'Sh'], ['स', 's'], ['ह', 'h'],
  ['क़', 'q'], ['ख़', 'x'], ['ग़', 'Gh'], ['ज़', 'z'],
  ['ड़', 'R'], ['ढ़', 'Rh'], ['फ़', 'f'], ['य़', 'y'],
]);
const D_WITH_NUKTA = new Map<string, string>([
  ['k', 'q'], ['kh', 'x'], ['g', 'Gh'], ['j', 'z'], ['D', 'R'], ['Dh', 'Rh'], ['ph', 'f'],
]);
const D_INDEPENDENT = new Map<string, string>([
  ['अ', 'a'], ['आ', 'aa'], ['इ', 'i'], ['ई', 'ii'], ['उ', 'u'], ['ऊ', 'uu'], ['ऋ', 'ri'],
  ['ए', 'e'], ['ऐ', 'ai'], ['ओ', 'o'], ['औ', 'au'], ['ऍ', 'e'], ['ऑ', 'o'], ['ऎ', 'e'], ['ऒ', 'o'],
]);
const D_MATRA = new Map<string, string>([
  ['ा', 'aa'], ['ि', 'i'], ['ी', 'ii'], ['ु', 'u'], ['ू', 'uu'], ['ृ', 'ri'],
  ['े', 'e'], ['ै', 'ai'], ['ो', 'o'], ['ौ', 'au'], ['ॅ', 'e'], ['ॉ', 'o'], ['ॆ', 'e'], ['ॊ', 'o'],
]);

/** Devanagari is phonemic, so this reader is exact (apart from where Hindi drops the inherent "a"). */
export function readDevanagari(word: string): Ph[] {
  const out: Ph[] = [];
  let i = 0;
  while (i < word.length) {
    const c = word[i];
    const cid = D_CONS.get(c);
    if (cid !== undefined) {
      let id = cid;
      i++;
      if (i < word.length && word[i] === D_NUKTA) { id = D_WITH_NUKTA.get(id) ?? id; i++; }
      out.push(cons(id));
      const m = word[i];
      if (has(D_MATRA, m)) { out.push(vow(D_MATRA.get(m)!)); i++; }
      else if (m === D_VIRAMA) i++;
      else out.push(vow('a', true));
      continue;
    }
    if (D_INDEPENDENT.has(c)) out.push(vow(D_INDEPENDENT.get(c)!));
    else if (c === 'ं' || c === 'ँ') out.push(NASAL);
    else if (c === 'ः') out.push(cons('h'));
    // anything else (ZWJ/ZWNJ, avagraha, stray marks) is ignored
    i++;
  }
  return out;
}

// ── Urdu ──────────────────────────────────────────────────────────────────────────────────────

const ZABAR = 'َ';
const ZER = 'ِ';
const PESH = 'ُ';
const SHADDA = 'ّ';
const SUKUN = 'ْ';
const KHARI_ZABAR = 'ٰ';
const TANWEEN = 'ً';

const U_CONS = new Map<string, string>([
  ['ب', 'b'], ['پ', 'p'], ['ت', 't'], ['ٹ', 'T'], ['ث', 's'], ['ج', 'j'], ['چ', 'ch'],
  ['ح', 'h'], ['خ', 'x'], ['د', 'd'], ['ڈ', 'D'], ['ذ', 'z'], ['ر', 'r'], ['ڑ', 'R'],
  ['ز', 'z'], ['ژ', 'z'], ['س', 's'], ['ش', 'sh'], ['ص', 's'], ['ض', 'z'], ['ط', 't'],
  ['ظ', 'z'], ['غ', 'Gh'], ['ف', 'f'], ['ق', 'q'], ['ک', 'k'], ['گ', 'g'], ['ل', 'l'],
  ['م', 'm'], ['ن', 'n'], ['ݨ', 'N'], ['ڻ', 'N'], ['ݙ', 'D'], ['ٻ', 'b'], ['ڄ', 'j'], ['ڳ', 'g'],
]);
const ASPIRATED = new Map<string, string>([
  ['b', 'bh'], ['p', 'ph'], ['t', 'th'], ['T', 'Th'], ['j', 'jh'], ['ch', 'chh'],
  ['d', 'dh'], ['D', 'Dh'], ['k', 'kh'], ['g', 'gh'], ['R', 'Rh'], ['r', 'rh'],
]);
const GLIDE_NEXT = new Set(['ا', 'و', 'ی', 'ے']);
/** ن before these is a nasal (رنگ → rang), not a full "n" with a vowel after it. */
const U_NASAL_BEFORE = new Set([
  'k', 'kh', 'g', 'gh', 'ch', 'chh', 'j', 'jh', 't', 'th', 'T', 'Th', 'd', 'dh', 'D', 'Dh',
  's', 'sh', 'z', 'f', 'q', 'x', 'Gh', 'p', 'ph', 'b', 'bh',
]);
const SHORT_MARKS = new Set([ZABAR, ZER, PESH]);

/** Arabic-script variants → Urdu letters; drops tatweel and zero-width joiners. */
export function normalizeUrdu(s: string): string {
  let sb = '';
  for (const c of s) {
    switch (c) {
      case 'ي': case 'ى': sb += 'ی'; break;
      case 'ك': sb += 'ک'; break;
      case 'ه': case 'ۀ': case 'ة': sb += 'ہ'; break;
      case 'ـ': case '‌': case '‍': case '‎': case '‏': break;
      default: sb += c;
    }
  }
  return sb;
}

export function isUrduMark(c: string): boolean {
  const n = c.charCodeAt(0);
  return (n >= 0x064B && n <= 0x065F) || n === 0x0670 || (n >= 0x06D6 && n <= 0x06ED);
}

/** Lexicon key: normalized letters, no diacritics. */
export function urduKey(word: string): string {
  let s = '';
  for (const c of normalizeUrdu(word)) if (!isUrduMark(c)) s += c;
  return s;
}

/**
 * Reads Urdu. Urdu usually omits short vowels, so this is a best guess: diacritics are honoured when
 * present, otherwise a short "a" is assumed between consonants. Common words come from the lexicon first.
 */
export function readUrdu(raw: string): Ph[] {
  // Group each base letter with the diacritics that follow it.
  const letters: { c: string; marks: string[] }[] = [];
  for (const c of normalizeUrdu(raw)) {
    if (isUrduMark(c)) {
      if (letters.length > 0) letters[letters.length - 1].marks.push(c);
    } else letters.push({ c, marks: [] });
  }

  const out: Ph[] = [];
  const noVowel = new Set<number>();
  let carrier = false; // a word-initial alif/ain waiting to carry the vowel letter after it

  const lastIs = (id: string): boolean => {
    const l = out[out.length - 1];
    return isVow(l) && l.id === id && !l.inherent;
  };
  const replaceLast = (p: Ph): void => { out[out.length - 1] = p; };

  letters.forEach((l, li) => {
    const c = l.c;
    // shadda before vowel marks (stable sort, like Kotlin's sortedBy)
    const marks = [...l.marks].sort((a, b) => (a === SHADDA ? 0 : 1) - (b === SHADDA ? 0 : 1));
    const next = letters[li + 1]?.c;
    const isLast = li === letters.length - 1;
    const prev = out[out.length - 1];
    const noShortMark = !marks.some(m => SHORT_MARKS.has(m));

    if (c === 'ا' || c === 'ع') {
      if (out.length === 0 && !carrier) {
        if (next === 'و' || next === 'ی' || next === 'ے' || (c === 'ع' && next === 'ا')) carrier = true;
        else if (noShortMark) out.push(vow('a'));
      } else if (c === 'ع') {
        // medial ain is silent in Hindustani
      } else if (lastIs('a')) replaceLast(vow('aa'));
      else out.push(vow('aa'));
    } else if (c === 'آ') {
      out.push(vow('aa'));
    } else if (c === 'ن' && out.length > 0 && next !== undefined && has(U_CONS, next) &&
               U_NASAL_BEFORE.has(U_CONS.get(next)!) && noShortMark) {
      out.push(NASAL);
    } else if (U_CONS.has(c)) {
      out.push(cons(U_CONS.get(c)!));
    } else if (c === 'ھ') {
      const asp = isCons(prev) ? ASPIRATED.get(prev.id) : undefined;
      if (asp !== undefined) replaceLast(cons(asp)); else out.push(cons('h'));
    } else if (c === 'ہ') {
      // Word-final ہ after a consonant is Hindi "ā": سفینہ → सफ़ीना, لمحہ → लम्हा
      out.push(out.length > 0 && isLast && isCons(prev) ? vow('aa') : cons('h'));
    } else if (c === 'و') {
      if (carrier) { out.push(vow('o')); carrier = false; }
      else if (out.length === 0) out.push(cons('v'));
      else if (lastIs('u')) replaceLast(vow('uu'));
      else if (lastIs('a')) replaceLast(vow('au'));
      else if (next !== undefined && GLIDE_NEXT.has(next)) out.push(cons('v'));
      // final و after a consonant is usually "ū" (جادو → jaadu); short "o" words come from the lexicon
      else if (isLast && isCons(prev)) out.push(vow('uu'));
      else out.push(vow('o'));
    } else if (c === 'ؤ') {
      out.push(vow('o'));
    } else if (c === 'ی') {
      if (carrier) { out.push(vow(isLast ? 'ii' : 'ai')); carrier = false; }
      else if (out.length === 0) out.push(cons('y'));
      else if (lastIs('i')) replaceLast(vow('ii'));
      else if (lastIs('a')) replaceLast(vow('ai'));
      // ـیں at the end is the plural/verb "-ein": جائیں → jaayein
      else if (next === 'ں' && li + 1 === letters.length - 1) out.push(vow('e'));
      else if (next !== undefined && GLIDE_NEXT.has(next)) out.push(cons('y'));
      else if (isCons(prev)) out.push(vow(isLast ? 'ii' : 'e'));
      else out.push(isLast ? vow('ii') : cons('y'));
    } else if (c === 'ے') {
      if (carrier) { out.push(vow('e')); carrier = false; }
      else if (lastIs('a')) replaceLast(vow('ai'));
      else out.push(vow('e'));
    } else if (c === 'ئ') {
      if (isCons(prev)) out.push(vow('a'));
    } else if (c === 'ں') {
      out.push(NASAL);
    }
    // ء and anything unknown: silent

    for (const m of marks) {
      switch (m) {
        case ZABAR: out.push(vow('a')); break;
        case ZER: out.push(vow('i')); break;
        case PESH: out.push(vow('u')); break;
        case KHARI_ZABAR: out.push(vow('aa')); break;
        case SHADDA: { const l2 = out[out.length - 1]; if (isCons(l2)) out.push(cons(l2.id)); break; }
        case SUKUN: noVowel.add(out.length - 1); break;
        case TANWEEN: out.push(vow('a')); out.push(cons('n')); break;
      }
    }
  });

  // Unwritten short vowels: assume "a" after a consonant that has no vowel, except before a y-glide.
  const res: Ph[] = [];
  out.forEach((t, i) => {
    res.push(t);
    if (isCons(t) && !noVowel.has(i)) {
      const nx = out[i + 1];
      if (!isVow(nx) && !(isCons(nx) && nx.id === 'y')) res.push(vow('a', true));
    }
  });
  return res;
}

// ── Roman ─────────────────────────────────────────────────────────────────────────────────────

const R_CONSONANTS: [string, string][] = [
  ['chh', 'chh'], ['kh', 'kh'], ['gh', 'gh'], ['ch', 'ch'], ['jh', 'jh'], ['th', 'th'],
  ['dh', 'dh'], ['ph', 'ph'], ['bh', 'bh'], ['sh', 'sh'],
  ['k', 'k'], ['g', 'g'], ['j', 'j'], ['t', 't'], ['d', 'd'], ['n', 'n'], ['p', 'p'], ['f', 'f'],
  ['b', 'b'], ['m', 'm'], ['y', 'y'], ['r', 'r'], ['l', 'l'], ['v', 'v'], ['w', 'v'], ['s', 's'],
  ['h', 'h'], ['q', 'q'], ['z', 'z'], ['c', 'k'], ['x', 'x'],
];
const R_VOWELS: [string, string][] = [
  ['aa', 'aa'], ['ai', 'ai'], ['au', 'au'], ['ee', 'ii'], ['ei', 'e'], ['ii', 'ii'], ['oo', 'uu'],
  ['ou', 'au'], ['a', 'a'], ['i', 'i'], ['u', 'u'], ['e', 'e'], ['o', 'o'],
];
/** n/m before these consonants is written as anusvara: rang → रंग, zindagi → ज़िंदगी. */
const R_NASAL_BEFORE = new Set([
  'k', 'kh', 'g', 'gh', 'ch', 'chh', 'j', 'jh', 't', 'th', 'd', 'dh', 's', 'sh', 'z', 'f', 'q',
  'p', 'ph', 'b', 'bh',
]);
const LABIAL_STOPS = new Set(['p', 'ph', 'b', 'bh']);
/** Word-final "n" after these vowels is nasalisation: mein → में, likhoon → लिखूँ, logon → लोगों. */
const NASAL_FINAL_AFTER = new Set(['e', 'uu', 'o']);
/** Clusters before these keep a virama (प्यार, तन्हा, विश्वास); others are schwa-deleted (तुझको). */
const GLIDES = new Set(['y', 'r', 'v', 'h']);

const matchAt = (w: string, i: number, table: [string, string][]): [string, string] | undefined =>
  table.find(([k]) => w.startsWith(k, i));

/** Reads everyday Roman Hindi ("tera dil", "jaayenge") for conversion to Devanagari. */
export function readRoman(word: string): Ph[] {
  const w = word.toLowerCase();
  const out: Ph[] = [];
  let i = 0;
  while (i < w.length) {
    const v = matchAt(w, i, R_VOWELS);
    if (v !== undefined) {
      i += v[0].length;
      const afterCons = isCons(out[out.length - 1]);
      const final = i >= w.length;
      // Word-final short vowels are long in casual spelling: tera → तेरा, teri → तेरी, tu → तू
      let id = v[1];
      if (final && afterCons) id = id === 'a' ? 'aa' : id === 'i' ? 'ii' : id === 'u' ? 'uu' : id;
      out.push(vow(id));
      continue;
    }
    const c = matchAt(w, i, R_CONSONANTS);
    if (c === undefined) { i++; continue; } // apostrophes, digits, stray symbols
    i += c[0].length;
    const nextCons = matchAt(w, i, R_VOWELS) !== undefined ? undefined : matchAt(w, i, R_CONSONANTS)?.[1];
    const last = out[out.length - 1];
    const prevVowel = isVow(last) ? last : undefined;
    const beforePrev = out[out.length - 2];
    if (c[1] === 'x') {
      out.push(cons('k'));
      out.push(cons('s'));
    } else if ((c[1] === 'n' || c[1] === 'm') && prevVowel !== undefined && nextCons !== undefined &&
               R_NASAL_BEFORE.has(nextCons) && (c[1] === 'n' || LABIAL_STOPS.has(nextCons))) {
      out.push(NASAL);
    } else if (c[1] === 'n' && prevVowel !== undefined && i >= w.length && out.length > 1 &&
               (NASAL_FINAL_AFTER.has(prevVowel.id) ||
                (prevVowel.id === 'aa' && isCons(beforePrev) && beforePrev.id === 'y'))) {
      out.push(NASAL); // ...and plural "-iyaan": tijoriyaan → तिजोरियाँ
    } else {
      out.push(cons(c[1]));
    }
  }
  return withClusterVowels(out);
}

/**
 * Between two consonants, decide virama vs. silent inherent vowel: keep the virama for word-final
 * clusters (dard, ishq), word-initial ones (pyaar, kya), doubled letters (rabba) and glides
 * (tanha, vishwas); otherwise the first consonant keeps its silent "a" (tujhko → तुझको).
 */
function withClusterVowels(w: Ph[]): Ph[] {
  const res: Ph[] = [];
  w.forEach((t, i) => {
    res.push(t);
    if (!isCons(t)) return;
    const next = w[i + 1];
    if (!isCons(next)) return;
    const afterNext = w[i + 2];
    const wordInitial = i === 0;
    const finalCluster = afterNext === undefined || isCons(afterNext);
    const keepVirama = wordInitial || finalCluster || next.id === t.id || GLIDES.has(next.id);
    if (!keepVirama) res.push(vow('a', true));
  });
  return res;
}
