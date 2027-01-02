import { useTheme } from '../../hooks/useTheme';
import React, { useEffect, useState } from 'react';
import {
  View,
  Text,
  StyleSheet,
  TouchableOpacity,
  ActivityIndicator,
  Switch,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { SafeAreaView } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';
import { useRouter } from 'expo-router';
import { AmbientBackground } from '../../components/AmbientBackground';
import { FormScrollView } from '../../components/FormScrollView';
import { GlassButton } from '../../components/GlassButton';
import { AppPopup } from '../../components/AppPopup';
import { MasterPasswordModal } from '../../components/MasterPasswordModal';
import { CloudProviderCard } from '../../components/backup/CloudProviderCard';
import { SubscriptionIcon } from '../../components/SubscriptionIcon';
import { BackupFileRow } from '../../components/backup/BackupFileRow';
import { RestoreModePopup } from '../../components/backup/RestoreModePopup';
import { useCloudBackup } from '../../hooks/useCloudBackup';
import { PROVIDER_META } from '../../services/cloudBackup';
import { CloudBackupFileMeta, CloudProviderId, WebDavConfig } from '../../services/cloudBackup/types';
import { ImportResult } from '../../utils/importData';
import { storage } from '../../storage/mmkv';
import { STORAGE_KEYS } from '../../storage/keys';
import { subscribeVaultRestored } from '../../utils/vaultEvents';

const formatBytes = (bytes: number): string => {
  if (!bytes || bytes <= 0) return '—';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
};

const formatDateTime = (iso: string): string => {
  if (!iso) return 'Never';
  const date = new Date(iso);
  if (isNaN(date.getTime())) return 'Never';
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
  });
};

const formatRestoreSummary = (res: ImportResult): string => {
  const parts: string[] = [];
  if ((res.accountsCount || 0) > 0) parts.push(`Banks: ${res.accountsCount}`);
  if ((res.accountTransactionsCount || 0) > 0) parts.push(`Passbook Txs: ${res.accountTransactionsCount}`);
  if ((res.walletItemsCount || 0) > 0) parts.push(`Wallet Cards: ${res.walletItemsCount}`);
  if (res.spendingCount > 0) parts.push(`Expenses: ${res.spendingCount}`);
  if (res.debtsCount > 0) parts.push(`Debts: ${res.debtsCount}`);
  if (res.creditsCount > 0) parts.push(`Credits: ${res.creditsCount}`);
  if (res.subscriptionsCount > 0) parts.push(`Subscriptions: ${res.subscriptionsCount}`);
  if ((res.incomeCount || 0) > 0) parts.push(`Income: ${res.incomeCount}`);
  if (res.categoriesCount > 0) parts.push(`Categories: ${res.categoriesCount}`);
  if (res.settingsRestored) parts.push('All App Settings Restored');
  return parts.length > 0 ? parts.join(' · ') : 'Vault synchronized and up to date.';
};

export default function CloudBackupScreen() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const {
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
    clearError,
  } = useCloudBackup();

  const [webDavExpanded, setWebDavExpanded] = useState(false);
  const [showMoreProviders, setShowMoreProviders] = useState(false);
  const [webDavUrl, setWebDavUrl] = useState('');
  const [webDavUser, setWebDavUser] = useState('');
  const [webDavPass, setWebDavPass] = useState('');
  const [encryptionActive, setEncryptionActive] = useState(false);

  const [confirmDeleteFile, setConfirmDeleteFile] = useState<CloudBackupFileMeta | null>(null);
  const [confirmDisconnect, setConfirmDisconnect] = useState(false);
  const [restoreTargetFile, setRestoreTargetFile] = useState<CloudBackupFileMeta | null>(null);
  const [restoreResult, setRestoreResult] = useState<ImportResult | null>(null);

  useEffect(() => {
    const refreshEnc = () => {
      storage.getString(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED).then((val) => {
        setEncryptionActive(val === 'true');
      });
    };
    refreshEnc();
    return subscribeVaultRestored(refreshEnc);
  }, []);

  useEffect(() => {
    if (connection) {
      loadBackups();
    }
  }, [connection?.providerId]);

  const handleConnect = async (providerId: CloudProviderId) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    if (providerId === 'webdav') {
      if (!webDavUrl.trim() || !webDavUser.trim() || !webDavPass) return;
      const config: WebDavConfig = {
        serverUrl: webDavUrl,
        username: webDavUser,
        password: webDavPass,
      };
      await connect('webdav', config);
      return;
    }
    await connect(providerId);
  };

  const handleRestoreWithMode = async (mode: 'merge' | 'replace') => {
    if (!restoreTargetFile) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    const file = restoreTargetFile;
    setRestoreTargetFile(null);
    const result = await restore(file, mode);
    if (result) setRestoreResult(result);
  };

  const handlePasswordSubmit = async (password: string) => {
    const result = await submitEncryptedRestorePassword(password);
    if (result) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      setRestoreResult(result);
    }
  };

  const primaryProviders = PROVIDER_META.filter((p) => p.primary || p.configured);
  const secondaryProviders = PROVIDER_META.filter((p) => !p.primary && !p.configured);
  const connectedMeta = connection ? PROVIDER_META.find((p) => p.id === connection.providerId) : null;

  const busyLabel =
    isBusy === 'connecting'
      ? 'Connecting account'
      : isBusy === 'backup'
      ? 'Encrypting and uploading'
      : isBusy === 'restore'
      ? 'Restoring full vault'
      : isBusy === 'delete'
      ? 'Deleting cloud file'
      : 'Syncing list';

  return (
    <SafeAreaView style={styles.container} edges={['top', 'bottom']}>
      <AmbientBackground />

      <View style={styles.header}>
        <TouchableOpacity onPress={() => router.back()} style={styles.closeBtn} activeOpacity={0.8}>
          <Ionicons name="arrow-back" size={22} color={colors.text.secondary} />
        </TouchableOpacity>
        <View style={styles.titleWrap}>
          <Text style={styles.title}>Cloud Backup</Text>
          <Text style={styles.subtitle}>Zero-server encrypted vault synchronization</Text>
        </View>
      </View>

      <FormScrollView contentContainerStyle={styles.content}>
        {error ? (
          <View style={styles.errorBanner}>
            <Ionicons name="alert-circle-outline" size={16} color={colors.accent.red} />
            <Text style={styles.errorText}>{error}</Text>
            <TouchableOpacity onPress={clearError} hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}>
              <Ionicons name="close" size={16} color={colors.accent.red} />
            </TouchableOpacity>
          </View>
        ) : null}

        {!connection ? (
          <View>
            <View style={styles.architectureCard}>
              <View style={styles.archHeader}>
                <View style={styles.archIconBox}>
                  <Ionicons name="shield-checkmark-outline" size={22} color={colors.accent.blue} />
                </View>
                <View style={{ flex: 1 }}>
                  <Text style={styles.archTitle}>Private App-Scoped Cloud</Text>
                  <Text style={styles.archSub}>
                    Syncs your banks, passbook, debts, credits, spending, receipt photos, and settings directly to your own drive.
                  </Text>
                </View>
              </View>

              <View style={styles.archPillRow}>
                <View style={styles.archPill}>
                  <Ionicons
                    name={encryptionActive ? 'lock-closed' : 'lock-open-outline'}
                    size={12}
                    color={encryptionActive ? colors.accent.green : colors.accent.amber}
                  />
                  <Text
                    style={[
                      styles.archPillText,
                      { color: encryptionActive ? colors.accent.green : colors.accent.amber },
                    ]}
                  >
                    {encryptionActive ? 'AES-256 Active' : 'Standard JSON'}
                  </Text>
                </View>
                <View style={styles.archPill}>
                  <Ionicons name="checkmark-done-outline" size={12} color={colors.accent.blue} />
                  <Text style={[styles.archPillText, { color: colors.accent.blue }]}>
                    100% Data + Settings
                  </Text>
                </View>
              </View>
            </View>

            <Text style={styles.sectionLabel}>SELECT CLOUD STORAGE</Text>
            {primaryProviders.map((meta) => (
              <CloudProviderCard
                key={meta.id}
                meta={meta}
                isBusy={isBusy === 'connecting'}
                webDavExpanded={webDavExpanded}
                onToggleWebDav={() => setWebDavExpanded((prev) => !prev)}
                webDavUrl={webDavUrl}
                webDavUser={webDavUser}
                webDavPass={webDavPass}
                onChangeWebDavUrl={setWebDavUrl}
                onChangeWebDavUser={setWebDavUser}
                onChangeWebDavPass={setWebDavPass}
                onConnect={handleConnect}
              />
            ))}

            {secondaryProviders.length > 0 ? (
              <View style={styles.moreProvidersWrap}>
                <TouchableOpacity
                  style={styles.moreProvidersToggle}
                  onPress={() => setShowMoreProviders((prev) => !prev)}
                  activeOpacity={0.75}
                >
                  <Text style={styles.moreProvidersLabel}>Additional Cloud Providers</Text>
                  <Ionicons
                    name={showMoreProviders ? 'chevron-up' : 'chevron-down'}
                    size={16}
                    color={colors.text.muted}
                  />
                </TouchableOpacity>
                {showMoreProviders
                  ? secondaryProviders.map((meta) => (
                      <CloudProviderCard
                        key={meta.id}
                        meta={meta}
                        isBusy={isBusy === 'connecting'}
                        webDavExpanded={false}
                        onToggleWebDav={() => {}}
                        webDavUrl=""
                        webDavUser=""
                        webDavPass=""
                        onChangeWebDavUrl={() => {}}
                        onChangeWebDavUser={() => {}}
                        onChangeWebDavPass={() => {}}
                        onConnect={handleConnect}
                      />
                    ))
                  : null}
              </View>
            ) : null}
          </View>
        ) : (
          <View>
            <View style={styles.connectedCard}>
              <View style={styles.connectedTop}>
                <View style={styles.connectedIconWrap}>
                  {connectedMeta && connectedMeta.id !== 'webdav' ? (
                    <SubscriptionIcon name={connectedMeta.id} size={44} />
                  ) : (
                    <Ionicons name={connectedMeta?.icon || 'cloud-done-outline'} size={22} color={colors.accent.green} />
                  )}
                </View>
                <View style={{ flex: 1 }}>
                  <View style={styles.connectedStatusRow}>
                    <View style={styles.liveDot} />
                    <Text style={styles.connectedStatusText}>CONNECTED</Text>
                  </View>
                  <Text style={styles.connectedName} numberOfLines={1}>
                    {connectedMeta?.name || connection.providerId}
                  </Text>
                  <Text style={styles.connectedAccount} numberOfLines={1}>
                    {connection.accountLabel}
                  </Text>
                </View>
                <TouchableOpacity
                  onPress={() => setConfirmDisconnect(true)}
                  style={styles.disconnectBtn}
                  disabled={!!isBusy}
                  activeOpacity={0.8}
                >
                  <Text style={styles.disconnectText}>Disconnect</Text>
                </TouchableOpacity>
              </View>

              <View style={styles.syncStatsRow}>
                <View style={styles.syncStatBox}>
                  <Text style={styles.syncStatLabel}>LAST SYNC</Text>
                  <Text style={styles.syncStatValue}>{formatDateTime(lastBackupAt)}</Text>
                </View>
                <View style={styles.syncStatDivider} />
                <View style={styles.syncStatBox}>
                  <Text style={styles.syncStatLabel}>VAULT MODE</Text>
                  <Text style={styles.syncStatValue}>
                    {encryptionActive ? 'AES-256 Encrypted' : 'Standard JSON'}
                  </Text>
                </View>
              </View>

              <GlassButton
                title={isBusy === 'backup' ? 'Uploading Snapshot...' : 'Back Up Full Vault Now'}
                onPress={async () => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
                  const ok = await backup();
                  if (ok) {
                    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
                    await loadBackups();
                  }
                }}
                variant="primary"
                disabled={!!isBusy}
              />
            </View>

            <View style={styles.autoSyncCard}>
              <View style={styles.autoSyncMeta}>
                <Text style={styles.autoSyncTitle}>Daily Auto Cloud Sync</Text>
                <Text style={styles.autoSyncSub}>
                  Runs in the background daily (around 10:00 PM or next open) only when data changes, keeps 2 latest auto snapshots, and syncs photos once without re-uploading.
                </Text>
              </View>
              <Switch
                value={autoBackupEnabled}
                onValueChange={(val) => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  toggleAutoBackup(val);
                }}
                trackColor={{
                  false: isDark ? 'rgba(255,255,255,0.12)' : '#E2E8F0',
                  true: colors.accent.green,
                }}
                thumbColor="#FFFFFF"
              />
            </View>

            <View style={styles.backupsHeaderRow}>
              <Text style={styles.sectionLabel}>CLOUD SNAPSHOTS ({backups.length})</Text>
              <TouchableOpacity
                style={styles.refreshPill}
                onPress={loadBackups}
                disabled={!!isBusy}
                activeOpacity={0.7}
              >
                <Ionicons name="refresh" size={14} color={colors.accent.blue} />
                <Text style={styles.refreshText}>Refresh</Text>
              </TouchableOpacity>
            </View>

            {isBusy === 'list' && backups.length === 0 ? (
              <View style={styles.loadingRow}>
                <ActivityIndicator size="small" color={colors.accent.blue} />
                <Text style={styles.loadingText}>{busyLabel}...</Text>
              </View>
            ) : backups.length === 0 ? (
              <View style={styles.emptyCard}>
                <Ionicons name="cloud-offline-outline" size={28} color={colors.text.muted} />
                <Text style={styles.emptyTitle}>No Cloud Backups Yet</Text>
                <Text style={styles.emptyText}>
                  Tap "Back Up Full Vault Now" to store your first encrypted snapshot in the cloud.
                </Text>
              </View>
            ) : (
              backups.map((file) => (
                <BackupFileRow
                  key={file.id}
                  title={formatDateTime(file.modifiedAt)}
                  subtitle={`${file.name} · ${formatBytes(file.size)}`}
                  badgeText={file.name.includes('AutoBackup') ? 'Auto' : 'Manual'}
                  badgeColor={
                    file.name.includes('AutoBackup') ? colors.accent.purple : colors.accent.blue
                  }
                  isAuto={file.name.includes('AutoBackup')}
                  disabled={!!isBusy}
                  onRestore={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    setRestoreTargetFile(file);
                  }}
                  onDelete={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    setConfirmDeleteFile(file);
                  }}
                />
              ))
            )}
          </View>
        )}

        <TouchableOpacity
          style={styles.localVaultLink}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            router.replace('/modals/tool-data-vault');
          }}
          activeOpacity={0.8}
        >
          <View style={styles.localVaultIcon}>
            <Ionicons name="hardware-chip-outline" size={18} color={colors.accent.purple} />
          </View>
          <View style={{ flex: 1 }}>
            <Text style={styles.localVaultTitle}>Local Data Vault & Device Folder</Text>
            <Text style={styles.localVaultSub}>
              Manage offline snapshots, CSV export, and AES-256 master password
            </Text>
          </View>
          <Ionicons name="chevron-forward" size={16} color={colors.text.muted} />
        </TouchableOpacity>
      </FormScrollView>

      {isBusy && isBusy !== 'list' ? (
        <View style={styles.busyOverlay}>
          <View style={styles.busyCard}>
            <ActivityIndicator size="large" color={colors.accent.blue} />
            <Text style={styles.busyText}>{busyLabel}...</Text>
          </View>
        </View>
      ) : null}

      <RestoreModePopup
        visible={!!restoreTargetFile}
        fileName={restoreTargetFile?.name || ''}
        onMerge={() => handleRestoreWithMode('merge')}
        onReplace={() => handleRestoreWithMode('replace')}
        onCancel={() => setRestoreTargetFile(null)}
      />

      <MasterPasswordModal
        visible={!!pendingEncryptedRestore}
        mode="decrypt"
        error={passwordError}
        onClose={cancelEncryptedRestore}
        onSubmit={handlePasswordSubmit}
      />

      <AppPopup
        visible={!!confirmDeleteFile}
        title="Delete Cloud Backup"
        message={`Permanently delete "${confirmDeleteFile?.name || ''}" from your cloud storage?`}
        icon="trash-outline"
        iconColor={colors.accent.red}
        cancelText="Cancel"
        confirmText="Delete"
        isDestructive={true}
        onCancel={() => setConfirmDeleteFile(null)}
        onConfirm={async () => {
          const file = confirmDeleteFile;
          setConfirmDeleteFile(null);
          if (file) await remove(file);
        }}
      />

      <AppPopup
        visible={confirmDisconnect}
        title="Disconnect Account"
        message="Existing backups stay safe in your cloud account. Reconnect anytime to sync or restore."
        icon="log-out-outline"
        iconColor={colors.accent.amber}
        cancelText="Cancel"
        confirmText="Disconnect"
        onCancel={() => setConfirmDisconnect(false)}
        onConfirm={async () => {
          setConfirmDisconnect(false);
          await disconnect();
        }}
      />

      <AppPopup
        visible={!!restoreResult}
        title="Restore Complete"
        message={restoreResult ? formatRestoreSummary(restoreResult) : ''}
        icon="checkmark-circle-outline"
        iconColor={colors.accent.green}
        confirmText="Done"
        onCancel={() => setRestoreResult(null)}
        onConfirm={() => setRestoreResult(null)}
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
    content: { padding: 16, paddingBottom: 42 },
    sectionLabel: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '800',
      letterSpacing: 0.9,
      marginBottom: 10,
      marginTop: 4,
    },
    errorBanner: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      backgroundColor: isDark ? 'rgba(239, 68, 68, 0.12)' : 'rgba(239, 68, 68, 0.08)',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(239, 68, 68, 0.3)' : 'rgba(239, 68, 68, 0.25)',
      borderRadius: 14,
      paddingHorizontal: 12,
      paddingVertical: 10,
      marginBottom: 14,
    },
    errorText: { flex: 1, color: colors.accent.red, fontSize: 12, fontWeight: '600' },
    architectureCard: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 18,
      padding: 15,
      marginBottom: 18,
    },
    archHeader: { flexDirection: 'row', gap: 12, alignItems: 'flex-start' },
    archIconBox: {
      width: 42,
      height: 42,
      borderRadius: 12,
      backgroundColor: 'rgba(59, 130, 246, 0.12)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    archTitle: { color: colors.text.primary, fontSize: 15, fontWeight: '800' },
    archSub: { color: colors.text.muted, fontSize: 12, fontWeight: '500', lineHeight: 17, marginTop: 3 },
    archPillRow: { flexDirection: 'row', gap: 8, marginTop: 12, flexWrap: 'wrap' },
    archPill: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 5,
      paddingHorizontal: 9,
      paddingVertical: 4,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : '#F8FAFC',
    },
    archPillText: { fontSize: 11, fontWeight: '700' },
    moreProvidersWrap: { marginTop: 4, marginBottom: 8 },
    moreProvidersToggle: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingVertical: 10,
      paddingHorizontal: 4,
    },
    moreProvidersLabel: { color: colors.text.muted, fontSize: 12, fontWeight: '700' },
    connectedCard: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(16, 185, 129, 0.35)' : 'rgba(16, 185, 129, 0.28)',
      borderRadius: 20,
      padding: 16,
      marginBottom: 12,
    },
    connectedTop: { flexDirection: 'row', alignItems: 'center', gap: 12 },
    connectedIconWrap: {
      width: 44,
      height: 44,
      borderRadius: 13,
      backgroundColor: 'rgba(16, 185, 129, 0.14)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    connectedStatusRow: { flexDirection: 'row', alignItems: 'center', gap: 5, marginBottom: 2 },
    liveDot: { width: 7, height: 7, borderRadius: 4, backgroundColor: colors.accent.green },
    connectedStatusText: { color: colors.accent.green, fontSize: 10, fontWeight: '800', letterSpacing: 0.7 },
    connectedName: { color: colors.text.primary, fontSize: 16, fontWeight: '800' },
    connectedAccount: { color: colors.text.muted, fontSize: 12, fontWeight: '500', marginTop: 1 },
    disconnectBtn: {
      borderWidth: 1,
      borderColor: 'rgba(239, 68, 68, 0.35)',
      borderRadius: 10,
      paddingHorizontal: 11,
      paddingVertical: 7,
    },
    disconnectText: { color: colors.accent.red, fontSize: 11, fontWeight: '700' },
    syncStatsRow: {
      flexDirection: 'row',
      alignItems: 'center',
      marginTop: 14,
      marginBottom: 14,
      paddingVertical: 10,
      paddingHorizontal: 12,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255,255,255,0.04)' : '#F8FAFC',
    },
    syncStatBox: { flex: 1 },
    syncStatLabel: { color: colors.text.muted, fontSize: 9, fontWeight: '800', letterSpacing: 0.7 },
    syncStatValue: { color: colors.text.primary, fontSize: 12, fontWeight: '700', marginTop: 2 },
    syncStatDivider: {
      width: 1,
      height: 24,
      backgroundColor: isDark ? 'rgba(255,255,255,0.08)' : '#E2E8F0',
      marginHorizontal: 10,
    },
    autoSyncCard: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 16,
      padding: 14,
      marginBottom: 16,
    },
    autoSyncMeta: { flex: 1 },
    autoSyncTitle: { color: colors.text.primary, fontSize: 14, fontWeight: '700' },
    autoSyncSub: { color: colors.text.muted, fontSize: 11, fontWeight: '500', marginTop: 2, lineHeight: 15 },
    backupsHeaderRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginBottom: 10,
    },
    refreshPill: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 5,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.1)' : 'rgba(2, 132, 199, 0.08)',
    },
    refreshText: { color: colors.accent.blue, fontSize: 11, fontWeight: '700' },
    loadingRow: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingVertical: 18 },
    loadingText: { color: colors.text.muted, fontSize: 13, fontWeight: '600' },
    emptyCard: {
      alignItems: 'center',
      gap: 6,
      paddingVertical: 28,
      paddingHorizontal: 20,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 16,
    },
    emptyTitle: { color: colors.text.primary, fontSize: 14, fontWeight: '700', marginTop: 4 },
    emptyText: { color: colors.text.muted, fontSize: 12, fontWeight: '500', textAlign: 'center', lineHeight: 17 },
    localVaultLink: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      marginTop: 18,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 16,
      padding: 14,
    },
    localVaultIcon: {
      width: 36,
      height: 36,
      borderRadius: 10,
      backgroundColor: 'rgba(168, 85, 247, 0.14)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    localVaultTitle: { color: colors.text.primary, fontSize: 13, fontWeight: '700' },
    localVaultSub: { color: colors.text.muted, fontSize: 11, fontWeight: '500', marginTop: 2 },
    busyOverlay: {
      ...StyleSheet.absoluteFillObject,
      backgroundColor: 'rgba(0,0,0,0.45)',
      justifyContent: 'center',
      alignItems: 'center',
      zIndex: 50,
    },
    busyCard: {
      backgroundColor: isDark ? colors.background.secondary : '#FFFFFF',
      borderRadius: 20,
      paddingVertical: 22,
      paddingHorizontal: 32,
      alignItems: 'center',
      gap: 12,
      elevation: 8,
    },
    busyText: { color: colors.text.primary, fontSize: 14, fontWeight: '700' },
  });
