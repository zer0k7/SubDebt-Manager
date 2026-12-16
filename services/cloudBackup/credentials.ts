import * as SecureStore from 'expo-secure-store';
import { CloudCredentials, CloudProviderId, WebDavConfig } from './types';

const CREDENTIALS_KEY_PREFIX = 'cloud_backup_credentials_';

export const saveCredentials = async (
  providerId: CloudProviderId,
  creds: CloudCredentials
): Promise<void> => {
  await SecureStore.setItemAsync(CREDENTIALS_KEY_PREFIX + providerId, JSON.stringify(creds));
};

export const loadCredentials = async (
  providerId: CloudProviderId
): Promise<CloudCredentials | null> => {
  const raw = await SecureStore.getItemAsync(CREDENTIALS_KEY_PREFIX + providerId);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as CloudCredentials;
  } catch {
    return null;
  }
};

export const deleteCredentials = async (providerId: CloudProviderId): Promise<void> => {
  await SecureStore.deleteItemAsync(CREDENTIALS_KEY_PREFIX + providerId);
};

export const webDavConfigToCredentials = (config: WebDavConfig): CloudCredentials => ({
  serverUrl: config.serverUrl.trim(),
  username: config.username.trim(),
  password: config.password,
});
