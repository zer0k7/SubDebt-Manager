import * as SecureStore from 'expo-secure-store';
import * as Crypto from 'expo-crypto';
import { WalletCustomField, WalletItem } from '../constants/wallet';

const WALLET_KEY_ALIAS = 'subdebt_wallet_master_key_v1';
const SEALED_PREFIX = 'enc_v1:';

const bytesToHex = (bytes: Uint8Array): string =>
  Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');

const bytesToBase64 = (bytes: Uint8Array): string => {
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
  let result = '';
  let i = 0;
  const len = bytes.length;
  while (i < len) {
    const b1 = bytes[i++];
    const b2 = i < len ? bytes[i++] : 0;
    const b3 = i < len ? bytes[i++] : 0;
    const trip = (b1 << 16) | (b2 << 8) | b3;
    result += chars[(trip >> 18) & 63];
    result += chars[(trip >> 12) & 63];
    result += i - 1 > len ? '=' : chars[(trip >> 6) & 63];
    result += i > len ? '=' : chars[trip & 63];
  }
  return result;
};

const base64ToBytes = (base64: string): Uint8Array => {
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
  const clean = base64.replace(/[^A-Za-z0-9+/]/g, '');
  const len = clean.length;
  const pad = base64.endsWith('==') ? 2 : base64.endsWith('=') ? 1 : 0;
  const bufferLength = Math.floor((len * 3) / 4) - pad;
  const bytes = new Uint8Array(Math.max(0, bufferLength));
  let p = 0;
  for (let i = 0; i < len; i += 4) {
    const e1 = chars.indexOf(clean[i]);
    const e2 = chars.indexOf(clean[i + 1]);
    const e3 = i + 2 < clean.length ? chars.indexOf(clean[i + 2]) : 0;
    const e4 = i + 3 < clean.length ? chars.indexOf(clean[i + 3]) : 0;
    const t = ((e1 & 63) << 18) | ((e2 & 63) << 12) | ((e3 & 63) << 6) | (e4 & 63);
    if (p < bufferLength) bytes[p++] = (t >> 16) & 255;
    if (p < bufferLength) bytes[p++] = (t >> 8) & 255;
    if (p < bufferLength) bytes[p++] = t & 255;
  }
  return bytes;
};

const hexToBytes = (hex: string): Uint8Array => {
  const bytes = new Uint8Array(Math.floor(hex.length / 2));
  for (let i = 0; i < bytes.length; i++) {
    bytes[i] = parseInt(hex.substring(i * 2, i * 2 + 2), 16);
  }
  return bytes;
};

const getOrCreateWalletMasterKey = async (): Promise<string> => {
  const existing = await SecureStore.getItemAsync(WALLET_KEY_ALIAS);
  if (existing && existing.length >= 32) {
    return existing;
  }
  const randomBytes = await Crypto.getRandomBytesAsync(32);
  const newKey = bytesToHex(randomBytes);
  await SecureStore.setItemAsync(WALLET_KEY_ALIAS, newKey, {
    keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
  });
  return newKey;
};

const generateKeystream = async (key: string, ivHex: string, length: number): Promise<Uint8Array> => {
  const stream = new Uint8Array(length);
  let offset = 0;
  let counter = 0;
  while (offset < length) {
    const blockDigest = await Crypto.digestStringAsync(
      Crypto.CryptoDigestAlgorithm.SHA256,
      `${key}:${ivHex}:ctr:${counter}`
    );
    const blockBytes = hexToBytes(blockDigest);
    const take = Math.min(blockBytes.length, length - offset);
    stream.set(blockBytes.subarray(0, take), offset);
    offset += take;
    counter++;
  }
  return stream;
};

const computeMac = async (key: string, ivHex: string, cipherB64: string): Promise<string> => {
  return Crypto.digestStringAsync(
    Crypto.CryptoDigestAlgorithm.SHA256,
    `${key}:${ivHex}:mac:${cipherB64}`
  );
};

export const sealSecretValue = async (plaintext?: string): Promise<string | undefined> => {
  if (!plaintext) return plaintext;
  if (plaintext.startsWith(SEALED_PREFIX)) return plaintext;

  const key = await getOrCreateWalletMasterKey();
  const ivBytes = await Crypto.getRandomBytesAsync(16);
  const ivHex = bytesToHex(ivBytes);
  const dataBytes = new TextEncoder().encode(plaintext);
  const keystream = await generateKeystream(key, ivHex, dataBytes.length);

  const cipherBytes = new Uint8Array(dataBytes.length);
  for (let i = 0; i < dataBytes.length; i++) {
    cipherBytes[i] = dataBytes[i] ^ keystream[i];
  }

  const cipherB64 = bytesToBase64(cipherBytes);
  const mac = await computeMac(key, ivHex, cipherB64);
  return `${SEALED_PREFIX}${ivHex}:${mac.slice(0, 32)}:${cipherB64}`;
};

export const unsealSecretValue = async (value?: string): Promise<string | undefined> => {
  if (!value) return value;
  if (!value.startsWith(SEALED_PREFIX)) return value;

  try {
    const raw = value.slice(SEALED_PREFIX.length);
    const parts = raw.split(':');
    if (parts.length !== 3) return '';
    const [ivHex, macPrefix, cipherB64] = parts;

    const key = await SecureStore.getItemAsync(WALLET_KEY_ALIAS);
    if (!key) return '';

    const expectedMac = await computeMac(key, ivHex, cipherB64);
    if (expectedMac.slice(0, 32) !== macPrefix) {
      return '';
    }

    const cipherBytes = base64ToBytes(cipherB64);
    const keystream = await generateKeystream(key, ivHex, cipherBytes.length);
    const plainBytes = new Uint8Array(cipherBytes.length);
    for (let i = 0; i < cipherBytes.length; i++) {
      plainBytes[i] = cipherBytes[i] ^ keystream[i];
    }
    return new TextDecoder().decode(plainBytes);
  } catch {
    return '';
  }
};

const sealCustomFields = async (fields?: WalletCustomField[]): Promise<WalletCustomField[] | undefined> => {
  if (!fields || fields.length === 0) return fields;
  return Promise.all(
    fields.map(async (f) => ({
      ...f,
      value: f.sensitive ? (await sealSecretValue(f.value)) || '' : f.value,
    }))
  );
};

const unsealCustomFields = async (fields?: WalletCustomField[]): Promise<WalletCustomField[] | undefined> => {
  if (!fields || fields.length === 0) return fields;
  return Promise.all(
    fields.map(async (f) => ({
      ...f,
      value: f.sensitive ? (await unsealSecretValue(f.value)) || '' : f.value,
    }))
  );
};

export const sealWalletItem = async (item: WalletItem): Promise<WalletItem> => {
  const [cardNumber, cvv, atmPin, secondarySecret, customFields] = await Promise.all([
    sealSecretValue(item.cardNumber),
    sealSecretValue(item.cvv),
    sealSecretValue(item.atmPin),
    sealSecretValue(item.secondarySecret),
    sealCustomFields(item.customFields),
  ]);

  return {
    ...item,
    cardNumber,
    cvv,
    atmPin,
    secondarySecret,
    customFields,
  };
};

export const unsealWalletItem = async (item: WalletItem): Promise<WalletItem> => {
  const [cardNumber, cvv, atmPin, secondarySecret, customFields] = await Promise.all([
    unsealSecretValue(item.cardNumber),
    unsealSecretValue(item.cvv),
    unsealSecretValue(item.atmPin),
    unsealSecretValue(item.secondarySecret),
    unsealCustomFields(item.customFields),
  ]);

  return {
    ...item,
    cardNumber,
    cvv,
    atmPin,
    secondarySecret,
    customFields,
  };
};

export const sealWalletItems = async (items: WalletItem[]): Promise<WalletItem[]> => {
  return Promise.all(items.map(sealWalletItem));
};

export const unsealWalletItems = async (items: WalletItem[]): Promise<WalletItem[]> => {
  return Promise.all(items.map(unsealWalletItem));
};
