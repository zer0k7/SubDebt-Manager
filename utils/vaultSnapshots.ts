import * as FileSystem from 'expo-file-system/legacy';
import * as Sharing from 'expo-sharing';
import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { buildComprehensiveExportData } from './exportData';
import { importDataObj, ImportResult } from './importData';
import { encryptVaultData, decryptVaultData, isEncryptedVaultPayload } from './cryptoVault';
import { runDailyCloudBackupIfDue } from '../services/cloudBackup';
import {
  computeVaultDataDigest,
  getLocalDateKey,
  getPreviousLocalDateKey,
  shouldRunDailyAutoBackup,
} from './backupDigest';

export const VAULT_BACKUPS_DIR = `${FileSystem.documentDirectory}vault_backups/`;
const MAX_AUTO_SNAPSHOT_RETENTION = 7;
let inFlightScheduledCheckPromise: Promise<boolean> | null = null;

export interface VaultSnapshotItem {
  id: string;
  fileName: string;
  filePath: string;
  createdAt: string;
  sizeBytes: number;
  sizeFormatted: string;
  isEncrypted: boolean;
  metadata: {
    totalRecords: number;
    subscriptions: number;
    debts: number;
    credits: number;
    dailySpending: number;
    customCategories: number;
    incomeEntries?: number;
    accounts?: number;
    accountTransactions?: number;
    walletItems?: number;
    triggerType: 'auto' | 'manual';
    schemaVersion: number;
  };
}

export const ensureVaultDirectoryExists = async (): Promise<void> => {
  try {
    const dirInfo = await FileSystem.getInfoAsync(VAULT_BACKUPS_DIR);
    if (!dirInfo.exists) {
      await FileSystem.makeDirectoryAsync(VAULT_BACKUPS_DIR, { intermediates: true });
    }
  } catch (err) {
    console.warn('Failed to create vault backups directory:', err);
  }
};

const formatBytes = (bytes: number): string => {
  if (bytes === 0) return '0 B';
  const k = 1024;
  const sizes = ['B', 'KB', 'MB', 'GB'];
  const i = Math.floor(Math.log(bytes) / Math.log(k));
  return `${parseFloat((bytes / Math.pow(k, i)).toFixed(1))} ${sizes[i]}`;
};

const parseSnapshotFileTimestamp = (fileName: string): string | null => {
  const match = fileName.match(/(\d{4})-(\d{2})-(\d{2})_(\d{2})(\d{2})(\d{2})/);
  if (!match) return null;
  const [, yyyy, mm, dd, hh, min, ss] = match;
  const parsed = new Date(`${yyyy}-${mm}-${dd}T${hh}:${min}:${ss}`);
  return isNaN(parsed.getTime()) ? null : parsed.toISOString();
};

export const pickPublicBackupFolder = async (): Promise<{
  granted: boolean;
  folderUri?: string;
  folderName?: string;
  error?: string;
}> => {
  try {
    if (Platform.OS !== 'android') {
      return { granted: false, error: 'Custom folder selection is supported on Android.' };
    }

    const permissions = await FileSystem.StorageAccessFramework.requestDirectoryPermissionsAsync();
    if (!permissions.granted || !permissions.directoryUri) {
      return { granted: false, error: 'Folder selection was cancelled or permission was denied.' };
    }

    const folderUri = permissions.directoryUri;
    const decoded = decodeURIComponent(folderUri);
    const parts = decoded.split(':');
    const folderName = parts.length > 1 ? parts[parts.length - 1] : 'Selected Storage Folder';

    await storage.set(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_URI, folderUri);
    await storage.set(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_NAME, folderName);

    return {
      granted: true,
      folderUri,
      folderName,
    };
  } catch (err) {
    console.error('Error selecting public backup folder:', err);
    return {
      granted: false,
      error: err instanceof Error ? err.message : 'Failed to select folder.',
    };
  }
};

export const getPublicBackupFolderInfo = async (): Promise<{ uri: string | null; name: string | null }> => {
  try {
    const uri = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_URI);
    const name = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_NAME);
    return { uri: uri || null, name: name || null };
  } catch {
    return { uri: null, name: null };
  }
};

export const clearPublicBackupFolder = async (): Promise<void> => {
  try {
    await storage.delete(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_URI);
    await storage.delete(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_NAME);
  } catch (err) {
    console.warn('Error clearing backup folder:', err);
  }
};

export const exportSnapshotToPhoneFolder = async (
  filePath: string,
  fileName: string
): Promise<{ success: boolean; targetUri?: string; error?: string }> => {
  try {
    if (Platform.OS === 'android') {
      let folderUri = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_URI);

      if (!folderUri) {
        const pickRes = await pickPublicBackupFolder();
        if (!pickRes.granted || !pickRes.folderUri) {
          return { success: false, error: 'No folder selected.' };
        }
        folderUri = pickRes.folderUri;
      }

      const fileContent = await FileSystem.readAsStringAsync(filePath);
      const cleanFileName = fileName.replace(/\.json$/i, '');
      const createdFileUri = await FileSystem.StorageAccessFramework.createFileAsync(
        folderUri,
        cleanFileName,
        'application/json'
      );

      await FileSystem.writeAsStringAsync(createdFileUri, fileContent, {
        encoding: FileSystem.EncodingType.UTF8,
      });

      return { success: true, targetUri: createdFileUri };
    } else {
      const isAvailable = await Sharing.isAvailableAsync();
      if (isAvailable) {
        await Sharing.shareAsync(filePath, {
          mimeType: 'application/json',
          dialogTitle: `Save Snapshot: ${fileName}`,
          UTI: 'public.json',
        });
        return { success: true };
      }
      return { success: false, error: 'Sharing not available.' };
    }
  } catch (err) {
    console.error('Failed to export snapshot to phone folder:', err);
    return {
      success: false,
      error: 'Could not write to linked folder. Please re-link your device folder.',
    };
  }
};

export const createVaultSnapshot = async (
  triggerType: 'auto' | 'manual' = 'manual',
  precomputedData?: Awaited<ReturnType<typeof buildComprehensiveExportData>>,
  precomputedDigest?: string
): Promise<{
  success: boolean;
  filePath?: string;
  fileName?: string;
  publicSaved?: boolean;
  publicFolderError?: string;
  error?: string;
}> => {
  try {
    await ensureVaultDirectoryExists();

    const exportData = precomputedData || (await buildComprehensiveExportData(triggerType));
    const dataDigest = precomputedDigest || (await computeVaultDataDigest(exportData));

    const now = new Date();
    const yyyy = now.getFullYear();
    const mm = String(now.getMonth() + 1).padStart(2, '0');
    const dd = String(now.getDate()).padStart(2, '0');
    const hh = String(now.getHours()).padStart(2, '0');
    const min = String(now.getMinutes()).padStart(2, '0');
    const ss = String(now.getSeconds()).padStart(2, '0');

    const prefix = triggerType === 'auto' ? 'SubDebt_AutoSnapshot' : 'SubDebt_Snapshot';
    const fileName = `${prefix}_${yyyy}-${mm}-${dd}_${hh}${min}${ss}.json`;
    const filePath = `${VAULT_BACKUPS_DIR}${fileName}`;

    const encEnabled = (await storage.getString(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED)) === 'true';
    const masterPassword = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);

    let jsonString = JSON.stringify(exportData, null, 2);
    if (encEnabled && masterPassword) {
      jsonString = await encryptVaultData(jsonString, masterPassword);
    }

    await FileSystem.writeAsStringAsync(filePath, jsonString, {
      encoding: FileSystem.EncodingType.UTF8,
    });

    let publicSaved = false;
    let publicFolderError: string | undefined;
    if (Platform.OS === 'android') {
      const publicFolderUri = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_URI);
      if (publicFolderUri) {
        try {
          const cleanName = fileName.replace(/\.json$/i, '');
          const createdUri = await FileSystem.StorageAccessFramework.createFileAsync(
            publicFolderUri,
            cleanName,
            'application/json'
          );
          await FileSystem.writeAsStringAsync(createdUri, jsonString, {
            encoding: FileSystem.EncodingType.UTF8,
          });
          publicSaved = true;
        } catch (pubErr) {
          publicFolderError = pubErr instanceof Error ? pubErr.message : 'Folder access revoked';
        }
      }
    }

    const todayStr = getLocalDateKey(now);
    const yesterdayStr = getPreviousLocalDateKey(now);
    await storage.set(STORAGE_KEYS.LAST_LOCAL_DATA_HASH, dataDigest);
    if (triggerType === 'auto') {
      const markerDate = now.getHours() >= 22 ? todayStr : yesterdayStr;
      await storage.set(STORAGE_KEYS.LAST_AUTO_SNAPSHOT_DATE, markerDate);
    } else {
      const existingAutoDate = await storage.getString(STORAGE_KEYS.LAST_AUTO_SNAPSHOT_DATE);
      if (!existingAutoDate) {
        await storage.set(STORAGE_KEYS.LAST_AUTO_SNAPSHOT_DATE, yesterdayStr);
      }
    }
    await storage.set(STORAGE_KEYS.LAST_BACKUP, now.toISOString());

    await enforceSnapshotRetention();

    return {
      success: true,
      filePath,
      fileName,
      publicSaved,
      publicFolderError,
    };
  } catch (error) {
    console.error('Failed to create vault snapshot:', error);
    return {
      success: false,
      error: error instanceof Error ? error.message : 'Unknown snapshot error',
    };
  }
};

export const listVaultSnapshots = async (): Promise<VaultSnapshotItem[]> => {
  try {
    await ensureVaultDirectoryExists();
    const files = await FileSystem.readDirectoryAsync(VAULT_BACKUPS_DIR);
    const jsonFiles = files.filter(
      (f) =>
        (f.startsWith('SubDebt_Snapshot_') || f.startsWith('SubDebt_AutoSnapshot_')) &&
        f.endsWith('.json')
    );

    const items: VaultSnapshotItem[] = [];

    for (const fileName of jsonFiles) {
      try {
        const filePath = `${VAULT_BACKUPS_DIR}${fileName}`;
        const fileInfo = await FileSystem.getInfoAsync(filePath);

        if (fileInfo.exists && !fileInfo.isDirectory) {
          const content = await FileSystem.readAsStringAsync(filePath);
          const data = JSON.parse(content);
          const isEncrypted = isEncryptedVaultPayload(data);
          const inferredAuto = fileName.startsWith('SubDebt_AutoSnapshot_') ? 'auto' : 'manual';
          const fallbackIso = new Date(
            fileInfo.modificationTime ? fileInfo.modificationTime * 1000 : Date.now()
          ).toISOString();
          const parsedFilenameIso = parseSnapshotFileTimestamp(fileName);

          const subs = !isEncrypted && Array.isArray(data.subscriptions) ? data.subscriptions.length : 0;
          const debts = !isEncrypted && Array.isArray(data.debts) ? data.debts.length : 0;
          const credits = !isEncrypted && Array.isArray(data.credits) ? data.credits.length : 0;
          const spending = !isEncrypted && Array.isArray(data.dailySpending) ? data.dailySpending.length : 0;
          const customCats = !isEncrypted && Array.isArray(data.customCategories) ? data.customCategories.length : 0;
          const income = !isEncrypted && Array.isArray(data.incomeEntries) ? data.incomeEntries.length : 0;
          const accounts = !isEncrypted && Array.isArray(data.accounts) ? data.accounts.length : 0;
          const accountTxs = !isEncrypted && Array.isArray(data.accountTransactions) ? data.accountTransactions.length : 0;
          const walletItems = !isEncrypted && Array.isArray(data.walletItems) ? data.walletItems.length : 0;
          const totalRecords = subs + debts + credits + spending + customCats + income + accounts + accountTxs + walletItems;

          const sizeBytes = fileInfo.size || content.length;

          items.push({
            id: fileName,
            fileName,
            filePath,
            createdAt: (!isEncrypted && data.exportedAt) || parsedFilenameIso || fallbackIso,
            sizeBytes,
            sizeFormatted: formatBytes(sizeBytes),
            isEncrypted,
            metadata: {
              totalRecords,
              subscriptions: subs,
              debts,
              credits,
              dailySpending: spending,
              customCategories: customCats,
              incomeEntries: income,
              accounts,
              accountTransactions: accountTxs,
              walletItems,
              triggerType: (!isEncrypted && data.triggerType) || inferredAuto,
              schemaVersion: (!isEncrypted && data.schemaVersion) || 6,
            },
          });
        }
      } catch (e) {
        console.warn('Could not parse snapshot file:', fileName, e);
      }
    }

    return items.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
  } catch (error) {
    console.error('Failed to list vault snapshots:', error);
    return [];
  }
};

export const restoreVaultSnapshot = async (
  filePath: string,
  mode: 'merge' | 'replace' = 'merge',
  password?: string
): Promise<ImportResult> => {
  try {
    let content = await FileSystem.readAsStringAsync(filePath);
    let data = JSON.parse(content);

    if (isEncryptedVaultPayload(data)) {
      const storedPass = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
      const candidatePass = password || storedPass;
      if (!candidatePass) {
        return {
          success: false,
          subscriptionsCount: 0,
          debtsCount: 0,
          creditsCount: 0,
          spendingCount: 0,
          categoriesCount: 0,
          incomeCount: 0,
          accountsCount: 0,
          accountTransactionsCount: 0,
          settingsRestored: false,
          isEncrypted: true,
          encryptedContent: content,
          error: 'ENCRYPTED_VAULT_PASSWORD_REQUIRED',
        };
      }
      try {
        content = await decryptVaultData(content, candidatePass);
        data = JSON.parse(content);
      } catch {
        return {
          success: false,
          subscriptionsCount: 0,
          debtsCount: 0,
          creditsCount: 0,
          spendingCount: 0,
          categoriesCount: 0,
          incomeCount: 0,
          accountsCount: 0,
          accountTransactionsCount: 0,
          settingsRestored: false,
          isEncrypted: true,
          encryptedContent: content,
          error: 'ENCRYPTED_VAULT_PASSWORD_REQUIRED',
        };
      }
    }

    return await importDataObj(data, mode);
  } catch (error) {
    return {
      success: false,
      subscriptionsCount: 0,
      debtsCount: 0,
      creditsCount: 0,
      spendingCount: 0,
      categoriesCount: 0,
      incomeCount: 0,
      accountsCount: 0,
      accountTransactionsCount: 0,
      settingsRestored: false,
      error: error instanceof Error ? error.message : 'Restore failed',
    };
  }
};

export const deleteVaultSnapshot = async (filePath: string): Promise<boolean> => {
  try {
    await FileSystem.deleteAsync(filePath, { idempotent: true });
    return true;
  } catch (error) {
    console.error('Failed to delete vault snapshot:', error);
    return false;
  }
};

export const shareVaultSnapshot = async (filePath: string, fileName: string): Promise<boolean> => {
  try {
    const isAvailable = await Sharing.isAvailableAsync();
    if (isAvailable) {
      await Sharing.shareAsync(filePath, {
        mimeType: 'application/json',
        dialogTitle: `Share Vault Snapshot: ${fileName}`,
        UTI: 'public.json',
      });
      return true;
    }
    return false;
  } catch (error) {
    console.error('Failed to share vault snapshot:', error);
    return false;
  }
};

const enforceSnapshotRetention = async (): Promise<void> => {
  try {
    const snapshots = await listVaultSnapshots();
    const autoSnapshots = snapshots.filter((item) => item.metadata.triggerType === 'auto');
    if (autoSnapshots.length > MAX_AUTO_SNAPSHOT_RETENTION) {
      const toDelete = autoSnapshots.slice(MAX_AUTO_SNAPSHOT_RETENTION);
      for (const item of toDelete) {
        await FileSystem.deleteAsync(item.filePath, { idempotent: true });
      }
    }
  } catch (err) {
    console.warn('Error enforcing snapshot retention:', err);
  }
};

export const checkAndRunScheduledSnapshot = async (): Promise<boolean> => {
  if (inFlightScheduledCheckPromise) {
    return inFlightScheduledCheckPromise;
  }

  inFlightScheduledCheckPromise = (async () => {
    try {
      const enabledRaw = await storage.getString(STORAGE_KEYS.AUTO_SNAPSHOT_ENABLED);
      const isEnabled = enabledRaw === null ? true : enabledRaw === 'true';

      const now = new Date();
      const todayStr = getLocalDateKey(now);
      const yesterdayStr = getPreviousLocalDateKey(now);
      const currentHour = now.getHours();

      let localDidRun = false;
      let publicSaved = false;
      let publicFolderName: string | null = null;

      if (isEnabled) {
        const lastDate = await storage.getString(STORAGE_KEYS.LAST_AUTO_SNAPSHOT_DATE);
        const lastLocalHash = await storage.getString(STORAGE_KEYS.LAST_LOCAL_DATA_HASH);
        const exportData = await buildComprehensiveExportData('auto');
        const currentHash = await computeVaultDataDigest(exportData);

        const localDue = shouldRunDailyAutoBackup({
          lastAutoDate: lastDate,
          todayStr,
          yesterdayStr,
          currentHour,
          currentHash,
          lastHash: lastLocalHash,
          targetHour: 22,
        });

        if (localDue) {
          publicFolderName = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_NAME);
          const result = await createVaultSnapshot('auto', exportData, currentHash);
          if (result.success) {
            localDidRun = true;
            publicSaved = !!result.publicSaved;
          }
        }
      }

      const cloudRes = await runDailyCloudBackupIfDue();

      if (cloudRes.uploaded) {
        try {
          await Notifications.scheduleNotificationAsync({
            content: {
              title: 'Cloud Backup Complete',
              body: `Daily backup synced to ${cloudRes.providerName || 'your cloud account'}.`,
              sound: false,
            },
            trigger: null,
          });
        } catch {}
      } else if (localDidRun && publicSaved) {
        try {
          await Notifications.scheduleNotificationAsync({
            content: {
              title: 'Device Folder Backup Saved',
              body: `Daily snapshot saved to ${publicFolderName || 'linked device folder'}.`,
              sound: false,
            },
            trigger: null,
          });
        } catch {}
      }

      return localDidRun || cloudRes.uploaded;
    } catch (error) {
      console.error('Error during scheduled snapshot check:', error);
      return false;
    } finally {
      inFlightScheduledCheckPromise = null;
    }
  })();

  return inFlightScheduledCheckPromise;
};
