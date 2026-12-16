import { useCallback, useEffect, useState } from 'react';
import {
  backupNow,
  connectProvider,
  deleteCloudBackup,
  disconnectProvider,
  getConnection,
  isAutoCloudBackupEnabled,
  listCloudBackups,
  restoreCloudBackup,
  restoreEncryptedContent,
  setAutoCloudBackupEnabled,
} from '../services/cloudBackup';
import {
  CloudBackupFileMeta,
  CloudBackupPasswordError,
  CloudConnection,
  CloudProviderId,
  WebDavConfig,
} from '../services/cloudBackup/types';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { ImportResult } from '../utils/importData';
import { subscribeVaultRestored } from '../utils/vaultEvents';

export type CloudBackupBusyState = null | 'connecting' | 'backup' | 'restore' | 'delete' | 'list';

export interface PendingEncryptedRestore {
  file: CloudBackupFileMeta;
  mode: 'merge' | 'replace';
  encryptedContent: string;
}

export const useCloudBackup = () => {
  const [connection, setConnection] = useState<CloudConnection | null>(null);
  const [backups, setBackups] = useState<CloudBackupFileMeta[]>([]);
  const [isBusy, setIsBusy] = useState<CloudBackupBusyState>(null);
  const [error, setError] = useState('');
  const [lastBackupAt, setLastBackupAt] = useState('');
  const [autoBackupEnabled, setAutoBackupEnabledState] = useState(true);
  const [pendingEncryptedRestore, setPendingEncryptedRestore] = useState<PendingEncryptedRestore | null>(null);
  const [passwordError, setPasswordError] = useState('');

  useEffect(() => {
    const syncState = async () => {
      const conn = await getConnection();
      setConnection(conn);
      const stored = await storage.getString(STORAGE_KEYS.CLOUD_BACKUP_LAST_BACKUP_AT);
      setLastBackupAt(stored || conn?.lastBackupAt || '');
      const autoEnabled = await isAutoCloudBackupEnabled();
      setAutoBackupEnabledState(autoEnabled);
    };
    syncState();
    const unsub = subscribeVaultRestored(() => {
      syncState();
    });
    return unsub;
  }, []);

  const connect = useCallback(async (providerId: CloudProviderId, webDavConfig?: WebDavConfig) => {
    setIsBusy('connecting');
    setError('');
    try {
      const conn = await connectProvider(providerId, webDavConfig);
      setConnection(conn);
      const stored = await storage.getString(STORAGE_KEYS.CLOUD_BACKUP_LAST_BACKUP_AT);
      setLastBackupAt(stored || '');
      const autoEnabled = await isAutoCloudBackupEnabled();
      setAutoBackupEnabledState(autoEnabled);
      return true;
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Connection failed');
      return false;
    } finally {
      setIsBusy(null);
    }
  }, []);

  const disconnect = useCallback(async () => {
    setIsBusy('connecting');
    setError('');
    try {
      await disconnectProvider();
      setConnection(null);
      setBackups([]);
      setLastBackupAt('');
      return true;
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Disconnect failed');
      return false;
    } finally {
      setIsBusy(null);
    }
  }, []);

  const loadBackups = useCallback(async () => {
    setIsBusy('list');
    setError('');
    try {
      const list = await listCloudBackups();
      setBackups(list);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load backups');
    } finally {
      setIsBusy(null);
    }
  }, []);

  const backup = useCallback(async () => {
    setIsBusy('backup');
    setError('');
    try {
      await backupNow('cloud');
      const stored = await storage.getString(STORAGE_KEYS.CLOUD_BACKUP_LAST_BACKUP_AT);
      setLastBackupAt(stored || '');
      const conn = await getConnection();
      setConnection(conn);
      return true;
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Backup failed');
      return false;
    } finally {
      setIsBusy(null);
    }
  }, []);

  const restore = useCallback(
    async (file: CloudBackupFileMeta, mode: 'merge' | 'replace' = 'merge'): Promise<ImportResult | null> => {
      setIsBusy('restore');
      setError('');
      setPasswordError('');
      try {
        const result = await restoreCloudBackup(file, mode);
        return result;
      } catch (e) {
        if (e instanceof CloudBackupPasswordError) {
          setPendingEncryptedRestore({
            file,
            mode,
            encryptedContent: e.encryptedContent,
          });
          setPasswordError(e.message);
          return null;
        }
        setError(e instanceof Error ? e.message : 'Restore failed');
        return null;
      } finally {
        setIsBusy(null);
      }
    },
    []
  );

  const submitEncryptedRestorePassword = useCallback(
    async (password: string): Promise<ImportResult | null> => {
      if (!pendingEncryptedRestore) return null;
      setIsBusy('restore');
      setPasswordError('');
      try {
        const result = await restoreEncryptedContent(
          pendingEncryptedRestore.encryptedContent,
          password,
          pendingEncryptedRestore.mode
        );
        setPendingEncryptedRestore(null);
        return result;
      } catch (e) {
        setPasswordError(e instanceof Error ? e.message : 'Decryption failed. Check your password.');
        return null;
      } finally {
        setIsBusy(null);
      }
    },
    [pendingEncryptedRestore]
  );

  const cancelEncryptedRestore = useCallback(() => {
    setPendingEncryptedRestore(null);
    setPasswordError('');
  }, []);

  const remove = useCallback(async (file: CloudBackupFileMeta) => {
    setIsBusy('delete');
    setError('');
    try {
      await deleteCloudBackup(file);
      setBackups((prev) => prev.filter((b) => b.id !== file.id));
      return true;
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Delete failed');
      return false;
    } finally {
      setIsBusy(null);
    }
  }, []);

  const toggleAutoBackup = useCallback(async (value: boolean) => {
    setAutoBackupEnabledState(value);
    await setAutoCloudBackupEnabled(value);
  }, []);

  return {
    connection,
    backups,
    isBusy,
    error,
    lastBackupAt,
    autoBackupEnabled,
    pendingEncryptedRestore,
    passwordError,
    connect,
    disconnect,
    loadBackups,
    backup,
    restore,
    submitEncryptedRestorePassword,
    cancelEncryptedRestore,
    remove,
    toggleAutoBackup,
    clearError: () => setError(''),
  };
};
