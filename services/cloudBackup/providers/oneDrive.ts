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

const AUTH_BASE = 'https://login.microsoftonline.com/common/oauth2/v2.0';
const GRAPH = 'https://graph.microsoft.com/v1.0';

const SCOPES = 'Files.ReadWrite.AppFolder User.Read offline_access';

const toMeta = (json: any): CloudBackupFileMeta => ({
  id: String(json.id),
  name: String(json.name),
  modifiedAt: String(json.lastModifiedDateTime || ''),
  size: Number(json.size || 0),
});

const connect = async (): Promise<{ creds: CloudCredentials; accountLabel: string }> => {
  const clientId = providerClientIds.oneDrive;
  if (!clientId) {
    throw new CloudBackupError('OneDrive is not configured in this build');
  }
  const { verifier, challenge } = await generatePkcePair();
  const authUrl = `${AUTH_BASE}/authorize?${encodeForm({
    client_id: clientId,
    response_type: 'code',
    redirect_uri: oauthRedirectUri,
    scope: SCOPES,
    code_challenge: challenge,
    code_challenge_method: 'S256',
    prompt: 'select_account',
  })}`;
  const code = await authorizeWithBrowser(authUrl, oauthRedirectUri);
  const tokenJson = await fetchJson(`${AUTH_BASE}/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: encodeForm({
      code,
      client_id: clientId,
      redirect_uri: oauthRedirectUri,
      grant_type: 'authorization_code',
      code_verifier: verifier,
    }),
  });
  const creds: CloudCredentials = {
    accessToken: tokenJson.access_token,
    refreshToken: tokenJson.refresh_token,
    expiresAt: tokenJson.expires_in ? Date.now() + (tokenJson.expires_in - 60) * 1000 : 0,
  };
  const account = await fetchJson(`${GRAPH}/me`, { headers: bearerHeaders(creds) });
  creds.accountEmail = account.mail || account.userPrincipalName || '';
  return { creds, accountLabel: creds.accountEmail || account.displayName || 'Microsoft account' };
};

const ensureValidToken = async (creds: CloudCredentials): Promise<CloudCredentials> => {
  if (isTokenFresh(creds)) return creds;
  return refreshOAuthToken(`${AUTH_BASE}/token`, providerClientIds.oneDrive, creds);
};

const upload = async (
  creds: CloudCredentials,
  fileName: string,
  content: string
): Promise<CloudBackupFileMeta> => {
  const json = await fetchJson(
    `${GRAPH}/me/drive/special/approot:/${encodeURIComponent(fileName)}:/content`,
    { method: 'PUT', headers: bearerHeaders(creds, { 'Content-Type': 'application/json' }), body: content }
  );
  return toMeta(json);
};

const list = async (creds: CloudCredentials): Promise<CloudBackupFileMeta[]> => {
  const metas: CloudBackupFileMeta[] = [];
  let url = `${GRAPH}/me/drive/special/approot/children?$top=200`;
  while (url) {
    const json = await fetchJson(url, { headers: bearerHeaders(creds) });
    metas.push(
      ...(json.value || [])
        .filter((entry: any) => entry.file && entry.name.endsWith('.json'))
        .map(toMeta)
    );
    url = json['@odata.nextLink'] || '';
  }
  return metas;
};

const download = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<string> =>
  fetchText(`${GRAPH}/me/drive/items/${file.id}/content`, { headers: bearerHeaders(creds) });

const remove = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<void> => {
  await fetchText(`${GRAPH}/me/drive/items/${file.id}`, { method: 'DELETE', headers: bearerHeaders(creds) });
};

export const oneDriveProvider: CloudProvider = {
  id: 'oneDrive',
  connect,
  ensureValidToken,
  upload,
  list,
  download,
  delete: remove,
};
