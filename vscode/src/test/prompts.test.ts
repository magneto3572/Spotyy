import { test } from 'node:test';
import * as assert from 'node:assert/strict';
import {
  REVIEW_URL, shouldShowReview, shouldShowWhatsNew, WHATS_NEW_NOTES, WHATS_NEW_TITLE,
} from '../prompts';

const DAY = 86_400_000;

test('review prompt: about a week after first use, once, only after listening', () => {
  assert.equal(shouldShowReview(0, 7 * DAY, false, true), true);
  assert.equal(shouldShowReview(0, 6 * DAY, false, true), false);
  assert.equal(shouldShowReview(0, 30 * DAY, true, true), false);
  assert.equal(shouldShowReview(0, 30 * DAY, false, false), false);
  assert.equal(shouldShowReview(undefined, 30 * DAY, false, true), false);
});

test('review link goes to the Marketplace review section', () => {
  assert.match(REVIEW_URL, /^https:\/\/marketplace\.visualstudio\.com\/items\?itemName=magneto3572\.spotyy.*#review-details$/);
});

test("What's New: once per version", () => {
  assert.equal(shouldShowWhatsNew('0.0.8', '0.0.9', true), true);
  assert.equal(shouldShowWhatsNew(undefined, '0.0.9', true), true);
  assert.equal(shouldShowWhatsNew(undefined, '0.0.9', false), true, 'older versions stored nothing: counts as an update');
  assert.equal(shouldShowWhatsNew('0.0.9', '0.0.9', true), false);
  assert.equal(shouldShowWhatsNew('0.0.8', '0.0.9', true, ''), false);
  assert.equal(`${WHATS_NEW_TITLE}. ${WHATS_NEW_NOTES}`, 'Spotyy updated. New: synced lyrics in 11 scripts, dancing mascots, song history and a How to Use guide.');
});
