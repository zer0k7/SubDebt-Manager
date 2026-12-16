import * as Crypto from 'expo-crypto';
import * as WebBrowser from 'expo-web-browser';
import { CloudBackupError, CloudCredentials } from './types';

const VERIFIER_BYTE_COUNT = 32;

const base64UrlEncode = (input: string): string =>
  input.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

export const generatePkcePair = async (): Promise<{ verifier: string; challenge: string }> => {
  const bytes = await Crypto.getRandomBytesAsync(VERIFIER_BYTE_COUNT);
  const verifier = Array.from(bytes)
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('');
  const digest = await Crypto.digestStringAsync(Crypto.CryptoDigestAlgorithm.SHA256, verifier, {
    encoding: Crypto.CryptoEncoding.BASE64,
  });
  return { verifier, challenge: base64UrlEncode(digest) };
};

const parseQueryParams = (url: string): Map<string, string> => {
  const questionIndex = url.indexOf('?');
  const hashIndex = url.indexOf('#');
  const end = hashIndex > -1 ? hashIndex : url.length;
  const query = questionIndex > -1 ? url.slice(questionIndex + 1, end) : '';
  const params = new Map<string, string>();
  for (const part of query.split('&')) {
    if (!part) continue;
    const eq = part.indexOf('=');
    const key = eq > -1 ? part.slice(0, eq) : part;
    const value = eq > -1 ? part.slice(eq + 1) : '';
    params.set(decodeURIComponent(key), decodeURIComponent(value));
  }
  return params;
};

export const authorizeWithBrowser = async (authUrl: string, redirectUri: string): Promise<string> => {
  const result = await WebBrowser.openAuthSessionAsync(authUrl, redirectUri);
  if (result.type !== 'success' || !result.url) {
    throw new CloudBackupError('Authorization was cancelled');
  }
  const code = parseQueryParams(result.url).get('code');
  if (!code) {
    throw new CloudBackupError('Authorization failed. No access code was returned.');
  }
  return code;
};

export const encodeForm = (body: Record<string, string>): string =>
  Object.entries(body)
    .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(value)}`)
    .join('&');

const extractProviderErrorMessage = (status: number, text: string): string => {
  try {
    const json = JSON.parse(text);
    return (
      json?.error_description ||
      json?.error_summary ||
      json?.error?.message ||
      json?.message ||
      json?.error ||
      `Request failed (${status})`
    );
  } catch {
    return text ? `Request failed (${status}): ${text.slice(0, 120)}` : `Request failed (${status})`;
  }
};

export const assertOk = async (res: Response): Promise<void> => {
  if (res.ok) return;
  const text = await res.text();
  throw new CloudBackupError(extractProviderErrorMessage(res.status, text), res.status);
};

export const fetchJson = async (url: string, init: RequestInit): Promise<any> => {
  const res = await fetch(url, init);
  await assertOk(res);
  const text = await res.text();
  try {
    return JSON.parse(text);
  } catch {
    throw new CloudBackupError('Invalid response from server');
  }
};

export const fetchText = async (url: string, init: RequestInit): Promise<string> => {
  const res = await fetch(url, init);
  await assertOk(res);
  return res.text();
};

export const bearerHeaders = (creds: CloudCredentials, extra?: Record<string, string>): Record<string, string> => ({
  Authorization: `Bearer ${creds.accessToken}`,
  ...extra,
});

export const isTokenFresh = (creds: CloudCredentials): boolean =>
  !!creds.accessToken && (!creds.expiresAt || creds.expiresAt > Date.now() + 60000);

export const refreshOAuthToken = async (
  tokenUrl: string,
  clientId: string,
  creds: CloudCredentials
): Promise<CloudCredentials> => {
  if (!creds.refreshToken) {
    throw new CloudBackupError('Session expired. Please reconnect your account.');
  }
  const json = await fetchJson(tokenUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: encodeForm({
      grant_type: 'refresh_token',
      client_id: clientId,
      refresh_token: creds.refreshToken,
    }),
  });
  return {
    ...creds,
    accessToken: json.access_token,
    refreshToken: json.refresh_token || creds.refreshToken,
    expiresAt: json.expires_in ? Date.now() + (json.expires_in - 60) * 1000 : 0,
  };
};

const BASE64_ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';

export const encodeBase64 = (input: string): string => {
  let result = '';
  for (let i = 0; i < input.length; i += 3) {
    const a = input.charCodeAt(i);
    const b = i + 1 < input.length ? input.charCodeAt(i + 1) : NaN;
    const c = i + 2 < input.length ? input.charCodeAt(i + 2) : NaN;
    result += BASE64_ALPHABET[a >> 2];
    result += BASE64_ALPHABET[((a & 3) << 4) | (isNaN(b) ? 0 : b >> 4)];
    result += isNaN(b) ? '=' : BASE64_ALPHABET[((b & 15) << 2) | (isNaN(c) ? 0 : c >> 6)];
    result += isNaN(c) ? '=' : BASE64_ALPHABET[c & 63];
  }
  return result;
};
