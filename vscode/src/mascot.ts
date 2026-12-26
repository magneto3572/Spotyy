/** Loading a user's own mascot image/GIF for the VS Code webview (no `vscode` import; unit-tested). */
import { promises as fs } from 'fs';
import * as os from 'os';
import * as path from 'path';

export const MAX_IMAGE_BYTES = 8 * 1024 * 1024;
const MIME: Record<string, string> = { '.png': 'image/png', '.gif': 'image/gif', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg' };

/** Character ids, the same as the JetBrains plugin's MascotCharacter ids. */
export const MASCOT_CHARACTERS = [
  { id: 'bear', name: 'Toffee', animal: 'bear' },
  { id: 'cat', name: 'Miso', animal: 'cat' },
  { id: 'bunny', name: 'Mochi', animal: 'bunny' },
  { id: 'panda', name: 'Bao', animal: 'panda' },
  { id: 'dog', name: 'Biscuit', animal: 'puppy' },
  { id: 'fox', name: 'Jalebi', animal: 'fox' },
  { id: 'hamster', name: 'Laddoo', animal: 'hamster' },
  { id: 'koala', name: 'Kulfi', animal: 'koala' },
] as const;
export const CUSTOM_CHARACTER = 'custom';
/** The fluffy bear is the default; unknown ids (like the pre-release 'bop') fall back to it. */
export const DEFAULT_CHARACTER = 'bear';

/**
 * What to show. `character` is the saved setting, or undefined if the user never set it: before characters
 * existed a non-empty custom image meant "use it", so that still holds then.
 */
export function resolveMascot(character: string | undefined, customImage: string): { character: string; useImage: boolean } {
  const chosen = character ?? (customImage.trim() ? CUSTOM_CHARACTER : DEFAULT_CHARACTER);
  if (chosen === CUSTOM_CHARACTER) return { character: DEFAULT_CHARACTER, useImage: customImage.trim() !== '' };
  return { character: MASCOT_CHARACTERS.some(c => c.id === chosen) ? chosen : DEFAULT_CHARACTER, useImage: false };
}

export const DEFAULT_BPM = 120;

/** Roaming walks along the bottom of the Spotyy view while dancing; fixed stays in the corner. Same ids as Kotlin MascotMovement. */
export const MASCOT_MOVEMENTS = ['roaming', 'fixed'] as const;
export type MascotMovement = typeof MASCOT_MOVEMENTS[number];
export function resolveMovement(v: unknown): MascotMovement {
  return v === 'fixed' ? 'fixed' : 'roaming';
}

/** Size in percent of normal, same range and presets as the JetBrains plugin (MascotSettings). */
export const MIN_SIZE = 50;
export const MAX_SIZE = 200;
export const DEFAULT_SIZE = 100;
export const SIZE_PRESETS = [
  { name: 'Small', percent: 75 },
  { name: 'Medium', percent: 100 },
  { name: 'Large', percent: 140 },
] as const;
export function clampSize(v: unknown): number {
  const n = typeof v === 'number' && Number.isFinite(v) ? Math.round(v) : DEFAULT_SIZE;
  return Math.min(MAX_SIZE, Math.max(MIN_SIZE, n));
}

/**
 * Dance tempo from synced lyrics (Spotify gives apps no BPM): words per second → 90–150 BPM, rounded to 5.
 * Port of MascotTempo.estimate in Kotlin; null when there's too little to tell.
 */
export function estimateTempo(lines: ReadonlyArray<{ timeMs: number; text: string }>): number | null {
  let words = 0;
  let ms = 0;
  for (let i = 0; i < lines.length - 1; i++) {
    const n = lines[i].text.split(/[ \t\n\x0B\f\r]+/).filter(w => /\p{L}/u.test(w)).length;
    const gap = lines[i + 1].timeMs - lines[i].timeMs;
    if (n === 0 || gap <= 0 || gap > 10_000) continue; // skip instrumental breaks
    words += n;
    ms += gap;
  }
  if (words < 20 || ms < 15_000) return null;
  const bpm = 70 + 22 * (words * 1000 / ms);
  return Math.min(150, Math.max(90, Math.round(bpm / 5) * 5));
}

/**
 * How a song feels (port of MascotMood / MascotTempo in Kotlin): 'hype' dances bigger and faster, 'chill' sways
 * slowly, 'groove' runs the normal routine. Spotify gives apps no genre or BPM, so it's guessed from the title
 * and artist, then from the lyrics' pace. Same word lists and answers as Kotlin (fixture mascot-mood.json).
 */
export type MascotMood = 'chill' | 'groove' | 'hype';
export const MOOD_BPM: Record<MascotMood, number> = { chill: 84, groove: 120, hype: 140 };

const TITLE_CHILL = ['slowed', 'reverb', 'lofi', 'lo fi', 'acoustic', 'unplugged', 'lullaby', 'piano', 'sleep'];
const TITLE_HYPE = ['remix', 'party', 'club', 'dj', 'edm', 'bass boosted', 'workout', 'gym', 'dance',
  'naach', 'nach', 'thumka', 'bhangra', 'rap', 'drill', 'trap', 'phonk'];
const ARTIST_HYPE = ['badshah', 'honey singh', 'raftaar', 'divine', 'emiway', 'krsna', 'kr na', 'mc stan',
  'seedhe maut', 'ikka', 'bohemia', 'karan aujla', 'sidhu moose wala', 'eminem', 'drake', 'travis scott',
  'kendrick lamar', 'kanye west', 'lil', 'nicki minaj', 'cardi b', '50 cent', 'snoop dogg', 'pitbull',
  'david guetta', 'calvin harris', 'martin garrix', 'avicii', 'marshmello', 'skrillex', 'daft punk', 'tiesto',
  'alan walker', 'dua lipa', 'linkin park', 'imagine dragons', 'metallica'];
const ARTIST_CHILL = ['arijit singh', 'nusrat fateh ali khan', 'rahat fateh ali khan', 'abida parveen',
  'jagjit singh', 'ghulam ali', 'mehdi hassan', 'atif aslam', 'faheem abdullah', 'prateek kuhad', 'anuv jain',
  'lata mangeshkar', 'shreya ghoshal', 'mohit chauhan', 'javed ali', 'kailash kher', 'papon', 'jubin nautiyal',
  'adele', 'lewis capaldi', 'norah jones', 'lana del rey', 'sam smith', 'billie eilish', 'frank ocean',
  'cigarettes after sex', 'lofi girl'];
const TITLE_CHILL_HINT = ['sufi', 'romantic', 'love', 'ishq', 'pyaar', 'pyar', 'mohabbat', 'dil', 'sad',
  'ghazal', 'yaad', 'judaai', 'sukoon', 'maula', 'khuda', 'rabba', 'chill', 'rain', 'baarish', 'barish', 'ballad', 'slow'];
const TITLE_HYPE_HINT = ['fire', 'lit', 'turn up', 'jump', 'rock', 'metal', 'boom', 'beat', 'high', 'wild'];

/** 'hype', 'chill', or null when the title and artist give no clue. Words in the title beat the artist. */
export function guessMood(artist: string, title: string): MascotMood | null {
  const norm = (s: string) => ' ' + s.toLowerCase().replace(/[^\p{L}\p{N}]+/gu, ' ').trim() + ' ';
  const a = norm(artist);
  const t = norm(title);
  const hit = (list: string[], text: string) => list.some(w => text.includes(` ${w} `));
  if (hit(TITLE_CHILL, t)) return 'chill';
  if (hit(TITLE_HYPE, t)) return 'hype';
  if (hit(ARTIST_HYPE, a)) return 'hype';
  if (hit(ARTIST_CHILL, a)) return 'chill';
  if (hit(TITLE_CHILL_HINT, t)) return 'chill';
  if (hit(TITLE_HYPE_HINT, t)) return 'hype';
  return null;
}

/** The mood (title/artist guess, else from the lyrics' tempo) and the tempo to dance at. */
export function songVibe(artist: string, title: string, lyricsBpm: number | null): { mood: MascotMood; bpm: number } {
  const mood: MascotMood = guessMood(artist, title)
    ?? (lyricsBpm == null ? 'groove' : lyricsBpm >= 135 ? 'hype' : lyricsBpm <= 95 ? 'chill' : 'groove');
  const bpm = mood === 'chill' ? Math.min(lyricsBpm ?? MOOD_BPM.chill, 100)
    : mood === 'hype' ? Math.max(lyricsBpm ?? MOOD_BPM.hype, 130)
      : lyricsBpm ?? MOOD_BPM.groove;
  return { mood, bpm };
}

export type MascotImage = { dataUri: string } | { error: string } | null;

/** "" → null (show the chosen character). Supports a leading "~/". Never throws. */
export async function loadMascotImage(rawPath: string): Promise<MascotImage> {
  let p = rawPath.trim();
  if (p === '') return null;
  if (p === '~' || p.startsWith('~/') || p.startsWith('~\\')) p = path.join(os.homedir(), p.slice(1));
  const mime = MIME[path.extname(p).toLowerCase()];
  if (!mime) return { error: 'Use a PNG, GIF or JPG image' };
  try {
    const st = await fs.stat(p);
    if (!st.isFile()) return { error: 'File not found' };
    if (st.size > MAX_IMAGE_BYTES) return { error: 'Image is larger than 8 MB' };
    const data = await fs.readFile(p);
    return { dataUri: `data:${mime};base64,${data.toString('base64')}` };
  } catch {
    return { error: 'File not found' };
  }
}
