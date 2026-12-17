const BASE64_CHARS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';

export const bytesToHex = (bytes: Uint8Array): string =>
  Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');

export const hexToBytes = (hex: string): Uint8Array => {
  const bytes = new Uint8Array(Math.floor(hex.length / 2));
  for (let i = 0; i < bytes.length; i++) {
    bytes[i] = parseInt(hex.substring(i * 2, i * 2 + 2), 16);
  }
  return bytes;
};

export const bytesToBase64 = (bytes: Uint8Array): string => {
  let result = '';
  let i = 0;
  const len = bytes.length;
  while (i < len) {
    const b1 = bytes[i++];
    const hasB2 = i < len;
    const b2 = hasB2 ? bytes[i++] : 0;
    const hasB3 = i < len;
    const b3 = hasB3 ? bytes[i++] : 0;
    const trip = (b1 << 16) | (b2 << 8) | b3;
    result += BASE64_CHARS[(trip >> 18) & 63];
    result += BASE64_CHARS[(trip >> 12) & 63];
    result += hasB2 ? BASE64_CHARS[(trip >> 6) & 63] : '=';
    result += hasB3 ? BASE64_CHARS[trip & 63] : '=';
  }
  return result;
};

export const base64ToBytes = (base64: string): Uint8Array => {
  const clean = base64.trim().replace(/[^A-Za-z0-9+/]/g, '');
  const len = clean.length;
  const bufferLength = Math.floor((len * 3) / 4);
  const bytes = new Uint8Array(bufferLength);
  let p = 0;
  for (let i = 0; i < len; i += 4) {
    const e1 = BASE64_CHARS.indexOf(clean[i]);
    const e2 = i + 1 < len ? BASE64_CHARS.indexOf(clean[i + 1]) : 0;
    const e3 = i + 2 < len ? BASE64_CHARS.indexOf(clean[i + 2]) : 0;
    const e4 = i + 3 < len ? BASE64_CHARS.indexOf(clean[i + 3]) : 0;
    const t =
      ((e1 >= 0 ? e1 : 0) << 18) |
      ((e2 >= 0 ? e2 : 0) << 12) |
      ((e3 >= 0 ? e3 : 0) << 6) |
      (e4 >= 0 ? e4 : 0);
    if (p < bufferLength) bytes[p++] = (t >> 16) & 255;
    if (p < bufferLength) bytes[p++] = (t >> 8) & 255;
    if (p < bufferLength) bytes[p++] = t & 255;
  }
  return bytes;
};
