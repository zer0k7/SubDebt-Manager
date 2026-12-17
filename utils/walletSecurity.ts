import * as SecureStore from 'expo-secure-store';
import * as Crypto from 'expo-crypto';
import { WalletCustomField, WalletItem } from '../constants/wallet';
import { bytesToHex, hexToBytes, bytesToBase64, base64ToBytes } from './encoding';

const WALLET_KEY_ALIAS = 'subdebt_wallet_master_key_v1';
const SEALED_PREFIX_V1 = 'enc_v1:';
const SEALED_PREFIX_V2 = 'enc_v2:';

const sanitizeLegacyDecodedText = (plainBytes: Uint8Array, cipherB64: string, cipherBytes: Uint8Array): string => {
  let effectiveLength = plainBytes.length;
  if (!cipherB64.endsWith('=')) {
    if (
      cipherB64.endsWith('AA') &&
      cipherBytes.length >= 2 &&
      cipherBytes[cipherBytes.length - 1] === 0 &&
      cipherBytes[cipherBytes.length - 2] === 0
    ) {
      effectiveLength = cipherBytes.length - 2;
    } else if (
      cipherB64.endsWith('A') &&
      cipherBytes.length >= 1 &&
      cipherBytes[cipherBytes.length - 1] === 0 &&
      (plainBytes[plainBytes.length - 1] < 32 || plainBytes[plainBytes.length - 1] >= 127)
    ) {
      effectiveLength = cipherBytes.length - 1;
    }
  }
  const decoded = new TextDecoder().decode(plainBytes.subarray(0, effectiveLength));
  return decoded.replace(/\uFFFD/g, '').replace(/[\x00-\x08\x0B\x0C\x0E-\x1F]/g, '');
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
  if (plaintext.startsWith(SEALED_PREFIX_V2) || plaintext.startsWith(SEALED_PREFIX_V1)) {
    return plaintext;
  }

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
  return `${SEALED_PREFIX_V2}${ivHex}:${mac.slice(0, 32)}:${cipherB64}`;
};

export const unsealSecretValue = async (value?: string): Promise<string | undefined> => {
  if (!value) return value;
  const isV2 = value.startsWith(SEALED_PREFIX_V2);
  const isV1 = value.startsWith(SEALED_PREFIX_V1);
  if (!isV2 && !isV1) return value;

  try {
    const prefixLen = isV2 ? SEALED_PREFIX_V2.length : SEALED_PREFIX_V1.length;
    const raw = value.slice(prefixLen);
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

    if (isV1) {
      return sanitizeLegacyDecodedText(plainBytes, cipherB64, cipherBytes);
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
