import { CloudBackupError, CloudBackupFileMeta, CloudCredentials, CloudProvider, WebDavConfig } from '../types';
import { assertOk, encodeBase64 } from '../http';
import { webDavConfigToCredentials } from '../credentials';

const BACKUP_FOLDER = 'SubDebt Backups';

const normalizeBase = (serverUrl: string): string => {
  const trimmed = serverUrl.trim().replace(/\/+$/, '');
  if (!/^https?:\/\//i.test(trimmed)) {
    throw new CloudBackupError('Server URL must start with http:// or https://');
  }
  return trimmed;
};

const basicAuthHeader = (creds: CloudCredentials): string =>
  `Basic ${encodeBase64(`${creds.username}:${creds.password}`)}`;

const folderUrl = (creds: CloudCredentials): string =>
  `${normalizeBase(creds.serverUrl || '')}/${encodeURIComponent(BACKUP_FOLDER)}`;

const decodeHref = (href: string): string => {
  try {
    return decodeURIComponent(href);
  } catch {
    return href;
  }
};

const parsePropFind = (text: string, base: string): CloudBackupFileMeta[] => {
  const responseBlocks = text.match(/<[\w-]*:?response[\s\S]*?<\/[\w-]*:?response>/gi) || [];
  const folderPattern = `/${BACKUP_FOLDER}`;
  const metas: CloudBackupFileMeta[] = [];
  for (const block of responseBlocks) {
    const hrefMatch = block.match(/<[\w-]*:?href[^>]*>([^<]+)<\/[\w-]*:?href>/i);
    if (!hrefMatch) continue;
    const path = decodeHref(hrefMatch[1].trim());
    const absolute = /^https?:\/\//i.test(path) ? path : `${base}${path.startsWith('/') ? '' : '/'}${path}`;
    const decodedPath = decodeHref(absolute);
    if (!decodedPath.includes(folderPattern)) continue;
    const name = decodedPath.split('/').filter(Boolean).pop() || '';
    if (!name.endsWith('.json') || decodedPath.replace(/\/+$/, '').endsWith(folderPattern)) continue;
    const modifiedMatch = block.match(/<[\w-]*:?getlastmodified[^>]*>([^<]+)<\/[\w-]*:?getlastmodified>/i);
    const sizeMatch = block.match(/<[\w-]*:?getcontentlength[^>]*>([^<]+)<\/[\w-]*:?getcontentlength>/i);
    let modifiedAt = '';
    if (modifiedMatch) {
      const parsed = new Date(modifiedMatch[1].trim());
      modifiedAt = isNaN(parsed.getTime()) ? '' : parsed.toISOString();
    }
    metas.push({
      id: decodedPath,
      name,
      modifiedAt,
      size: sizeMatch ? Number(sizeMatch[1]) : 0,
    });
  }
  return metas;
};

const request = async (creds: CloudCredentials, url: string, init: RequestInit): Promise<Response> => {
  const res = await fetch(url, {
    ...init,
    headers: {
      Authorization: basicAuthHeader(creds),
      ...(init.headers || {}),
    },
  });
  if (!res.ok && res.status !== 207) {
    const text = await res.text();
    if (res.status === 401) {
      throw new CloudBackupError('Authentication failed. Check your username and app password.');
    }
    throw new CloudBackupError(`Server error (${res.status}): ${text.slice(0, 120)}`);
  }
  return res;
};

const connect = async (config?: WebDavConfig): Promise<{ creds: CloudCredentials; accountLabel: string }> => {
  if (!config) {
    throw new CloudBackupError('Server address, username and app password are required');
  }
  return connectWebDav(config);
};

export const connectWebDav = async (
  config: WebDavConfig
): Promise<{ creds: CloudCredentials; accountLabel: string }> => {
  const creds = webDavConfigToCredentials(config);
  const base = normalizeBase(creds.serverUrl || '');
  const folder = folderUrl(creds);
  let res = await request(creds, folder, { method: 'PROPFIND', headers: { Depth: '1' } });
  if (res.status === 404) {
    res = await request(creds, folder, { method: 'MKCOL' });
    if (res.status >= 400) {
      throw new CloudBackupError('Could not create the backup folder on the server');
    }
  } else {
    await assertOk(res);
  }
  let host = base;
  try {
    host = new URL(base).host;
  } catch {
    host = base.replace(/^https?:\/\//i, '');
  }
  return { creds, accountLabel: `${creds.username} · ${host}` };
};

const ensureValidToken = async (creds: CloudCredentials): Promise<CloudCredentials> => creds;

const upload = async (
  creds: CloudCredentials,
  fileName: string,
  content: string
): Promise<CloudBackupFileMeta> => {
  const url = `${folderUrl(creds)}/${encodeURIComponent(fileName)}`;
  await request(creds, url, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: content,
  });
  return {
    id: url,
    name: fileName,
    modifiedAt: new Date().toISOString(),
    size: content.length,
  };
};

const list = async (creds: CloudCredentials): Promise<CloudBackupFileMeta[]> => {
  const base = normalizeBase(creds.serverUrl || '');
  const res = await request(creds, folderUrl(creds), { method: 'PROPFIND', headers: { Depth: '1' } });
  const text = await res.text();
  return parsePropFind(text, base);
};

const download = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<string> => {
  const res = await request(creds, file.id, { method: 'GET' });
  return res.text();
};

const remove = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<void> => {
  await request(creds, file.id, { method: 'DELETE' });
};

export const webDavProvider: CloudProvider = {
  id: 'webdav',
  connect,
  ensureValidToken,
  upload,
  list,
  download,
  delete: remove,
};
