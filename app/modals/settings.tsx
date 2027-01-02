import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Linking,
  StyleSheet,
  Text,
  TouchableOpacity,
  useWindowDimensions,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect, useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';
import Constants from 'expo-constants';

import { FormScrollView } from '../../components/FormScrollView';
import { CurrencyPicker } from '../../components/CurrencyPicker';
import { AppPopup } from '../../components/AppPopup';
import { MasterPasswordModal } from '../../components/MasterPasswordModal';
import { UpdatePrompt } from '../../components/UpdatePrompt';
import { WhatsNewModal } from '../../components/WhatsNewModal';
import { ReminderSettingsSection } from '../../components/notifications/ReminderSettingsSection';
import { SettingsAppearanceSection } from '../../components/settings/SettingsAppearanceSection';
import { SettingsSecuritySection } from '../../components/settings/SettingsSecuritySection';
import { PinModalMode, PinSetupModal } from '../../components/settings/PinSetupModal';
import { SettingsBudgetSection } from '../../components/settings/SettingsBudgetSection';
import {
  CloudConnectionSummary,
  SettingsDataSection,
} from '../../components/settings/SettingsDataSection';
import { SettingsAboutSection } from '../../components/settings/SettingsAboutSection';

import { useTheme } from '../../hooks/useTheme';
import { useAuthLock } from '../../context/AuthLockContext';
import { useCurrency } from '../../hooks/useCurrency';
import { useBudget } from '../../hooks/useBudget';
import { useSettings } from '../../context/SettingsContext';
import { storage } from '../../storage/mmkv';
import { STORAGE_KEYS } from '../../storage/keys';
import { checkForUpdate, UpdateInfo } from '../../utils/updateChecker';
import { exportAllData } from '../../utils/exportData';
import { getHomePalette } from '../../utils/homeFormat';
import { HOME_LAYOUT_BREAKPOINTS } from '../../constants/home';

const PROVIDER_NAMES: Record<string, string> = {
  googleDrive: 'Google Drive',
  dropbox: 'Dropbox',
  oneDrive: 'OneDrive',
  webdav: 'WebDAV Server',
};

const WEB_PORTAL_URL = 'https://subdebt.zer0k7lab.tech/';

export default function SettingsModal() {
  const {
    colors,
    isDark,
    mode,
    setMode,
    accentColor,
    setAccentColor,
    dynamicColorEnabled,
    dynamicColorSupported,
    setDynamicColorEnabled,
  } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: windowWidth, height: windowHeight } = useWindowDimensions();

  const isLandscape = windowWidth > windowHeight;
  const isCompact = !isLandscape && windowWidth <= HOME_LAYOUT_BREAKPOINTS.compactPhoneMax;
  const isTabletLandscape = isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletLandscapeMin;
  const isTabletPortrait = !isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletPortraitMin;
  const isPhoneLandscape =
    isLandscape &&
    windowWidth >= HOME_LAYOUT_BREAKPOINTS.phoneLandscapeMin &&
    windowWidth < HOME_LAYOUT_BREAKPOINTS.tabletLandscapeMin;

  const sidePad = isTabletLandscape ? 28 : isTabletPortrait ? 24 : isPhoneLandscape ? 20 : isCompact ? 14 : 16;
  const leftSafePad = Math.max(sidePad, insets.left + 12);
  const rightSafePad = Math.max(sidePad, insets.right + 12);
  const maxWidth = isTabletLandscape ? 1180 : isTabletPortrait ? 780 : isPhoneLandscape ? 740 : undefined;
  const sectionGap = isTabletLandscape ? 20 : isTabletPortrait ? 18 : 16;

  const {
    numberFormat,
    setNumberFormat,
    weekStartDay,
    setWeekStartDay,
    cardDensityMode,
    setCardDensityMode,
  } = useSettings();

  const { currency, setCurrency: setSelectedCurrency } = useCurrency();
  const { budget, setBudget } = useBudget();
  const {
    isLockEnabled,
    biometricEnabled,
    biometricAvailable,
    hasPin,
    lockTimeout,
    enableWithPin,
    enableWithBiometric,
    setBiometricEnabled,
    updatePin,
    removePin,
    setLockTimeout,
    disableLock,
    verifyPin,
    verifyBiometric,
    lockApp,
    refreshBiometricStatus,
  } = useAuthLock();

  const [pinModalState, setPinModalState] = useState<{
    visible: boolean;
    mode: PinModalMode;
    purpose: 'enable' | 'change' | 'disable' | 'removePin';
    title?: string;
    subtitle?: string;
  }>({ visible: false, mode: 'setup', purpose: 'enable' });

  const [showCurrencyPicker, setShowCurrencyPicker] = useState(false);
  const [budgetInput, setBudgetInput] = useState('');
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [showUpdatePrompt, setShowUpdatePrompt] = useState(false);
  const [showWhatsNew, setShowWhatsNew] = useState(false);
  const [privacyScreenEnabled, setPrivacyScreenEnabled] = useState(false);
  const [hasMasterPassword, setHasMasterPassword] = useState(false);
  const [showPasswordModal, setShowPasswordModal] = useState(false);
  const [passwordModalError, setPasswordModalError] = useState('');
  const [cloudConnection, setCloudConnection] = useState<CloudConnectionSummary | null>(null);
  const [popupVisible, setPopupVisible] = useState(false);
  const [popupConfig, setPopupConfig] = useState<{
    title?: string;
    message?: string;
    icon?: any;
    iconColor?: string;
    confirmText?: string;
    cancelText?: string;
    onConfirm?: () => void;
    onCancel?: () => void;
  }>({});

  const showPopup = useCallback((config: typeof popupConfig) => {
    setPopupConfig(config);
    setPopupVisible(true);
  }, []);

  const closePopup = useCallback(() => setPopupVisible(false), []);

  const refreshBackupStatus = useCallback(async () => {
    try {
      const masterPass = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
      setHasMasterPassword(Boolean(masterPass));

      const cloudRaw = await storage.getString(STORAGE_KEYS.CLOUD_BACKUP_CONNECTION);
      if (cloudRaw) {
        const parsed = JSON.parse(cloudRaw);
        if (parsed?.providerId) {
          setCloudConnection({
            providerName: PROVIDER_NAMES[parsed.providerId] || parsed.providerId,
            accountLabel: parsed.accountLabel || '',
            lastBackupAt: parsed.lastBackupAt || '',
          });
          return;
        }
      }
      setCloudConnection(null);
    } catch {
      setCloudConnection(null);
    }
  }, []);

  useFocusEffect(
    useCallback(() => {
      refreshBackupStatus();
      refreshBiometricStatus();
    }, [refreshBackupStatus, refreshBiometricStatus])
  );

  useEffect(() => {
    async function loadData() {
      try {
        const privVal = await storage.getString(STORAGE_KEYS.PRIVACY_SCREEN_ENABLED);
        setPrivacyScreenEnabled(privVal === 'true');
        await refreshBackupStatus();
      } catch {}
    }
    loadData();
  }, [refreshBackupStatus]);

  useEffect(() => {
    if (budget.amount > 0) {
      setBudgetInput(budget.amount.toString());
    }
  }, [budget.amount]);

  const handleTogglePrivacyScreen = async (value: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setPrivacyScreenEnabled(value);
    await storage.set(STORAGE_KEYS.PRIVACY_SCREEN_ENABLED, value ? 'true' : 'false');
  };

  const handleSaveMasterPassword = async (password: string) => {
    await storage.set(STORAGE_KEYS.BACKUP_MASTER_PASSWORD, password);
    await storage.set(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED, 'true');
    setHasMasterPassword(true);
    setShowPasswordModal(false);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    showPopup({
      title: 'Master password active',
      message:
        'AES-256 vault encryption is active. Future exports and snapshots will require this password.',
      icon: 'shield-checkmark-outline',
      iconColor: palette.pos,
      confirmText: 'Done',
      onConfirm: closePopup,
    });
  };

  const handleDisableMasterPassword = async () => {
    await storage.set(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED, 'false');
    await storage.delete(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
    setHasMasterPassword(false);
    setShowPasswordModal(false);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
  };

  const handleSaveBudget = () => {
    const amount = parseFloat(budgetInput);
    if (Number.isNaN(amount) || amount < 0) {
      showPopup({
        title: 'Invalid amount',
        message: 'Enter a valid budget amount of 0 or more.',
        icon: 'alert-circle-outline',
        iconColor: palette.neg,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
      return;
    }
    setBudget(amount);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    showPopup({
      title: 'Budget saved',
      message: 'Your monthly budget limit has been updated.',
      icon: 'checkmark-circle-outline',
      iconColor: palette.pos,
      confirmText: 'Done',
      onConfirm: closePopup,
    });
  };

  const handleCheckUpdate = async () => {
    setCheckingUpdate(true);
    try {
      const info = await checkForUpdate(true);
      if (info?.available) {
        setUpdateInfo(info);
        setShowUpdatePrompt(true);
      } else {
        showPopup({
          title: 'Up to date',
          message: 'You are using the latest version of SubDebt Manager.',
          icon: 'checkmark-circle-outline',
          iconColor: palette.pos,
          confirmText: 'OK',
          onConfirm: closePopup,
        });
      }
    } catch {
      showPopup({
        title: 'Check failed',
        message: 'Unable to check for updates. Verify your connection and try again.',
        icon: 'alert-circle-outline',
        iconColor: palette.neg,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleExportData = async () => {
    setExporting(true);
    const success = await exportAllData();
    setExporting(false);
    if (success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Export complete',
        message: 'Your encrypted JSON backup file has been exported.',
        icon: 'checkmark-circle-outline',
        iconColor: palette.pos,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Export failed',
        message: 'Could not export the backup file. Please try again.',
        icon: 'alert-circle-outline',
        iconColor: palette.neg,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const currentVersion = Constants.expoConfig?.version || '2.4.0';

  const appearanceNode = (
    <SettingsAppearanceSection
      palette={palette}
      isCompact={isCompact}
      currencyCode={currency.code}
      currencySymbol={currency.symbol}
      currencyName={currency.name}
      mode={mode}
      accentColor={accentColor}
      dynamicColorEnabled={dynamicColorEnabled}
      dynamicColorSupported={dynamicColorSupported}
      cardDensityMode={cardDensityMode}
      numberFormat={numberFormat}
      weekStartDay={weekStartDay}
      onOpenCurrencyPicker={() => setShowCurrencyPicker(true)}
      onChangeMode={setMode}
      onChangeAccent={setAccentColor}
      onToggleDynamicColor={setDynamicColorEnabled}
      onChangeDensity={setCardDensityMode}
      onChangeNumberFormat={setNumberFormat}
      onChangeWeekStart={setWeekStartDay}
    />
  );

  const handleToggleAppLock = async (next: boolean) => {
    if (next) {
      setPinModalState({
        visible: true,
        mode: 'setup',
        purpose: 'enable',
        title: 'Enable App lock',
        subtitle: 'Create a 4-digit PIN to protect SubDebt',
      });
      return;
    }

    if (hasPin) {
      setPinModalState({
        visible: true,
        mode: 'verify',
        purpose: 'disable',
        title: 'Turn off App lock',
        subtitle: 'Enter your current PIN to disable',
      });
      return;
    }

    const ok = await verifyBiometric('Confirm to turn off App lock');
    if (ok) {
      await disableLock();
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'App lock turned off',
        message: 'SubDebt will open directly without asking to unlock.',
        icon: 'lock-open-outline',
        iconColor: palette.accent,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    }
  };

  const handleEnableWithBiometric = async () => {
    const ok = await enableWithBiometric();
    if (ok) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Biometric lock active',
        message: 'You can add a 4-digit PIN anytime as a backup unlock method.',
        icon: 'finger-print-outline',
        iconColor: palette.pos,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    }
  };

  const handleToggleBiometric = async (next: boolean) => {
    const res = await setBiometricEnabled(next);
    if (!res.ok && res.error) {
      showPopup({
        title: 'Cannot update biometrics',
        message: res.error,
        icon: 'alert-circle-outline',
        iconColor: palette.warn,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handlePinModalComplete = async (pin: string) => {
    const purpose = pinModalState.purpose;
    setPinModalState((prev) => ({ ...prev, visible: false }));

    if (purpose === 'enable') {
      await enableWithPin(pin, biometricAvailable);
      showPopup({
        title: 'App lock enabled',
        message: biometricAvailable
          ? 'Both your 4-digit PIN and biometrics can unlock SubDebt.'
          : 'Your 4-digit PIN is active.',
        icon: 'shield-checkmark-outline',
        iconColor: palette.pos,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else if (purpose === 'change') {
      await updatePin(pin);
      showPopup({
        title: 'PIN updated',
        message: 'Your 4-digit PIN has been saved.',
        icon: 'checkmark-circle-outline',
        iconColor: palette.pos,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else if (purpose === 'disable') {
      await disableLock();
      showPopup({
        title: 'App lock turned off',
        message: 'SubDebt will open directly without asking to unlock.',
        icon: 'lock-open-outline',
        iconColor: palette.accent,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else if (purpose === 'removePin') {
      const res = await removePin();
      if (!res.ok && res.error) {
        showPopup({
          title: 'Cannot remove PIN',
          message: res.error,
          icon: 'alert-circle-outline',
          iconColor: palette.warn,
          confirmText: 'OK',
          onConfirm: closePopup,
        });
      }
    }
  };

  const securityNode = (
    <SettingsSecuritySection
      palette={palette}
      isCompact={isCompact}
      isLockEnabled={isLockEnabled}
      biometricEnabled={biometricEnabled}
      biometricAvailable={biometricAvailable}
      hasPin={hasPin}
      lockTimeout={lockTimeout}
      privacyScreenEnabled={privacyScreenEnabled}
      hasMasterPassword={hasMasterPassword}
      onToggleAppLock={handleToggleAppLock}
      onEnableWithBiometric={handleEnableWithBiometric}
      onToggleBiometric={handleToggleBiometric}
      onPressPin={() =>
        setPinModalState({
          visible: true,
          mode: hasPin ? 'change' : 'setup',
          purpose: hasPin ? 'change' : isLockEnabled ? 'change' : 'enable',
          title: hasPin ? 'Enter current PIN' : 'Create 4-digit PIN',
          subtitle: hasPin ? 'Verify before choosing a new PIN' : 'Used to unlock SubDebt',
        })
      }
      onRemovePin={() =>
        setPinModalState({
          visible: true,
          mode: 'verify',
          purpose: 'removePin',
          title: 'Remove PIN',
          subtitle: 'Verify your current PIN to remove it',
        })
      }
      onChangeTimeout={setLockTimeout}
      onLockNow={lockApp}
      onTogglePrivacyScreen={handleTogglePrivacyScreen}
      onOpenMasterPassword={() => {
        setPasswordModalError('');
        setShowPasswordModal(true);
      }}
    />
  );

  const budgetNode = (
    <SettingsBudgetSection
      palette={palette}
      isCompact={isCompact}
      currentBudget={budget.amount}
      currencyCode={currency.code}
      budgetInput={budgetInput}
      onChangeBudgetInput={setBudgetInput}
      onSaveBudget={handleSaveBudget}
      onOpenCategories={() => router.push('/modals/manage-categories')}
    />
  );

  const remindersNode = (
    <ReminderSettingsSection
      isCompact={isCompact}
      onShowMessage={(title, message, isError) =>
        showPopup({
          title,
          message,
          icon: isError ? 'alert-circle-outline' : 'checkmark-circle-outline',
          iconColor: isError ? palette.neg : palette.pos,
          confirmText: 'OK',
          onConfirm: closePopup,
        })
      }
    />
  );

  const dataNode = (
    <SettingsDataSection
      palette={palette}
      isCompact={isCompact}
      cloudConnection={cloudConnection}
      exporting={exporting}
      onOpenVault={() => router.push('/modals/tool-data-vault')}
      onOpenCloudBackup={() => router.push('/modals/cloud-backup')}
      onExportJson={handleExportData}
      onOpenManual={() => router.push('/modals/user-manual')}
      onOpenWebPortal={() => Linking.openURL(WEB_PORTAL_URL)}
    />
  );

  const aboutNode = (
    <SettingsAboutSection
      palette={palette}
      version={currentVersion}
      checkingUpdate={checkingUpdate}
      isCompact={isCompact}
      onOpenWhatsNew={() => setShowWhatsNew(true)}
      onCheckUpdates={handleCheckUpdate}
      onOpenWebsite={() => Linking.openURL(WEB_PORTAL_URL)}
    />
  );

  return (
    <SafeAreaView
      edges={['top', 'bottom']}
      style={[styles.container, { backgroundColor: palette.bg }]}
    >
      <FormScrollView
        contentContainerStyle={{
          paddingLeft: leftSafePad,
          paddingRight: rightSafePad,
          paddingTop: 8,
          paddingBottom: Math.max(36, insets.bottom + 20),
          alignItems: 'center',
        }}
      >
        <View style={[styles.innerWrap, { maxWidth, gap: sectionGap }]}>
          <View style={styles.headerRow}>
            <TouchableOpacity
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                router.back();
              }}
              style={[
                styles.backBtn,
                {
                  backgroundColor: palette.surface,
                  borderColor: palette.border,
                },
              ]}
              activeOpacity={0.78}
              hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
              accessibilityRole="button"
              accessibilityLabel="Close settings"
            >
              <Ionicons name="chevron-back" size={20} color={colors.text.primary} />
            </TouchableOpacity>

            <View style={styles.headerTitleWrap}>
              <Text style={[styles.headerTitle, { color: colors.text.primary }]}>Settings</Text>
              <Text style={[styles.headerSub, { color: colors.text.muted }]} numberOfLines={1}>
                v{currentVersion} · Offline preferences & vault
              </Text>
            </View>
          </View>

          {isTabletLandscape ? (
            <View style={[styles.twoCol, { gap: sectionGap }]}>
              <View style={[styles.col, { gap: sectionGap }]}>
                {appearanceNode}
                {securityNode}
                {budgetNode}
              </View>
              <View style={[styles.col, { gap: sectionGap }]}>
                {remindersNode}
                {dataNode}
                {aboutNode}
              </View>
            </View>
          ) : (
            <>
              {appearanceNode}
              {securityNode}
              {budgetNode}
              {remindersNode}
              {dataNode}
              {aboutNode}
            </>
          )}
        </View>
      </FormScrollView>

      <CurrencyPicker
        visible={showCurrencyPicker}
        onClose={() => setShowCurrencyPicker(false)}
        selectedCode={currency.code}
        onSelect={(code) => {
          setSelectedCurrency(code);
          setShowCurrencyPicker(false);
          Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
        }}
      />

      <AppPopup
        visible={popupVisible}
        title={popupConfig.title || ''}
        message={popupConfig.message || ''}
        icon={popupConfig.icon}
        iconColor={popupConfig.iconColor}
        confirmText={popupConfig.confirmText}
        cancelText={popupConfig.cancelText}
        onConfirm={popupConfig.onConfirm || closePopup}
        onCancel={popupConfig.onCancel || closePopup}
      />

      {updateInfo && (
        <UpdatePrompt
          visible={showUpdatePrompt}
          updateInfo={updateInfo}
          onDismiss={() => setShowUpdatePrompt(false)}
        />
      )}

      <WhatsNewModal visible={showWhatsNew} onDismiss={() => setShowWhatsNew(false)} />

      <MasterPasswordModal
        visible={showPasswordModal}
        mode="setup"
        onClose={() => {
          setShowPasswordModal(false);
          setPasswordModalError('');
        }}
        onSubmit={handleSaveMasterPassword}
        onDisable={handleDisableMasterPassword}
        error={passwordModalError}
        hasExistingPassword={hasMasterPassword}
      />

      <PinSetupModal
        visible={pinModalState.visible}
        mode={pinModalState.mode}
        title={pinModalState.title}
        subtitle={pinModalState.subtitle}
        onClose={() => setPinModalState((prev) => ({ ...prev, visible: false }))}
        onVerifyCurrent={verifyPin}
        onComplete={handlePinModalComplete}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  innerWrap: {
    width: '100%',
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingTop: 4,
    paddingBottom: 2,
  },
  backBtn: {
    width: 40,
    height: 40,
    borderRadius: 20,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  headerTitleWrap: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  headerTitle: {
    fontSize: 26,
    fontWeight: '800',
    letterSpacing: -0.5,
  },
  headerSub: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  twoCol: {
    flexDirection: 'row',
    alignItems: 'flex-start',
  },
  col: {
    flex: 1,
    minWidth: 0,
  },
});
