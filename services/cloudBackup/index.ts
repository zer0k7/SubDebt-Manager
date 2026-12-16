import { Ionicons } from '@expo/vector-icons';
import { storage } from '../../storage/mmkv';
import { STORAGE_KEYS } from '../../storage/keys';
import { encryptVaultData, isEncryptedVaultPayload, decryptVaultData } from '../../utils/cryptoVault';
import { buildComprehensiveExportData } from '../../utils/exportData';
import { importDataObj, ImportResult } from '../../utils/importData';
import { providerClientIds } from './config';
import { deleteCredentials, loadCredentials, saveCredentials } from './credentials';
import { googleDriveProvider } from './providers/googleDrive';
import { dropboxProvider } from './providers/dropbox';
import { oneDriveProvider } from './providers/oneDrive';
import { webDavProvider } from './providers/webdav';
import {
  CloudBackupError,
  CloudBackupFileMeta,
  CloudBackupPasswordError,
  CloudConnection,
  CloudCredentials,
  CloudProvider,
  CloudProviderId,
  WebDavConfig,
} from './types';

const providers: Record<CloudProviderId, CloudProvider> = {
  googleDrive: googleDriveProvider,
  dropbox: dropboxProvider,
  oneDrive: oneDriveProvider,
  webdav: webDavProvider,
};

export interface CloudProviderMeta {
  id: CloudProviderId;
  name: string;
  description: string;
  icon: keyof typeof Ionicons.glyphMap;
  configured: boolean;
  requiresServerConfig: boolean;
  primary: boolean;
}

export const PROVIDER_META: CloudProviderMeta[] = [
  {
    id: 'googleDrive',
    name: 'Google Drive',
    description: 'Private app-scoped Drive vault linked to your Google account',
    icon: 'logo-google',
    configured: !!providerClientIds.googleDrive,
    requiresServerConfig: false,
    primary: true,
  },
  {
    id: 'webdav',
    name: 'WebDAV Server',
    description: 'Nextcloud, pCloud, or self-hosted WebDAV endpoint',
    icon: 'server-outline',
    configured: true,
    requiresServerConfig: true,
    primary: true,
  },
  {
    id: 'dropbox',
    name: 'Dropbox',
    description: 'Dedicated app folder inside your Dropbox account',
    icon: 'logo-dropbox',
    configured: !!providerClientIds.dropbox,
    requiresServerConfig: false,
    primary: false,
  },
  {
    id: 'oneDrive',
    name: 'OneDrive',
    description: 'Microsoft Graph app folder inside OneDrive',
    icon: 'cloud-outline',
    configured: !!providerClientIds.oneDrive,
    requiresServerConfig: false,
    primary: false,
  },
];

export const getProviderDisplayName = (providerId: CloudProviderId): string =>
  PROVIDER_META.find((p) => p.id === providerId)?.name || providerId;

const getConnection = async (): Promise<CloudConnection | null> => {
  const raw = await storage.getString(STORAGE_KEYS.CLOUD_BACKUP_CONNECTION);
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw);
    if (parsed && providers[parsed.providerId as CloudProviderId]) {
      return parsed as CloudConnection;
    }
    return null;
  } catch {
    return null;
  }
};

const saveConnection = async (connection: CloudConnection): Promise<void> => {
  await storage.set(STORAGE_KEYS.CLOUD_BACKUP_CONNECTION, JSON.stringify(connection));
};

const loadProviderCredentials = async (
  connection: CloudConnection,
  forceRefresh: boolean = false
): Promise<CloudCredentials> => {
  const creds = await loadCredentials(connection.providerId);
  if (!creds) {
    throw new CloudBackupError('Saved credentials are missing. Please reconnect your account.');
  }
  const provider = providers[connection.providerId];
  const candidate = forceRefresh ? { ...creds, expiresAt: 0 } : creds;
  const fresh = await provider.ensureValidToken(candidate);
  if (fresh !== creds) {
    await saveCredentials(connection.providerId, fresh);
  }
  return fresh;
};

const withTokenRetry = async <T>(
  connection: CloudConnection,
  operation: (creds: CloudCredentials) => Promise<T>
): Promise<T> => {
  const creds = await loadProviderCredentials(connection, false);
  try {
    return await operation(creds);
  } catch (err) {
    const message = err instanceof Error ? err.message : '';
    const isUnauthorizedStatus = err instanceof CloudBackupError && err.status === 401;
    if (isUnauthorizedStatus || message.includes('(401)') || message.toLowerCase().includes('unauthorized')) {
      const refreshed = await loadProviderCredentials(connection, true);
      return operation(refreshed);
    }
    throw err;
  }
};

const connectProvider = async (
  providerId: CloudProviderId,
  webDavConfig?: WebDavConfig
): Promise<CloudConnection> => {
  const provider = providers[providerId];
  const { creds, accountLabel } = await provider.connect(webDavConfig);
  await saveCredentials(providerId, creds);
  const connection: CloudConnection = {
    providerId,
    accountLabel,
    connectedAt: new Date().toISOString(),
  };
  await saveConnection(connection);
  const autoSetting = await storage.getString(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED);
  if (autoSetting === null) {
    await storage.set(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED, 'true');
  }
  return connection;
};

const disconnectProvider = async (): Promise<void> => {
  const connection = await getConnection();
  if (connection) {
    const provider = providers[connection.providerId];
    if (provider.disconnect) {
      await provider.disconnect();
    }
    await deleteCredentials(connection.providerId);
  }
  await storage.delete(STORAGE_KEYS.CLOUD_BACKUP_CONNECTION);
  await storage.delete(STORAGE_KEYS.CLOUD_BACKUP_LAST_BACKUP_AT);
};

const buildBackupContent = async (triggerType: 'cloud' | 'auto' = 'cloud'): Promise<string> => {
  const data = await buildComprehensiveExportData(triggerType);
  const encEnabled = (await storage.getString(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED)) === 'true';
  const masterPassword = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
  const content = JSON.stringify(data);
  if (encEnabled && masterPassword) {
    return encryptVaultData(content, masterPassword);
  }
  return content;
};

const buildBackupFileName = (triggerType: 'cloud' | 'auto' = 'cloud'): string => {
  const now = new Date();
  const yyyy = now.getFullYear();
  const mm = String(now.getMonth() + 1).padStart(2, '0');
  const dd = String(now.getDate()).padStart(2, '0');
  const hh = String(now.getHours()).padStart(2, '0');
  const min = String(now.getMinutes()).padStart(2, '0');
  const ss = String(now.getSeconds()).padStart(2, '0');
  const prefix = triggerType === 'auto' ? 'SubDebt_AutoBackup' : 'SubDebt_CloudBackup';
  return `${prefix}_${yyyy}-${mm}-${dd}_${hh}${min}${ss}.json`;
};

const backupNow = async (triggerType: 'cloud' | 'auto' = 'cloud'): Promise<CloudBackupFileMeta> => {
  const connection = await getConnection();
  if (!connection) {
    throw new CloudBackupError('No cloud account is connected');
  }
  const provider = providers[connection.providerId];
  const content = await buildBackupContent(triggerType);
  const fileName = buildBackupFileName(triggerType);
  const meta = await withTokenRetry(connection, (creds) =>
    provider.upload(creds, fileName, content)
  );
  const lastBackupAt = new Date().toISOString();
  await storage.set(STORAGE_KEYS.CLOUD_BACKUP_LAST_BACKUP_AT, lastBackupAt);
  await storage.set(STORAGE_KEYS.LAST_BACKUP, lastBackupAt);
  await saveConnection({ ...connection, lastBackupAt });
  return meta;
};

const listCloudBackups = async (): Promise<CloudBackupFileMeta[]> => {
  const connection = await getConnection();
  if (!connection) {
    throw new CloudBackupError('No cloud account is connected');
  }
  const provider = providers[connection.providerId];
  const files = await withTokenRetry(connection, (creds) => provider.list(creds));
  return files.sort((a, b) => new Date(b.modifiedAt).getTime() - new Date(a.modifiedAt).getTime());
};

const restoreEncryptedContent = async (
  encryptedContent: string,
  password: string,
  mode: 'merge' | 'replace' = 'merge'
): Promise<ImportResult> => {
  const decrypted = await decryptVaultData(encryptedContent, password);
  const data = JSON.parse(decrypted);
  return importDataObj(data, mode);
};

const restoreCloudBackup = async (
  file: CloudBackupFileMeta,
  mode: 'merge' | 'replace' = 'merge',
  password?: string
): Promise<ImportResult> => {
  const connection = await getConnection();
  if (!connection) {
    throw new CloudBackupError('No cloud account is connected');
  }
  const provider = providers[connection.providerId];
  const content = await withTokenRetry(connection, (creds) => provider.download(creds, file));

  let data: any;
  try {
    data = JSON.parse(content);
  } catch {
    throw new CloudBackupError('The downloaded backup file is corrupted');
  }

  if (isEncryptedVaultPayload(data)) {
    const storedPassword = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
    const candidatePassword = password || storedPassword;
    if (!candidatePassword) {
      throw new CloudBackupPasswordError(
        'Enter your master password to decrypt this cloud backup.',
        content
      );
    }
    try {
      const decrypted = await decryptVaultData(content, candidatePassword);
      data = JSON.parse(decrypted);
    } catch {
      throw new CloudBackupPasswordError(
        'Incorrect master password. Enter the password used when this backup was created.',
        content
      );
    }
  }

  return importDataObj(data, mode);
};

const deleteCloudBackup = async (file: CloudBackupFileMeta): Promise<void> => {
  const connection = await getConnection();
  if (!connection) {
    throw new CloudBackupError('No cloud account is connected');
  }
  const provider = providers[connection.providerId];
  await withTokenRetry(connection, (creds) => provider.delete(creds, file));
};

const isAutoCloudBackupEnabled = async (): Promise<boolean> => {
  const raw = await storage.getString(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED);
  return raw === null ? true : raw === 'true';
};

const setAutoCloudBackupEnabled = async (enabled: boolean): Promise<void> => {
  await storage.set(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED, enabled ? 'true' : 'false');
};

const runDailyCloudBackupIfDue = async (): Promise<{
  uploaded: boolean;
  providerName?: string;
}> => {
  try {
    const connection = await getConnection();
    if (!connection) return { uploaded: false };
    const enabled = await isAutoCloudBackupEnabled();
    if (!enabled) return { uploaded: false };

    const now = new Date();
    const yyyy = now.getFullYear();
    const mm = String(now.getMonth() + 1).padStart(2, '0');
    const dd = String(now.getDate()).padStart(2, '0');
    const todayStr = `${yyyy}-${mm}-${dd}`;

    const lastDate = await storage.getString(STORAGE_KEYS.LAST_CLOUD_AUTO_BACKUP_DATE);
    if (lastDate === todayStr) {
      return { uploaded: false };
    }

    await backupNow('auto');
    await storage.set(STORAGE_KEYS.LAST_CLOUD_AUTO_BACKUP_DATE, todayStr);
    return {
      uploaded: true,
      providerName: getProviderDisplayName(connection.providerId),
    };
  } catch {
    return { uploaded: false };
  }
};

export {
  backupNow,
  connectProvider,
  deleteCloudBackup,
  getConnection,
  isAutoCloudBackupEnabled,
  listCloudBackups,
  restoreCloudBackup,
  restoreEncryptedContent,
  runDailyCloudBackupIfDue,
  setAutoCloudBackupEnabled,
  disconnectProvider,
};
