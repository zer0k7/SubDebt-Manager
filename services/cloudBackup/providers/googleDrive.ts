import { Platform } from 'react-native';
import {
  GoogleSignin,
  isCancelledResponse,
  isErrorWithCode,
  isSuccessResponse,
  statusCodes,
} from '@react-native-google-signin/google-signin';
import { CloudBackupError, CloudBackupFileMeta, CloudCredentials, CloudProvider } from '../types';
import { bearerHeaders, fetchJson, fetchText, isTokenFresh } from '../http';
import { providerClientIds } from '../config';

const USERINFO_URL = 'https://www.googleapis.com/oauth2/v3/userinfo';
const UPLOAD_URL = 'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size';
const LIST_URL = 'https://www.googleapis.com/drive/v3/files';
const FILE_URL = 'https://www.googleapis.com/drive/v3/files';

const DRIVE_APPDATA_SCOPE = 'https://www.googleapis.com/auth/drive.appdata';
const TOKEN_TTL_MS = 50 * 60 * 1000;

let isConfigured = false;

const ensureConfigured = (): void => {
  if (Platform.OS === 'web') {
    throw new CloudBackupError('Google Drive native sign-in is only supported on mobile devices');
  }
  const webClientId = providerClientIds.googleDrive;
  if (!webClientId) {
    throw new CloudBackupError('Google Drive client ID is missing in this build configuration');
  }
  if (!isConfigured) {
    GoogleSignin.configure({
      webClientId,
      scopes: [DRIVE_APPDATA_SCOPE],
      offlineAccess: false,
    });
    isConfigured = true;
  }
};

const toMeta = (json: any): CloudBackupFileMeta => ({
  id: String(json.id),
  name: String(json.name),
  modifiedAt: String(json.modifiedTime || json.modifiedDateTime || ''),
  size: Number(json.size || 0),
});

const connect = async (): Promise<{ creds: CloudCredentials; accountLabel: string }> => {
  ensureConfigured();

  try {
    await GoogleSignin.hasPlayServices({ showPlayServicesUpdateDialog: true });
    const response = await GoogleSignin.signIn();

    if (isCancelledResponse(response)) {
      throw new CloudBackupError('Google sign-in was cancelled');
    }
    if (!isSuccessResponse(response)) {
      throw new CloudBackupError('Google sign-in did not complete');
    }

    const grantedScopes = response.data.scopes || [];
    if (!grantedScopes.includes(DRIVE_APPDATA_SCOPE)) {
      const scopeResponse = await GoogleSignin.addScopes({
        scopes: [DRIVE_APPDATA_SCOPE],
      });
      if (scopeResponse && isCancelledResponse(scopeResponse)) {
        throw new CloudBackupError('Google Drive access permission was declined');
      }
      if (!scopeResponse || (scopeResponse.data?.scopes && !scopeResponse.data.scopes.includes(DRIVE_APPDATA_SCOPE))) {
        throw new CloudBackupError('Google Drive app-folder permission was not granted');
      }
    }

    const tokens = await GoogleSignin.getTokens();
    if (!tokens.accessToken) {
      throw new CloudBackupError('Could not obtain Google Drive access token');
    }

    const creds: CloudCredentials = {
      accessToken: tokens.accessToken,
      expiresAt: Date.now() + TOKEN_TTL_MS,
      accountEmail: response.data.user.email || '',
    };

    if (!creds.accountEmail) {
      try {
        const info = await fetchJson(USERINFO_URL, { headers: bearerHeaders(creds) });
        creds.accountEmail = info.email || '';
      } catch {}
    }

    const accountLabel = creds.accountEmail || response.data.user.name || 'Google Account';
    return { creds, accountLabel };
  } catch (error) {
    if (error instanceof CloudBackupError) throw error;
    if (isErrorWithCode(error)) {
      if (error.code === statusCodes.SIGN_IN_CANCELLED) {
        throw new CloudBackupError('Google sign-in was cancelled');
      }
      if (error.code === statusCodes.PLAY_SERVICES_NOT_AVAILABLE) {
        throw new CloudBackupError('Google Play Services is unavailable or outdated on this device');
      }
      if (error.code === statusCodes.IN_PROGRESS) {
        throw new CloudBackupError('Google sign-in is already in progress');
      }
    }
    throw new CloudBackupError(
      error instanceof Error ? error.message : 'Unable to connect Google Drive'
    );
  }
};

const disconnect = async (): Promise<void> => {
  try {
    ensureConfigured();
    await GoogleSignin.signOut();
  } catch {}
};

const ensureValidToken = async (creds: CloudCredentials): Promise<CloudCredentials> => {
  if (isTokenFresh(creds)) return creds;
  ensureConfigured();

  try {
    if (creds.accessToken) {
      await GoogleSignin.clearCachedAccessToken(creds.accessToken).catch(() => {});
    }
    const silent = await GoogleSignin.signInSilently();
    if (silent.type === 'noSavedCredentialFound') {
      throw new CloudBackupError('Google session expired. Please reconnect your Google account.');
    }
    let tokens = await GoogleSignin.getTokens();
    if (tokens.accessToken && creds.accessToken && tokens.accessToken === creds.accessToken) {
      await GoogleSignin.clearCachedAccessToken(tokens.accessToken).catch(() => {});
      tokens = await GoogleSignin.getTokens();
    }
    if (!tokens.accessToken) {
      throw new CloudBackupError('Failed to refresh Google Drive access token');
    }
    return {
      ...creds,
      accessToken: tokens.accessToken,
      expiresAt: Date.now() + TOKEN_TTL_MS,
    };
  } catch (error) {
    if (error instanceof CloudBackupError) throw error;
    throw new CloudBackupError('Google session expired. Please reconnect your Google account.');
  }
};

const upload = async (
  creds: CloudCredentials,
  fileName: string,
  content: string
): Promise<CloudBackupFileMeta> => {
  const boundary = `SubDebtBoundary${Date.now()}`;
  const metadata = JSON.stringify({ name: fileName, parents: ['appDataFolder'] });
  const body = [
    `--${boundary}`,
    'Content-Type: application/json; charset=UTF-8',
    '',
    metadata,
    `--${boundary}`,
    'Content-Type: application/json; charset=UTF-8',
    '',
    content,
    `--${boundary}--`,
    '',
  ].join('\r\n');
  const json = await fetchJson(UPLOAD_URL, {
    method: 'POST',
    headers: bearerHeaders(creds, { 'Content-Type': `multipart/related; boundary=${boundary}` }),
    body,
  });
  return toMeta(json);
};

const list = async (creds: CloudCredentials): Promise<CloudBackupFileMeta[]> => {
  const query = encodeURIComponent("'appDataFolder' in parents and trashed=false");
  const metas: CloudBackupFileMeta[] = [];
  let pageToken = '';
  do {
    const tokenParam = pageToken ? `&pageToken=${encodeURIComponent(pageToken)}` : '';
    const json = await fetchJson(
      `${LIST_URL}?spaces=appDataFolder&q=${query}&orderBy=modifiedTime%20desc&pageSize=100&fields=nextPageToken,files(id,name,modifiedTime,size)${tokenParam}`,
      { headers: bearerHeaders(creds) }
    );
    metas.push(...(json.files || []).map(toMeta));
    pageToken = json.nextPageToken || '';
  } while (pageToken);
  return metas;
};

const download = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<string> =>
  fetchText(`${FILE_URL}/${file.id}?alt=media`, { headers: bearerHeaders(creds) });

const remove = async (creds: CloudCredentials, file: CloudBackupFileMeta): Promise<void> => {
  await fetchText(`${FILE_URL}/${file.id}`, { method: 'DELETE', headers: bearerHeaders(creds) });
};

export const googleDriveProvider: CloudProvider = {
  id: 'googleDrive',
  connect,
  disconnect,
  ensureValidToken,
  upload,
  list,
  download,
  delete: remove,
};
