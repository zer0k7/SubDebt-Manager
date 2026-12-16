import Constants from 'expo-constants';
import { CloudProviderId } from './types';

const GOOGLE_CLIENT_ID = process.env.EXPO_PUBLIC_GOOGLE_CLIENT_ID ?? '';
const DROPBOX_APP_KEY = process.env.EXPO_PUBLIC_DROPBOX_APP_KEY ?? '';
const ONEDRIVE_CLIENT_ID = process.env.EXPO_PUBLIC_ONEDRIVE_CLIENT_ID ?? '';

const APP_SCHEME = (Constants.expoConfig?.scheme as string) || 'subdebt';

export const providerClientIds: Record<Exclude<CloudProviderId, 'webdav'>, string> = {
  googleDrive: GOOGLE_CLIENT_ID,
  dropbox: DROPBOX_APP_KEY,
  oneDrive: ONEDRIVE_CLIENT_ID,
};

export const oauthRedirectUri = `${APP_SCHEME}://oauth2redirect`;

export const googleRedirectUri = (clientId: string): string =>
  `com.googleusercontent.apps.${clientId}:oauthredirect`;
