import { CloudBackupError, CloudBackupFileMeta, CloudCredentials, CloudProvider } from '../types';
import {
  authorizeWithBrowser,
  bearerHeaders,
  encodeForm,
  fetchJson,
  fetchText,
  generatePkcePair,
  isTokenFresh,
  refreshOAuthToken,
} from '../http';
import { oauthRedirectUri, providerClientIds } from '../config';

const AUTHORIZE_URL = 'https://www.dropbox.com/oauth2/authorize';
const TOKEN_URL = 'https://api.dropbox.com/oauth2/token';
const ACCOUNT_URL = 'https://api.dropboxapi.com/2/users/get_current_account';
const LIST_URL = 'https://api.dropbox.com/2/files/list_folder';
const LIST_CONTINUE_URL = 'https://api.dropbox.com/2/files/list_folder/continue';
const DELETE_URL = 'https://api.dropbox.com/2/files/delete_v2';
const UPLOAD_URL = 'https://content.dropboxapi.com/2/files/upload';
const DOWNLOAD_URL = 'https://content.dropboxapi.com/2/files/download';

const BACKUP_FOLDER = '/SubDebt Backups';

const toMeta = (entry: any): CloudBackupFileMeta => ({
  id: String(entry.path_lower || entry.id),
  name: String(entry.name),
  modifiedAt: String(entry.client_modified || entry.server_modified || ''),
  size: Number(entry.size || 0),
});

const connect = async (): Promise<{ creds: CloudCredentials; accountLabel: string }> => {
  const clientId = providerClientIds.dropbox;
  if (!clientId) {
    throw new CloudBackupError('Dropbox is not configured in this build');
  }
  const { verifier, challenge } = await generatePkcePair();
  const authUrl = `${AUTHORIZE_URL}?${encodeForm({
    response_type: 'code',
    client_id: clientId,
    redirect_uri: oauthRedirectUri,
    token_access_type: 'offline',
    code_challenge: challenge,
    code_challenge_method: 'S256',
  })}`;
  const code = await authorizeWithBrowser(authUrl, oauthRedirectUri);
  const tokenJson = await fetchJson(TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: encodeForm({
      code,
      grant_type: 'authorization_code',
      client_id: clientId,
      redirect_uri: oauthRedirectUri,
      code_verifier: verifier,
    }),
  });
  const creds: CloudCredentials = {
    accessToken: tokenJson.access_token,
    refreshToken: tokenJson.refresh_token,
    expiresAt: tokenJson.expires_in ? Date.now() + (tokenJson.expires_in - 60) * 1000 : 0,
  };
  const account = await fetchJson(ACCOUNT_URL, {
    method: 'POST',
    headers: bearerHeaders(creds),
  });
  creds.accountEmail = account.email || '';
  return { creds, accountLabel: creds.accountEmail || account.name?.display_name || 'Dropbox account' };
};

const ensureValidToken = async (creds: CloudCredentials): Promise<CloudCredentials> => {
  if (isTokenFresh(creds)) return creds;
  return refreshOAuthToken(TOKEN_URL, providerClientIds.dropbox, creds);
};

const upload = async (
  creds: CloudCredentials,
  fileName: string,
  content: string
): Promise<CloudBackupFileMeta> => {
  const res = await fetch(UPLOAD_URL, {
    method: 'POST',
    headers: bearerHeaders(creds, {
      'Dropbox-API-Arg': JSON.stringify({
        path: `${BACKUP_FOLDER}/${fileName}`,
        mode: 'overwrite',
        autorename: false,
        mute: true,
      }),
      'Content-Type': 'application/octet-stream',
    }),
    body: content,
  });
  if (!res.ok) {
    const text = await res.text();
    throw new CloudBackupError(`Upload failed: ${text.slice(0, 200)}`);
  }
  const resultHeader = res.headers.get('dropbox-api-result');
  if (resultHeader) {
    return toMeta(JSON.parse(resultHeader));
  }
  return {
    id: `${BACKUP_FOLDER}/${fileName}`,
    name: fileName,
    modifiedAt: new Date().toISOString(),
    size: content.length,
  };
};

const list = async (creds: CloudCredentials): Promise<CloudBackupFileMeta[]> => {
  const metas: CloudBackupFileMeta[] = [];
  let cursor = '';
  let hasMore = true;
  try {
    const first = await fetchJson(LIST_URL, {
      method: 'POST',
      headers: bearerHeaders(creds, { 'Content-Type': 'application/json' }),
      body: JSON.stringify({ path: BACKUP_FOLDER, limit: 100 }),
    });
    metas.push(...(first.entries || []).filter((e: any) => e['.tag'] === 'file' && e.name.endsWith('.json')).map(toMeta));
    cursor = first.cursor || '';
    hasMore = !!first.has_more;
  } catch (error) {
    const message = error instanceof Error ? error.message : '';
    if (message.includes('path/not_found') || message.includes('not_found')) return [];
    throw error;
  }
  while (hasMore && cursor) {
    const next = await fetchJson(LIST_CONTINUE_URL, {
      method: 'POST',
      headers: bearerHeaders(creds, { 'Content-Type': 'application/json' }),
      body: JSON.stringify({ cursor }),
    });
    metas.push(...(next.entries || []).filter((e: any) => e['.tag'] === 'file' && e.name.endsWith('.json')).map(toMeta));
    cursor = next.cursor || '';
    hasMore = !!next.has_more;
  }
  return metas;
};

const download = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<string> =>
  fetchText(DOWNLOAD_URL, {
    method: 'POST',
    headers: bearerHeaders(creds, {
      'Dropbox-API-Arg': JSON.stringify({ path: file.id }),
    }),
  });

const remove = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<void> => {
  await fetchJson(DELETE_URL, {
    method: 'POST',
    headers: bearerHeaders(creds, { 'Content-Type': 'application/json' }),
    body: JSON.stringify({ path: file.id }),
  });
};

export const dropboxProvider: CloudProvider = {
  id: 'dropbox',
  connect,
  ensureValidToken,
  upload,
  list,
  download,
  delete: remove,
};
