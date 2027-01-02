import assert from 'node:assert/strict';
import test from 'node:test';
import { STORAGE_KEYS } from '../.tmp-test/storage/keys.js';
import { resolveLaunchRoute } from '../.tmp-test/utils/launchRoute.js';

function preferences(seen, tab) {
  const values = {
    [STORAGE_KEYS.HAS_SEEN_ONBOARDING]: seen,
    [STORAGE_KEYS.DEFAULT_LAUNCH_TAB]: tab,
  };
  return { getString: async key => values[key] ?? null };
}

test('onboarding takes precedence over a saved tab on first launch', async () => {
  for (const seen of [null, 'false']) {
    assert.equal(await resolveLaunchRoute(preferences(seen, 'owed')), '/onboarding');
  }
});

test('returning users open their saved tab', async () => {
  for (const tab of ['home', 'accounts', 'subscriptions', 'owed', 'spending']) {
    assert.equal(await resolveLaunchRoute(preferences('true', tab)), `/(tabs)/${tab}`);
  }
});

test('missing, unknown or inherited tab names fall back to home', async () => {
  for (const tab of [null, '', 'unknown', 'constructor', '__proto__']) {
    assert.equal(await resolveLaunchRoute(preferences('true', tab)), '/(tabs)/home');
  }
});

test('a failed preference read cannot strand the splash screen', async () => {
  const store = { getString: async () => { throw new Error('Unavailable'); } };
  assert.equal(await resolveLaunchRoute(store), '/(tabs)/home');
});
