/** Pure decisions for the review prompt and the What's New popup (unit-tested, no `vscode`). */

export const DAYS_BEFORE_REVIEW = 7;
export const FIRST_USE_KEY = 'spotyy.install.date';
export const REVIEW_SHOWN_KEY = 'spotyy.review.shown';
export const WHATS_NEW_KEY = 'spotyy.whatsnew.version';

export const WHATS_NEW_TITLE = 'Spotyy updated';
/** Update for each release that should announce something; leave blank to stay quiet. */
export const WHATS_NEW_NOTES = 'New: synced lyrics in 11 scripts, dancing mascots, song history and a How to Use guide.';

/**
 * Reviews go to the VS Code Marketplace page, for VS Code and its forks alike: Spotyy isn't on
 * Open VSX yet, and the Marketplace page opens fine in any browser.
 */
export const REVIEW_URL = 'https://marketplace.visualstudio.com/items?itemName=magneto3572.spotyy&ssr=false#review-details';

/** About a week after first use, once, and only if Spotyy has seen music playing (history non-empty). */
export function shouldShowReview(firstUseMs: number | undefined, nowMs: number, alreadyShown: boolean, hasListened: boolean): boolean {
  if (alreadyShown || firstUseMs === undefined || !hasListened) return false;
  return Math.floor((nowMs - firstUseMs) / 86_400_000) >= DAYS_BEFORE_REVIEW;
}

/**
 * Once per extension version. `existingUser`: Spotyy stored something before this run. Versions
 * before 0.0.9 often stored nothing, so a first run with no stored version also counts as an update.
 */
export function shouldShowWhatsNew(lastSeenVersion: string | undefined, currentVersion: string | undefined,
                                   existingUser: boolean, notes: string = WHATS_NEW_NOTES): boolean {
  if (!currentVersion || notes.trim() === '' || lastSeenVersion === currentVersion) return false;
  return existingUser || lastSeenVersion === undefined;
}
