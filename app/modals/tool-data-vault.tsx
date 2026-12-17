import React, { useState, useEffect, useCallback } from 'react';
import { View, Text, StyleSheet, ScrollView, TouchableOpacity, ActivityIndicator, Switch, Platform } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import { useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { AmbientBackground } from '../../components/AmbientBackground';
import { exportDatabaseBackup, importDatabaseBackup, importEncryptedPayload, exportSpendingCSV } from '../../utils/backupRestore';
import { ImportResult } from '../../utils/importData';
import { MasterPasswordModal } from '../../components/MasterPasswordModal';
import { BackupFileRow } from '../../components/backup/BackupFileRow';
import { RestoreModePopup } from '../../components/backup/RestoreModePopup';
import {
  createVaultSnapshot,
  listVaultSnapshots,
  restoreVaultSnapshot,
  deleteVaultSnapshot,
  shareVaultSnapshot,
  pickPublicBackupFolder,
  getPublicBackupFolderInfo,
  clearPublicBackupFolder,
  exportSnapshotToPhoneFolder,
  VaultSnapshotItem,
} from '../../utils/vaultSnapshots';
import { storage } from '../../storage/mmkv';
import { STORAGE_KEYS } from '../../storage/keys';
import { AppPopup } from '../../components/AppPopup';

const formatRestoreCounts = (res: ImportResult): string => {
  const parts: string[] = [];
  if ((res.accountsCount || 0) > 0) parts.push(`Banks: ${res.accountsCount}`);
  if ((res.accountTransactionsCount || 0) > 0) parts.push(`Passbook Txs: ${res.accountTransactionsCount}`);
  if (res.spendingCount > 0) parts.push(`Expenses: ${res.spendingCount}`);
  if (res.debtsCount > 0) parts.push(`Debts: ${res.debtsCount}`);
  if (res.creditsCount > 0) parts.push(`Credits: ${res.creditsCount}`);
  if (res.subscriptionsCount > 0) parts.push(`Subscriptions: ${res.subscriptionsCount}`);
  if ((res.incomeCount || 0) > 0) parts.push(`Income: ${res.incomeCount}`);
  if (res.categoriesCount > 0) parts.push(`Categories: ${res.categoriesCount}`);
  if (res.settingsRestored) parts.push('App Settings Restored');
  return parts.length > 0 ? parts.join(' · ') : 'All data is already up to date.';
};

export default function DataVaultToolScreen() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();

  const [loading, setLoading] = useState(false);
  const [autoSnapshotEnabled, setAutoSnapshotEnabled] = useState(true);
  const [snapshots, setSnapshots] = useState<VaultSnapshotItem[]>([]);
  const [publicFolder, setPublicFolder] = useState<{ uri: string | null; name: string | null }>({ uri: null, name: null });

  const [encryptedBackupsEnabled, setEncryptedBackupsEnabled] = useState(false);
  const [hasMasterPassword, setHasMasterPassword] = useState(false);
  const [showPasswordModal, setShowPasswordModal] = useState(false);
  const [passwordModalMode, setPasswordModalMode] = useState<'setup' | 'decrypt'>('setup');
  const [passwordModalError, setPasswordModalError] = useState('');
  const [pendingDecryptTarget, setPendingDecryptTarget] = useState<{
    type: 'snapshot' | 'external';
    pathOrContent: string;
    mode: 'merge' | 'replace';
  } | null>(null);
  const [restoreTargetSnapshot, setRestoreTargetSnapshot] = useState<VaultSnapshotItem | null>(null);

  const [popupConfig, setPopupConfig] = useState<any>(null);
  const showPopup = (config: any) => setPopupConfig(config);
  const closePopup = () => setPopupConfig(null);

  const loadVaultData = useCallback(async () => {
    try {
      const enabledRaw = await storage.getString(STORAGE_KEYS.AUTO_SNAPSHOT_ENABLED);
      setAutoSnapshotEnabled(enabledRaw === null ? true : enabledRaw === 'true');

      const folderInfo = await getPublicBackupFolderInfo();
      setPublicFolder(folderInfo);

      const encRaw = await storage.getString(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED);
      setEncryptedBackupsEnabled(encRaw === 'true');
      const pass = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
      setHasMasterPassword(Boolean(pass && pass.length >= 6));

      const list = await listVaultSnapshots();
      setSnapshots(list);
    } catch (err) {
      console.warn('Error loading vault data:', err);
    }
  }, []);

  useEffect(() => {
    loadVaultData();
  }, [loadVaultData]);

  const handleToggleAutoSnapshot = async (value: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    setAutoSnapshotEnabled(value);
    await storage.set(STORAGE_KEYS.AUTO_SNAPSHOT_ENABLED, value ? 'true' : 'false');
  };

  const handlePickFolder = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    if (Platform.OS !== 'android') {
      showPopup({
        title: 'Device Folder Export',
        message: 'On iOS, backup files can be saved directly via the Share button into the Files app.',
        icon: 'information-circle-outline',
        iconColor: colors.accent.blue,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
      return;
    }

    const result = await pickPublicBackupFolder();
    if (result.granted && result.folderName) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      await loadVaultData();
      showPopup({
        title: 'Device Folder Linked',
        message: `Linked folder: "${result.folderName}". Future snapshots will also copy into this folder on your phone storage.`,
        icon: 'folder-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else if (result.error && result.error !== 'Folder selection was cancelled or permission was denied.') {
      showPopup({
        title: 'Folder Selection Failed',
        message: result.error,
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleClearFolder = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    await clearPublicBackupFolder();
    await loadVaultData();
  };

  const handleCreateSnapshotNow = async () => {
    setLoading(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    const result = await createVaultSnapshot('manual');
    setLoading(false);

    if (result.success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      await loadVaultData();
      const folderNote = result.publicSaved
        ? `\n\nAlso copied to linked device folder: ${publicFolder.name || 'Phone Storage'}.`
        : result.publicFolderError
        ? `\n\nSaved to app vault. Linked device folder permission expired; please re-link if needed.`
        : `\n\nSaved in on-device app vault.`;

      showPopup({
        title: 'Local Snapshot Created',
        message: `Snapshot saved safely.\n\nFile: ${result.fileName}${folderNote}`,
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Snapshot Failed',
        message: result.error || 'Could not create vault snapshot file.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleSaveSnapshotToPhone = async (snapshot: VaultSnapshotItem) => {
    setLoading(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    const result = await exportSnapshotToPhoneFolder(snapshot.filePath, snapshot.fileName);
    setLoading(false);

    if (result.success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      await loadVaultData();
      showPopup({
        title: 'Saved to Device Folder',
        message: `"${snapshot.fileName}" is now saved in your selected phone folder.`,
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else if (result.error && result.error !== 'No folder selected.') {
      showPopup({
        title: 'Export Failed',
        message: result.error,
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleSaveAllToPhone = async () => {
    if (snapshots.length === 0) return;
    setLoading(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);

    let savedCount = 0;
    for (const snap of snapshots) {
      const res = await exportSnapshotToPhoneFolder(snap.filePath, snap.fileName);
      if (res.success) savedCount++;
    }
    setLoading(false);

    if (savedCount > 0) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Export Complete',
        message: `Saved ${savedCount} snapshot(s) to your linked device folder.`,
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    }
  };

  const handleToggleEncryption = async (value: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    if (value && !hasMasterPassword) {
      setPasswordModalMode('setup');
      setPasswordModalError('');
      setShowPasswordModal(true);
      return;
    }
    setEncryptedBackupsEnabled(value);
    await storage.set(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED, value ? 'true' : 'false');
  };

  const handleSaveMasterPassword = async (pass: string) => {
    await storage.set(STORAGE_KEYS.BACKUP_MASTER_PASSWORD, pass);
    await storage.set(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED, 'true');
    setHasMasterPassword(true);
    setEncryptedBackupsEnabled(true);
    setShowPasswordModal(false);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    showPopup({
      title: 'AES-256 Encryption Active',
      message: 'All new local snapshots, JSON exports, and cloud backups will now be encrypted with your master password.',
      icon: 'shield-checkmark-outline',
      iconColor: colors.accent.green,
      confirmText: 'Done',
      onConfirm: closePopup,
    });
  };

  const handleDisableMasterPassword = async () => {
    await storage.set(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED, 'false');
    await storage.delete(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
    setHasMasterPassword(false);
    setEncryptedBackupsEnabled(false);
    setShowPasswordModal(false);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
  };

  const handlePasswordSubmit = async (password: string) => {
    if (passwordModalMode === 'setup') {
      await handleSaveMasterPassword(password);
      return;
    }

    if (!pendingDecryptTarget) return;
    setLoading(true);
    let result: ImportResult;
    if (pendingDecryptTarget.type === 'snapshot') {
      result = await restoreVaultSnapshot(
        pendingDecryptTarget.pathOrContent,
        pendingDecryptTarget.mode,
        password
      );
    } else {
      result = await importEncryptedPayload(
        pendingDecryptTarget.pathOrContent,
        password,
        pendingDecryptTarget.mode
      );
    }
    setLoading(false);

    if (result.success) {
      setShowPasswordModal(false);
      setPendingDecryptTarget(null);
      setPasswordModalError('');
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Vault Restored',
        message: formatRestoreCounts(result),
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
      await loadVaultData();
    } else {
      setPasswordModalError('Incorrect password or corrupted payload. Please try again.');
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
    }
  };

  const handleExecuteSnapshotRestore = async (mode: 'merge' | 'replace') => {
    const snapshot = restoreTargetSnapshot;
    setRestoreTargetSnapshot(null);
    if (!snapshot) return;

    setLoading(true);
    const result = await restoreVaultSnapshot(snapshot.filePath, mode);
    setLoading(false);

    if (result.isEncrypted && result.error === 'ENCRYPTED_VAULT_PASSWORD_REQUIRED') {
      setPendingDecryptTarget({ type: 'snapshot', pathOrContent: snapshot.filePath, mode });
      setPasswordModalMode('decrypt');
      setPasswordModalError('');
      setShowPasswordModal(true);
      return;
    }

    if (result.success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Vault Restored',
        message: formatRestoreCounts(result),
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
      await loadVaultData();
    } else {
      showPopup({
        title: 'Restore Failed',
        message: result.error || 'Could not restore snapshot data.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleShareSnapshot = async (snapshot: VaultSnapshotItem) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    await shareVaultSnapshot(snapshot.filePath, snapshot.fileName);
  };

  const handleDeleteSnapshot = (snapshot: VaultSnapshotItem) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    showPopup({
      title: 'Delete Local Snapshot?',
      message: `Permanently delete ${snapshot.fileName} from app storage?`,
      icon: 'trash-outline',
      iconColor: colors.accent.red,
      cancelText: 'Cancel',
      confirmText: 'Delete',
      isDestructive: true,
      onCancel: closePopup,
      onConfirm: async () => {
        closePopup();
        setLoading(true);
        await deleteVaultSnapshot(snapshot.filePath);
        await loadVaultData();
        setLoading(false);
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      },
    });
  };

  const handleExportJSON = async () => {
    setLoading(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    const success = await exportDatabaseBackup();
    setLoading(false);
    if (success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      await loadVaultData();
    } else {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Export Failed',
        message: 'Could not export JSON backup file.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleImportExternalJSON = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    setLoading(true);
    const result = await importDatabaseBackup('merge');
    setLoading(false);

    if (result.isEncrypted && result.encryptedContent) {
      setPendingDecryptTarget({ type: 'external', pathOrContent: result.encryptedContent, mode: 'merge' });
      setPasswordModalMode('decrypt');
      setPasswordModalError('');
      setShowPasswordModal(true);
      return;
    }

    if (result.success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Backup Imported',
        message: formatRestoreCounts(result),
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
      await loadVaultData();
    } else if (!result.cancelled && result.error) {
      showPopup({
        title: 'Import Failed',
        message: result.error,
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleExportCSV = async () => {
    setLoading(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);

    let entries: any[] = [];
    let currencyCode = 'INR';
    try {
      const rawSpending = await storage.getString(STORAGE_KEYS.DAILY_SPENDING);
      if (rawSpending) entries = JSON.parse(rawSpending);
      const savedCurrency = await storage.getString(STORAGE_KEYS.CURRENCY);
      if (savedCurrency) currencyCode = savedCurrency;
    } catch {}

    const success = await exportSpendingCSV(entries, currencyCode);
    setLoading(false);

    if (success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    } else {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Export Failed',
        message: 'Unable to generate CSV spreadsheet.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const formatSnapshotDate = (isoStr: string) => {
    try {
      const d = new Date(isoStr);
      if (isNaN(d.getTime())) return isoStr;
      return d.toLocaleString('en-IN', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
        hour12: true,
      });
    } catch {
      return isoStr;
    }
  };

  return (
    <SafeAreaView style={styles.container}>
      <AmbientBackground />

      <View style={styles.header}>
        <TouchableOpacity onPress={() => router.back()} style={styles.closeBtn}>
          <Ionicons name="arrow-back" size={22} color={colors.text.secondary} />
        </TouchableOpacity>
        <View style={styles.titleWrap}>
          <Text style={styles.title}>Local Data Vault</Text>
          <Text style={styles.subtitle}>On-device snapshots, device folder & AES-256 encryption</Text>
        </View>
      </View>

      <ScrollView contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        {loading && (
          <View style={styles.loadingBox}>
            <ActivityIndicator size="small" color={colors.accent.blue} />
            <Text style={styles.loadingText}>Processing vault operation...</Text>
          </View>
        )}

        <TouchableOpacity
          style={styles.cloudShortcutCard}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            router.replace('/modals/cloud-backup');
          }}
          activeOpacity={0.8}
        >
          <View style={[styles.scheduledIconBox, { backgroundColor: 'rgba(59, 130, 246, 0.14)' }]}>
            <Ionicons name="logo-google" size={20} color={colors.accent.blue} />
          </View>
          <View style={{ flex: 1 }}>
            <Text style={styles.scheduledTitle}>Google Drive & Cloud Backup</Text>
            <Text style={styles.scheduledDesc}>
              Sync encrypted backups directly to your Google Drive or WebDAV account
            </Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
        </TouchableOpacity>

        <Text style={styles.sectionLabel}>ENCRYPTED BACKUP VAULT</Text>
        <View style={styles.scheduledCard}>
          <View style={styles.scheduledHeader}>
            <View style={[styles.scheduledIconBox, { backgroundColor: 'rgba(16, 185, 129, 0.14)' }]}>
              <Ionicons name="lock-closed-outline" size={20} color={colors.accent.green} />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={styles.scheduledTitle}>AES-256-GCM Master Password</Text>
              <Text style={styles.scheduledDesc}>
                Encrypts all local snapshots, exported JSON files, and cloud backups with PBKDF2 (100,000 rounds).
              </Text>
            </View>
            <Switch
              value={encryptedBackupsEnabled}
              onValueChange={handleToggleEncryption}
              trackColor={{ false: isDark ? 'rgba(255,255,255,0.1)' : '#E2E8F0', true: colors.accent.green }}
              thumbColor="#FFFFFF"
            />
          </View>

          <View
            style={[
              styles.statusBadge,
              {
                backgroundColor: encryptedBackupsEnabled
                  ? 'rgba(16, 185, 129, 0.14)'
                  : isDark
                  ? 'rgba(255,255,255,0.06)'
                  : 'rgba(0,0,0,0.04)',
              },
            ]}
          >
            <Ionicons
              name={encryptedBackupsEnabled ? 'shield-checkmark' : 'shield-outline'}
              size={13}
              color={encryptedBackupsEnabled ? colors.accent.green : colors.text.muted}
            />
            <Text
              style={[
                styles.statusBadgeText,
                { color: encryptedBackupsEnabled ? colors.accent.green : colors.text.muted },
              ]}
            >
              {encryptedBackupsEnabled ? 'AES-256 Encryption Active' : 'Unencrypted Standard JSON'}
            </Text>
          </View>

          <TouchableOpacity
            style={styles.configPasswordBtn}
            onPress={() => {
              setPasswordModalMode('setup');
              setPasswordModalError('');
              setShowPasswordModal(true);
            }}
            activeOpacity={0.8}
          >
            <Ionicons name="key-outline" size={15} color={colors.accent.blue} />
            <Text style={styles.configPasswordBtnText}>
              {hasMasterPassword ? 'Change Master Password' : 'Set Master Password'}
            </Text>
          </TouchableOpacity>
        </View>

        <Text style={styles.sectionLabel}>DEVICE FOLDER MIRROR (ANDROID SAF)</Text>
        <View style={styles.scheduledCard}>
          <View style={styles.scheduledHeader}>
            <View style={[styles.scheduledIconBox, { backgroundColor: 'rgba(59, 130, 246, 0.14)' }]}>
              <Ionicons name="folder-open-outline" size={20} color={colors.accent.blue} />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={styles.scheduledTitle}>Device Folder Copy</Text>
              <Text style={styles.scheduledDesc}>
                Optionally mirror local snapshots to a chosen phone folder in Files so backups remain accessible outside the app.
              </Text>
            </View>
          </View>

          <View
            style={[
              styles.statusBadge,
              {
                backgroundColor: publicFolder.name
                  ? 'rgba(16, 185, 129, 0.14)'
                  : isDark
                  ? 'rgba(255,255,255,0.06)'
                  : 'rgba(0,0,0,0.04)',
              },
            ]}
          >
            <Ionicons
              name={publicFolder.name ? 'checkmark-circle' : 'folder-outline'}
              size={13}
              color={publicFolder.name ? colors.accent.green : colors.text.muted}
            />
            <Text
              style={[
                styles.statusBadgeText,
                { color: publicFolder.name ? colors.accent.green : colors.text.muted },
              ]}
            >
              {publicFolder.name ? `Linked Folder: ${publicFolder.name}` : 'App Vault Storage Only'}
            </Text>
          </View>

          <View style={styles.folderBtnRow}>
            <TouchableOpacity style={styles.folderPickerBtn} onPress={handlePickFolder} activeOpacity={0.8}>
              <Ionicons name="folder-open-outline" size={15} color={colors.accent.blue} />
              <Text style={styles.folderPickerBtnText}>
                {publicFolder.name ? 'Change Folder' : 'Select Device Folder'}
              </Text>
            </TouchableOpacity>

            <TouchableOpacity style={styles.importFileBtn} onPress={handleImportExternalJSON} activeOpacity={0.8}>
              <Ionicons name="download-outline" size={15} color={colors.accent.green} />
              <Text style={styles.importFileBtnText}>Import JSON</Text>
            </TouchableOpacity>

            {publicFolder.name ? (
              <TouchableOpacity style={styles.clearFolderBtn} onPress={handleClearFolder} activeOpacity={0.8}>
                <Ionicons name="close-circle-outline" size={15} color={colors.text.muted} />
                <Text style={styles.clearFolderBtnText}>Reset</Text>
              </TouchableOpacity>
            ) : null}
          </View>
        </View>

        <Text style={styles.sectionLabel}>DAILY LOCAL SNAPSHOTS</Text>
        <View style={styles.scheduledCard}>
          <View style={styles.scheduledHeader}>
            <View style={styles.scheduledIconBox}>
              <Ionicons name="timer-outline" size={20} color={colors.accent.purple} />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={styles.scheduledTitle}>Auto-Snapshot Schedule</Text>
              <Text style={styles.scheduledDesc}>
                Automatically saves daily snapshots at night or on next open only when your data changes, including receipts, card photos, and settings.
              </Text>
            </View>
            <Switch
              value={autoSnapshotEnabled}
              onValueChange={handleToggleAutoSnapshot}
              trackColor={{ false: isDark ? 'rgba(255,255,255,0.1)' : '#E2E8F0', true: colors.accent.purple }}
              thumbColor="#FFFFFF"
            />
          </View>

          <TouchableOpacity
            style={styles.snapshotNowBtn}
            onPress={handleCreateSnapshotNow}
            disabled={loading}
            activeOpacity={0.8}
          >
            <Ionicons name="save-outline" size={17} color="#FFFFFF" />
            <Text style={styles.snapshotNowText}>Create Local Snapshot Now</Text>
          </TouchableOpacity>
        </View>

        <View style={styles.historyHeaderRow}>
          <Text style={styles.sectionLabel}>SAVED LOCAL SNAPSHOTS ({snapshots.length})</Text>
          {snapshots.length > 0 && (
            <TouchableOpacity onPress={handleSaveAllToPhone} activeOpacity={0.7}>
              <Text style={styles.exportAllLink}>Copy All to Folder</Text>
            </TouchableOpacity>
          )}
        </View>

        {snapshots.length === 0 ? (
          <View style={styles.emptySnapshotCard}>
            <Ionicons name="archive-outline" size={30} color={colors.text.muted} />
            <Text style={styles.emptySnapshotTitle}>No Local Snapshots Yet</Text>
            <Text style={styles.emptySnapshotDesc}>
              Tap "Create Local Snapshot Now" to save an offline backup inside your vault.
            </Text>
          </View>
        ) : (
          <View style={styles.snapshotList}>
            {snapshots.map((item) => {
              const subtitle = item.isEncrypted
                ? `${item.fileName} · ${item.sizeFormatted}`
                : `${item.metadata.totalRecords} records (${item.metadata.dailySpending} expenses · ${item.metadata.debts + item.metadata.credits} debts · ${item.metadata.subscriptions} subs) · ${item.sizeFormatted}`;

              return (
                <BackupFileRow
                  key={item.id}
                  title={formatSnapshotDate(item.createdAt)}
                  subtitle={subtitle}
                  badgeText={item.metadata.triggerType === 'auto' ? 'Auto' : 'Manual'}
                  badgeColor={
                    item.metadata.triggerType === 'auto' ? colors.accent.purple : colors.accent.blue
                  }
                  isEncrypted={item.isEncrypted}
                  isAuto={item.metadata.triggerType === 'auto'}
                  disabled={loading}
                  onRestore={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    setRestoreTargetSnapshot(item);
                  }}
                  onSaveToPhone={() => handleSaveSnapshotToPhone(item)}
                  onShare={() => handleShareSnapshot(item)}
                  onDelete={() => handleDeleteSnapshot(item)}
                />
              );
            })}
          </View>
        )}

        <Text style={[styles.sectionLabel, { marginTop: 18 }]}>MANUAL PORTABILITY</Text>

        <TouchableOpacity style={styles.actionCard} onPress={handleExportJSON} activeOpacity={0.8} disabled={loading}>
          <View style={[styles.actionIconBox, { backgroundColor: 'rgba(59, 130, 246, 0.14)' }]}>
            <Ionicons name="share-outline" size={20} color={colors.accent.blue} />
          </View>
          <View style={styles.actionMeta}>
            <Text style={styles.actionTitle}>Export Full Backup (.json)</Text>
            <Text style={styles.actionDesc}>Share or save complete database including receipt images and settings.</Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
        </TouchableOpacity>

        <TouchableOpacity style={styles.actionCard} onPress={handleImportExternalJSON} activeOpacity={0.8} disabled={loading}>
          <View style={[styles.actionIconBox, { backgroundColor: 'rgba(16, 185, 129, 0.14)' }]}>
            <Ionicons name="document-outline" size={20} color={colors.accent.green} />
          </View>
          <View style={styles.actionMeta}>
            <Text style={styles.actionTitle}>Import Backup File (.json)</Text>
            <Text style={styles.actionDesc}>Select an exported standard or AES-256 encrypted JSON backup file.</Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
        </TouchableOpacity>

        <TouchableOpacity style={styles.actionCard} onPress={handleExportCSV} activeOpacity={0.8} disabled={loading}>
          <View style={[styles.actionIconBox, { backgroundColor: 'rgba(245, 158, 11, 0.14)' }]}>
            <Ionicons name="stats-chart-outline" size={20} color={colors.accent.amber} />
          </View>
          <View style={styles.actionMeta}>
            <Text style={styles.actionTitle}>Export Spending Spreadsheet (.csv)</Text>
            <Text style={styles.actionDesc}>Generate spreadsheet file for Excel or LibreOffice Calc.</Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
        </TouchableOpacity>

        <View style={styles.privacyCard}>
          <Ionicons name="lock-closed-outline" size={17} color={colors.accent.blue} />
          <Text style={styles.privacyText}>
            Local vault snapshots remain strictly on your device unless you explicitly enable Cloud Backup or export a file.
          </Text>
        </View>
      </ScrollView>

      <RestoreModePopup
        visible={!!restoreTargetSnapshot}
        fileName={restoreTargetSnapshot?.fileName || ''}
        onMerge={() => handleExecuteSnapshotRestore('merge')}
        onReplace={() => handleExecuteSnapshotRestore('replace')}
        onCancel={() => setRestoreTargetSnapshot(null)}
      />

      <AppPopup
        visible={!!popupConfig}
        title={popupConfig?.title || ''}
        message={popupConfig?.message || ''}
        icon={popupConfig?.icon}
        iconColor={popupConfig?.iconColor}
        confirmText={popupConfig?.confirmText || 'OK'}
        cancelText={popupConfig?.cancelText}
        isDestructive={popupConfig?.isDestructive || false}
        onConfirm={popupConfig?.onConfirm || closePopup}
        onCancel={popupConfig?.onCancel || closePopup}
      />

      <MasterPasswordModal
        visible={showPasswordModal}
        mode={passwordModalMode}
        hasExistingPassword={hasMasterPassword}
        error={passwordModalError}
        onClose={() => {
          setShowPasswordModal(false);
          setPendingDecryptTarget(null);
          setPasswordModalError('');
        }}
        onSubmit={handlePasswordSubmit}
        onDisable={passwordModalMode === 'setup' ? handleDisableMasterPassword : undefined}
      />
    </SafeAreaView>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: { flex: 1, backgroundColor: colors.background.primary },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      paddingHorizontal: 16,
      paddingTop: 8,
      paddingBottom: 10,
    },
    closeBtn: {
      width: 38,
      height: 38,
      borderRadius: 19,
      backgroundColor: colors.glass.card,
      justifyContent: 'center',
      alignItems: 'center',
    },
    titleWrap: { flex: 1 },
    title: { color: colors.text.primary, fontSize: 19, fontWeight: '800', letterSpacing: -0.3 },
    subtitle: { color: colors.text.muted, fontSize: 11, fontWeight: '500', marginTop: 1 },
    content: { padding: 16, paddingBottom: 44 },
    loadingBox: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
      backgroundColor: isDark ? 'rgba(59, 130, 246, 0.12)' : 'rgba(59, 130, 246, 0.08)',
      padding: 12,
      borderRadius: 12,
      marginBottom: 14,
    },
    loadingText: { color: colors.accent.blue, fontSize: 13, fontWeight: '600' },
    sectionLabel: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '800',
      letterSpacing: 0.9,
      marginBottom: 10,
      marginTop: 4,
    },
    cloudShortcutCard: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(59, 130, 246, 0.35)' : 'rgba(2, 132, 199, 0.25)',
      borderRadius: 16,
      padding: 14,
      marginBottom: 18,
    },
    scheduledCard: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 18,
      padding: 15,
      marginBottom: 18,
    },
    scheduledHeader: {
      flexDirection: 'row',
      alignItems: 'flex-start',
      gap: 12,
    },
    scheduledIconBox: {
      width: 40,
      height: 40,
      borderRadius: 12,
      backgroundColor: 'rgba(168, 85, 247, 0.14)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    scheduledTitle: { color: colors.text.primary, fontSize: 15, fontWeight: '700' },
    scheduledDesc: { color: colors.text.muted, fontSize: 12, lineHeight: 17, marginTop: 2 },
    statusBadge: {
      flexDirection: 'row',
      alignItems: 'center',
      alignSelf: 'flex-start',
      gap: 6,
      paddingHorizontal: 10,
      paddingVertical: 5,
      borderRadius: 8,
      marginTop: 12,
    },
    statusBadgeText: { fontSize: 11, fontWeight: '700' },
    configPasswordBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      marginTop: 12,
      paddingVertical: 10,
      borderRadius: 11,
      borderWidth: 1,
      borderColor: isDark ? 'rgba(56, 189, 248, 0.3)' : 'rgba(2, 132, 199, 0.25)',
    },
    configPasswordBtnText: { color: colors.accent.blue, fontSize: 12, fontWeight: '700' },
    folderBtnRow: {
      flexDirection: 'row',
      gap: 8,
      marginTop: 12,
      flexWrap: 'wrap',
    },
    folderPickerBtn: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingVertical: 10,
      paddingHorizontal: 12,
      borderRadius: 11,
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.12)' : 'rgba(2, 132, 199, 0.08)',
    },
    folderPickerBtnText: { color: colors.accent.blue, fontSize: 12, fontWeight: '700' },
    importFileBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingVertical: 10,
      paddingHorizontal: 14,
      borderRadius: 11,
      backgroundColor: isDark ? 'rgba(16, 185, 129, 0.12)' : 'rgba(16, 185, 129, 0.08)',
    },
    importFileBtnText: { color: colors.accent.green, fontSize: 12, fontWeight: '700' },
    clearFolderBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 4,
      paddingVertical: 10,
      paddingHorizontal: 11,
      borderRadius: 11,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : '#F1F5F9',
    },
    clearFolderBtnText: { color: colors.text.muted, fontSize: 12, fontWeight: '700' },
    snapshotNowBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 8,
      backgroundColor: colors.accent.blue,
      borderRadius: 12,
      paddingVertical: 13,
      marginTop: 14,
    },
    snapshotNowText: { color: '#FFFFFF', fontSize: 14, fontWeight: '700' },
    historyHeaderRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginBottom: 10,
    },
    exportAllLink: { color: colors.accent.blue, fontSize: 12, fontWeight: '700', marginBottom: 8 },
    emptySnapshotCard: {
      alignItems: 'center',
      gap: 6,
      paddingVertical: 26,
      paddingHorizontal: 20,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 16,
      marginBottom: 12,
    },
    emptySnapshotTitle: { color: colors.text.primary, fontSize: 14, fontWeight: '700', marginTop: 4 },
    emptySnapshotDesc: { color: colors.text.muted, fontSize: 12, textAlign: 'center', lineHeight: 17 },
    snapshotList: { marginBottom: 4 },
    actionCard: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 16,
      padding: 14,
      marginBottom: 10,
    },
    actionIconBox: {
      width: 40,
      height: 40,
      borderRadius: 12,
      justifyContent: 'center',
      alignItems: 'center',
    },
    actionMeta: { flex: 1 },
    actionTitle: { color: colors.text.primary, fontSize: 14, fontWeight: '700' },
    actionDesc: { color: colors.text.muted, fontSize: 11, fontWeight: '500', marginTop: 2, lineHeight: 15 },
    privacyCard: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.08)' : 'rgba(56, 189, 248, 0.06)',
      borderRadius: 14,
      padding: 13,
      marginTop: 8,
    },
    privacyText: { flex: 1, color: colors.text.secondary, fontSize: 11, fontWeight: '500', lineHeight: 16 },
  });
