import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { brandKeys } from '../.tmp-test/constants/subscriptionIconMap.js';
import { INDIAN_BANKS, matchBank } from '../.tmp-test/components/banks/bankRegistry.js';
import { getIconKeyFromName, getSubscriptionIcon, searchBrands } from '../.tmp-test/utils/subscriptionIcons.js';

test('each saved key resolves to its own logo', () => {
  for (const key of brandKeys) {
    assert.equal(getIconKeyFromName(key), key);
    assert.equal(getSubscriptionIcon('Personal plan', key).iconKey, key);
  }
});

test('specific brands take precedence over general aliases', () => {
  for (const [name, key] of [
    ['Chat GPT Plus', 'chatgpt'], ['OpenAI ChatGPT', 'chatgpt'], ['Anthropic Claude Pro', 'claude'],
    ['Bharti Airtel Recharge', 'airtel'], ['Airtel Xstream Fiber', 'airtel'], ['JioFiber', 'jio'],
    ['Reliance Jio', 'jio'], ['Jio Hotstar', 'hotstar'], ['Jio Saavn Pro', 'jiosaavn'],
    ['Google One 100 GB', 'googleone'], ['Google Drive', 'googledrive'], ['Google Gemini Advanced', 'gemini'],
    ['Google Play Pass', 'googleplay'], ['googleDrive', 'googledrive'], ['oneDrive', 'onedrive'],
    ['GitHub Copilot', 'copilot'], ['Microsoft Copilot', 'mscopilot'], ['Microsoft OneDrive', 'onedrive'],
    ['Amazon Web Services', 'aws'], ['Amazon Prime Video', 'primevideo'], ['Disney+ Hotstar', 'hotstar'],
    ['Vi ₹399', 'vi'], ['1Password Family', 'onepassword'], ['Telegram Premium', 'telegram'],
  ]) assert.equal(getIconKeyFromName(name), key, name);
});

test('unknown names never match fragments or inherited keys', () => {
  for (const name of ['Video service', 'Private lessons', 'Savings', 'Visa', 'Paws', 'constructor', '', '  ']) {
    assert.equal(getSubscriptionIcon(name).type, 'fallback', name);
  }
  assert.equal(getSubscriptionIcon('Jio', 'invalid').iconKey, 'jio');
  assert.equal(getSubscriptionIcon('Claude', 'airtel').iconKey, 'airtel');
});

test('search accepts display names, aliases and punctuation', () => {
  assert.deepEqual(searchBrands('CHAT-GPT'), ['chatgpt']);
  assert.deepEqual(searchBrands('anthropic'), ['claude']);
  assert.deepEqual(searchBrands('vodafone'), ['vi']);
  assert.ok(searchBrands('Apple Music').includes('applemusic'));
  assert.deepEqual(searchBrands(''), brandKeys);
});

test('registered services, banks and payment networks have local PNG assets', () => {
  for (const bank of INDIAN_BANKS) assert.equal(matchBank(bank.name)?.id, bank.id);
  assert.equal(matchBank('Bobby savings'), null);
  const networks = ['visa', 'mastercard', 'rupay', 'amex', 'discover', 'diners', 'unionpay'];
  for (const key of [...brandKeys, ...INDIAN_BANKS.map(bank => 'bank-' + bank.id), ...networks]) {
    const bytes = readFileSync(new URL('../assets/brands/' + key + '.png', import.meta.url));
    assert.equal(bytes.toString('ascii', 1, 4), 'PNG', key);
    assert.ok(bytes.readUInt32BE(16) > 0 && bytes.readUInt32BE(20) > 0, key);
  }
});
