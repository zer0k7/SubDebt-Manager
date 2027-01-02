import { Platform } from 'react-native';
import * as Crypto from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';

const HASH_ROUNDS = 64;

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

async function computeSaltedHash(pin: string, salt: string): Promise<string> {
  let digest = `${salt}:${pin}`;
  for (let i = 0; i < HASH_ROUNDS; i += 1) {
    digest = await Crypto.digestStringAsync(
      Crypto.CryptoDigestAlgorithm.SHA256,
      `${salt}:${digest}`
    );
  }
  return digest;
}

async function readSecret(): Promise<string | null> {
  if (Platform.OS === 'web') {
    return storage.getString(STORAGE_KEYS.SECURITY_PIN_HASH);
  }
  try {
    return await SecureStore.getItemAsync(STORAGE_KEYS.SECURITY_PIN_HASH);
  } catch {
    return storage.getString(STORAGE_KEYS.SECURITY_PIN_HASH);
  }
}

async function writeSecret(value: string): Promise<void> {
  if (Platform.OS === 'web') {
    await storage.set(STORAGE_KEYS.SECURITY_PIN_HASH, value);
    return;
  }
  try {
    await SecureStore.setItemAsync(STORAGE_KEYS.SECURITY_PIN_HASH, value);
    await storage.delete(STORAGE_KEYS.SECURITY_PIN_HASH);
  } catch {
    await storage.set(STORAGE_KEYS.SECURITY_PIN_HASH, value);
  }
}

async function deleteSecret(): Promise<void> {
  if (Platform.OS !== 'web') {
    try {
      await SecureStore.deleteItemAsync(STORAGE_KEYS.SECURITY_PIN_HASH);
    } catch {}
  }
  await storage.delete(STORAGE_KEYS.SECURITY_PIN_HASH);
  await storage.delete(STORAGE_KEYS.SECURITY_PIN_CODE);
}

function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

export async function savePinHash(pin: string): Promise<void> {
  const randomBytes = await Crypto.getRandomBytesAsync(16);
  const salt = bytesToHex(randomBytes);
  const hash = await computeSaltedHash(pin, salt);
  await writeSecret(`${salt}:${hash}`);
  await storage.delete(STORAGE_KEYS.SECURITY_PIN_CODE);
}

export async function hasStoredPin(): Promise<boolean> {
  const raw = await readSecret();
  return Boolean(raw && raw.includes(':'));
}

export async function verifyPinHash(pin: string): Promise<boolean> {
  const raw = await readSecret();
  if (!raw) return false;
  const sepIdx = raw.indexOf(':');
  if (sepIdx <= 0) return false;
  const salt = raw.slice(0, sepIdx);
  const storedHash = raw.slice(sepIdx + 1);
  if (!salt || !storedHash) return false;
  const candidate = await computeSaltedHash(pin, salt);
  return timingSafeEqual(storedHash, candidate);
}

export async function clearStoredPin(): Promise<void> {
  await deleteSecret();
}

export async function migrateLegacyPlainPin(): Promise<boolean> {
  const legacyPin = await storage.getString(STORAGE_KEYS.SECURITY_PIN_CODE);
  if (legacyPin && /^\d{4}$/.test(legacyPin)) {
    const alreadyHashed = await hasStoredPin();
    if (!alreadyHashed) {
      await savePinHash(legacyPin);
    } else {
      await storage.delete(STORAGE_KEYS.SECURITY_PIN_CODE);
    }
    return true;
  }
  return hasStoredPin();
}
