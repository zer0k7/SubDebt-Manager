import { useTheme, ACCENT_PALETTE, AccentColor } from '../../hooks/useTheme';
import React, { useState, useEffect, useMemo, useCallback } from 'react';
import {
  View,
  Text,
  StyleSheet,
  TouchableOpacity,
  ActivityIndicator,
  TextInput,
  Switch,
  Alert,
  Image,
  Linking,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect, useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AmbientBackground } from '../../components/AmbientBackground';
import { FormScrollView } from '../../components/FormScrollView';
import { CurrencyPicker } from '../../components/CurrencyPicker';
import { AppPopup } from '../../components/AppPopup';
import { useCurrency } from '../../hooks/useCurrency';
import { useBudget } from '../../hooks/useBudget';
import { useSettings } from '../../context/SettingsContext';
import { useDailySpending } from '../../hooks/useDailySpending';
import { storage } from '../../storage/mmkv';
import { STORAGE_KEYS } from '../../storage/keys';
import { useAuthLock } from '../../context/AuthLockContext';
import { MasterPasswordModal } from '../../components/MasterPasswordModal';
import { checkForUpdate, UpdateInfo } from '../../utils/updateChecker';
import { UpdatePrompt } from '../../components/UpdatePrompt';
import { WhatsNewModal } from '../../components/WhatsNewModal';
import { exportAllData } from '../../utils/exportData';
import { exportSpendingCSV } from '../../utils/backupRestore';
import { SPENDING_CATEGORIES, getCategoryIcon } from '../../constants/categories';
import { hasBiometrics, toggleBiometricAuth } from '../../utils/authHelpers';
import {
  rescheduleDailyReminder,
  cancelAllNotifications,
  cancelDebtNotifications,
  cancelSubscriptionNotifications,
  cancelSpendingNotifications,
  cancelAccountNotifications,
} from '../../utils/notificationHelpers';
import Constants from 'expo-constants';

export default function SettingsModal() {
  const { colors, isDark, mode, setMode, accentColor, setAccentColor } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();

  const {
    numberFormat, setNumberFormat,
    dateFormat, setDateFormat,
    weekStartDay, setWeekStartDay,
    cardDensityMode, setCardDensityMode,
  } = useSettings();

  const { enableLock, disableLock, removePin } = useAuthLock();
  const { currency, setCurrency: setSelectedCurrency } = useCurrency();
  const { budget, setBudget, setCategoryLimit } = useBudget();
  const { entries: spendingEntries } = useDailySpending();

  const [showCurrencyPicker, setShowCurrencyPicker] = useState(false);
  const [biometricEnabled, setBiometricEnabled] = useState(false);
  const [biometricsSupported, setBiometricsSupported] = useState(false);
  const [pinCode, setPinCode] = useState('');
  const [showPinInput, setShowPinInput] = useState(false);

  const [dailyRemindersEnabled, setDailyRemindersEnabled] = useState(true);
  const [debtsNotifEnabled, setDebtsNotifEnabled] = useState(true);
  const [subsNotifEnabled, setSubsNotifEnabled] = useState(true);
  const [spendingNotifEnabled, setSpendingNotifEnabled] = useState(true);
  const [creditsNotifEnabled, setCreditsNotifEnabled] = useState(true);
  const [accountsNotifEnabled, setAccountsNotifEnabled] = useState(true);
  const [smartTimingEnabled, setSmartTimingEnabled] = useState(true);
  const [morningTime, setMorningTime] = useState('09:00');
  const [middayTime, setMiddayTime] = useState('14:00');

  const [budgetInput, setBudgetInput] = useState('');
  const [categoryLimitsInput, setCategoryLimitsInput] = useState<Record<string, string>>({});
  const [categoryLimitsExpanded, setCategoryLimitsExpanded] = useState(false);

  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [showUpdatePrompt, setShowUpdatePrompt] = useState(false);
  const [showWhatsNew, setShowWhatsNew] = useState(false);

  const [privacyScreenEnabled, setPrivacyScreenEnabled] = useState(false);
  const [hasMasterPassword, setHasMasterPassword] = useState(false);
  const [showPasswordModal, setShowPasswordModal] = useState(false);
  const [passwordModalError, setPasswordModalError] = useState('');
  const [cloudConnection, setCloudConnection] = useState<{ providerName: string; accountLabel: string; lastBackupAt: string } | null>(null);

  const [popupVisible, setPopupVisible] = useState(false);
  const [popupConfig, setPopupConfig] = useState<any>({});

  const showPopup = (config: any) => {
    setPopupConfig(config);
    setPopupVisible(true);
  };
  const closePopup = () => setPopupVisible(false);

  const refreshBackupStatus = useCallback(async () => {
    try {
      const masterPass = await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD);
      setHasMasterPassword(!!masterPass);

      const cloudRaw = await storage.getString(STORAGE_KEYS.CLOUD_BACKUP_CONNECTION);
      if (cloudRaw) {
        try {
          const parsed = JSON.parse(cloudRaw);
          if (parsed && parsed.providerId) {
            const names: Record<string, string> = {
              googleDrive: 'Google Drive',
              dropbox: 'Dropbox',
              oneDrive: 'OneDrive',
              webdav: 'WebDAV Server',
            };
            setCloudConnection({
              providerName: names[parsed.providerId] || parsed.providerId,
              accountLabel: parsed.accountLabel || '',
              lastBackupAt: parsed.lastBackupAt || '',
            });
            return;
          }
        } catch {}
      }
      setCloudConnection(null);
    } catch {}
  }, []);

  useFocusEffect(
    useCallback(() => {
      refreshBackupStatus();
    }, [refreshBackupStatus])
  );

  useEffect(() => {
    async function loadData() {
      try {
        const bioSupp = await hasBiometrics();
        setBiometricsSupported(bioSupp);

        const bioVal = await storage.getString(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED);
        setBiometricEnabled(bioVal === 'true');

        const savedPin = await storage.getString(STORAGE_KEYS.SECURITY_PIN_CODE);
        if (savedPin) setPinCode(savedPin);

        const notiVal = await storage.getString(STORAGE_KEYS.DAILY_REMINDER_ENABLED);
        setDailyRemindersEnabled(notiVal !== 'false');

        const dNotif = await storage.getString(STORAGE_KEYS.NOTIF_DEBTS_ENABLED);
        setDebtsNotifEnabled(dNotif !== 'false');

        const sNotif = await storage.getString(STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED);
        setSubsNotifEnabled(sNotif !== 'false');

        const spNotif = await storage.getString(STORAGE_KEYS.NOTIF_SPENDING_ENABLED);
        setSpendingNotifEnabled(spNotif !== 'false');

        const cNotif = await storage.getString(STORAGE_KEYS.NOTIF_CREDITS_ENABLED);
        setCreditsNotifEnabled(cNotif !== 'false');

        const aNotif = await storage.getString(STORAGE_KEYS.NOTIF_ACCOUNTS_ENABLED);
        setAccountsNotifEnabled(aNotif !== 'false');

        const stNotif = await storage.getString(STORAGE_KEYS.NOTIF_SMART_TIMING_ENABLED);
        setSmartTimingEnabled(stNotif !== 'false');

        const mTime = await storage.getString(STORAGE_KEYS.MORNING_REMINDER_TIME);
        if (mTime) setMorningTime(mTime);

        const dTime = await storage.getString(STORAGE_KEYS.MIDDAY_REMINDER_TIME);
        if (dTime) setMiddayTime(dTime);

        const privVal = await storage.getString(STORAGE_KEYS.PRIVACY_SCREEN_ENABLED);
        setPrivacyScreenEnabled(privVal === 'true');

        await refreshBackupStatus();

        if (budget.amount > 0) {
          setBudgetInput(budget.amount.toString());
        }

        if (budget.categoryLimits) {
          const limitsStr: Record<string, string> = {};
          Object.keys(budget.categoryLimits).forEach((cat) => {
            if (budget.categoryLimits[cat] > 0) {
              limitsStr[cat] = budget.categoryLimits[cat].toString();
            }
          });
          setCategoryLimitsInput(limitsStr);
        }
      } catch {}
    }
    loadData();
  }, [budget, refreshBackupStatus]);

  // Handlers
  const handleToggleBiometrics = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    const newVal = !biometricEnabled;
    if (newVal) {
      const success = await toggleBiometricAuth(true);
      await enableLock(pinCode || undefined);
      setBiometricEnabled(true);
    } else {
      await disableLock();
      setBiometricEnabled(false);
      setPinCode('');
      setShowPinInput(false);
    }
  };

  const handleSavePin = async () => {
    if (pinCode.length !== 4 || isNaN(Number(pinCode))) {
      showPopup({
        title: 'Invalid PIN',
        message: 'Please enter a 4-digit numeric PIN code.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
      return;
    }
    await enableLock(pinCode);
    setBiometricEnabled(true);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    setShowPinInput(false);
    showPopup({
      title: 'PIN Saved',
      message: 'Your 4-digit security PIN has been updated and App Lock is enabled.',
      icon: 'shield-checkmark-outline',
      iconColor: colors.accent.green,
      confirmText: 'Done',
      onConfirm: closePopup,
    });
  };

  const handleRemovePin = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    await removePin();
    setPinCode('');
    setShowPinInput(false);
    showPopup({
      title: 'PIN Removed',
      message: 'Your 4-digit security PIN code has been removed.',
      icon: 'checkmark-circle-outline',
      iconColor: colors.accent.purple,
      confirmText: 'Done',
      onConfirm: closePopup,
    });
  };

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
      title: 'Master Password Active',
      message: 'AES-256 Cloud Vault encryption is active. All future exports and snapshots will require this password.',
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
    setShowPasswordModal(false);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
  };

  const handleToggleReminders = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const newVal = !dailyRemindersEnabled;
    setDailyRemindersEnabled(newVal);
    await storage.set('daily_reminder_enabled', newVal ? 'true' : 'false');
    if (!newVal) {
      await cancelAllNotifications();
    } else {
      await rescheduleDailyReminder();
    }
  };

  const handleToggleDebtsNotif = async (val: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setDebtsNotifEnabled(val);
    await storage.set(STORAGE_KEYS.NOTIF_DEBTS_ENABLED, val ? 'true' : 'false');
    if (!val) {
      await cancelDebtNotifications();
    }
    await rescheduleDailyReminder();
  };

  const handleToggleSubsNotif = async (val: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setSubsNotifEnabled(val);
    await storage.set(STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED, val ? 'true' : 'false');
    if (!val) {
      await cancelSubscriptionNotifications();
    }
    await rescheduleDailyReminder();
  };

  const handleToggleSpendingNotif = async (val: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setSpendingNotifEnabled(val);
    await storage.set(STORAGE_KEYS.NOTIF_SPENDING_ENABLED, val ? 'true' : 'false');
    if (!val) {
      await cancelSpendingNotifications();
    }
    await rescheduleDailyReminder();
  };

  const handleToggleAccountsNotif = async (val: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setAccountsNotifEnabled(val);
    await storage.set(STORAGE_KEYS.NOTIF_ACCOUNTS_ENABLED, val ? 'true' : 'false');
    if (!val) {
      await cancelAccountNotifications();
    }
    await rescheduleDailyReminder();
  };

  const handleToggleCreditsNotif = async (val: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setCreditsNotifEnabled(val);
    await storage.set(STORAGE_KEYS.NOTIF_CREDITS_ENABLED, val ? 'true' : 'false');
    await rescheduleDailyReminder();
  };

  const handleToggleSmartTiming = async (val: boolean) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setSmartTimingEnabled(val);
    await storage.set(STORAGE_KEYS.NOTIF_SMART_TIMING_ENABLED, val ? 'true' : 'false');
    await rescheduleDailyReminder();
  };

  const handleSaveBudget = () => {
    const amount = parseFloat(budgetInput);
    if (!isNaN(amount) && amount >= 0) {
      setBudget(amount);
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Budget Saved',
        message: 'Monthly budget limit updated successfully.',
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    }
  };

  const handleSaveCategoryLimit = (cat: string, val: string) => {
    setCategoryLimitsInput((prev) => ({ ...prev, [cat]: val }));
    const parsed = parseFloat(val) || 0;
    setCategoryLimit(cat, parsed);
  };

  const handleCheckUpdate = async () => {
    setCheckingUpdate(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    try {
      const info = await checkForUpdate(true);
      if (info && info.available) {
        setUpdateInfo(info);
        setShowUpdatePrompt(true);
      } else {
        showPopup({
          title: 'Up to Date',
          message: 'You are using the latest version of SubDebt Manager.',
          icon: 'checkmark-circle-outline',
          iconColor: colors.accent.green,
          confirmText: 'OK',
          onConfirm: closePopup,
        });
      }
    } catch {
      showPopup({
        title: 'Check Failed',
        message: 'Unable to check for updates. Please check your network connection.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleExportData = async () => {
    setExporting(true);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    const success = await exportAllData();
    setExporting(false);
    if (success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Export Complete',
        message: 'Your full encrypted JSON ledger backup has been generated and exported successfully.',
        icon: 'checkmark-circle-outline',
        iconColor: colors.accent.green,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    } else {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Export Failed',
        message: 'Could not export the ledger backup. Please check file permissions.',
        icon: 'alert-circle-outline',
        iconColor: colors.accent.red,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const currentVersion = Constants.expoConfig?.version || '2.4.0';

  return (
    <SafeAreaView style={styles.container}>
      <AmbientBackground />

      {/* Header */}
      <View style={styles.header}>
        <TouchableOpacity onPress={() => router.back()} style={styles.closeBtn}>
          <Ionicons name="close" size={22} color={colors.text.secondary} />
        </TouchableOpacity>
        <Text style={styles.headerTitle}>SETTINGS & PREFERENCES</Text>
        <View style={{ width: 36 }} />
      </View>

      <FormScrollView contentContainerStyle={styles.content}>
        {/* Subtitle Badge */}
        <View style={styles.topInfoBadge}>
          <Ionicons name="shield-checkmark-outline" size={16} color={colors.accent.purple} />
          <Text style={styles.topInfoText}>SubDebt Manager v{currentVersion} · 100% Offline Vault</Text>
        </View>

        {/* SECTION 1: DISPLAY & REGIONAL */}
        <View style={styles.sectionCard}>
          <View style={styles.sectionHeaderRow}>
            <Ionicons name="options-outline" size={18} color={colors.accent.purple} />
            <Text style={styles.sectionTitle}>DISPLAY & REGIONAL PREFERENCES</Text>
          </View>

          {/* Primary Base Currency */}
          <TouchableOpacity style={styles.settingRow} onPress={() => setShowCurrencyPicker(true)} activeOpacity={0.8}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Primary Base Currency</Text>
              <Text style={styles.settingSub}>{currency.code} ({currency.symbol}) · {currency.name}</Text>
            </View>
            <View style={styles.rowRightPill}>
              <Text style={styles.rowRightPillText}>{currency.code}</Text>
              <Ionicons name="chevron-forward" size={16} color={colors.text.muted} />
            </View>
          </TouchableOpacity>

          {/* Theme Mode Selector */}
          <View style={styles.settingRow}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Theme Mode</Text>
              <Text style={styles.settingSub}>Select light or dark app theme</Text>
            </View>
            <View style={styles.segmentedRow}>
              {(['dark', 'light'] as const).map((m) => (
                <TouchableOpacity
                  key={m}
                  style={[styles.segBtn, mode === m && styles.segBtnActive]}
                  onPress={() => { setMode(m); Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light); }}
                  activeOpacity={0.8}
                >
                  <Text style={[styles.segBtnText, mode === m && styles.segBtnTextActive]}>
                    {m === 'dark' ? 'Dark' : 'Light'}
                  </Text>
                </TouchableOpacity>
              ))}
            </View>
          </View>

          {/* Accent Color */}
          <View style={styles.settingRow}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Accent Color</Text>
              <Text style={styles.settingSub}>Customize app-wide highlight color</Text>
            </View>
            <View style={styles.accentRow}>
              {(['blue', 'green', 'purple', 'amber', 'red'] as AccentColor[]).map((c) => {
                const isSelected = accentColor === c;
                const swatchColor = isDark ? ACCENT_PALETTE[c].dark.primary : ACCENT_PALETTE[c].light.primary;
                return (
                  <TouchableOpacity
                    key={c}
                    onPress={() => { setAccentColor(c); Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light); }}
                    activeOpacity={0.8}
                    style={[
                      styles.accentSwatch,
                      { backgroundColor: swatchColor },
                      isSelected && styles.accentSwatchSelected,
                    ]}
                  >
                    {isSelected && (
                      <Ionicons name="checkmark" size={14} color="#FFFFFF" />
                    )}
                  </TouchableOpacity>
                );
              })}
            </View>
          </View>

          {/* Card Density Mode */}
          <View style={styles.settingRow}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Card Density Mode</Text>
              <Text style={styles.settingSub}>Choose card list layout padding</Text>
            </View>
            <View style={styles.segmentedRow}>
              {(['comfortable', 'compact'] as const).map((d) => (
                <TouchableOpacity
                  key={d}
                  style={[styles.segBtn, cardDensityMode === d && styles.segBtnActive]}
                  onPress={() => { setCardDensityMode(d); Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light); }}
                  activeOpacity={0.8}
                >
                  <Text style={[styles.segBtnText, cardDensityMode === d && styles.segBtnTextActive]}>
                    {d === 'comfortable' ? 'Comfort' : 'Compact'}
                  </Text>
                </TouchableOpacity>
              ))}
            </View>
          </View>

          {/* Number Format */}
          <View style={styles.settingRow}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Number Formatting</Text>
              <Text style={styles.settingSub}>Standard (1,234) vs European (1.234) vs Space (1 234)</Text>
            </View>
            <View style={styles.segmentedRow}>
              {(['standard', 'european', 'space'] as const).map((f) => (
                <TouchableOpacity
                  key={f}
                  style={[styles.segBtn, numberFormat === f && styles.segBtnActive]}
                  onPress={() => { setNumberFormat(f); Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light); }}
                  activeOpacity={0.8}
                >
                  <Text style={[styles.segBtnText, numberFormat === f && styles.segBtnTextActive]}>
                    {f === 'standard' ? 'Std' : f === 'european' ? 'Euro' : 'Space'}
                  </Text>
                </TouchableOpacity>
              ))}
            </View>
          </View>

          {/* Week Start Day */}
          <View style={[styles.settingRow, { borderBottomWidth: 0 }]}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Week Start Day</Text>
              <Text style={styles.settingSub}>Calendar matrix starting day</Text>
            </View>
            <View style={styles.segmentedRow}>
              {(['monday', 'sunday', 'saturday'] as const).map((w) => (
                <TouchableOpacity
                  key={w}
                  style={[styles.segBtn, weekStartDay === w && styles.segBtnActive]}
                  onPress={() => { setWeekStartDay(w); Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light); }}
                  activeOpacity={0.8}
                >
                  <Text style={[styles.segBtnText, weekStartDay === w && styles.segBtnTextActive]}>
                    {w === 'monday' ? 'Mon' : w === 'sunday' ? 'Sun' : 'Sat'}
                  </Text>
                </TouchableOpacity>
              ))}
            </View>
          </View>
        </View>

        {/* SECTION 2: SECURITY & PRIVACY */}
        <View style={styles.sectionCard}>
          <View style={styles.sectionHeaderRow}>
            <Ionicons name="shield-checkmark-outline" size={18} color={colors.accent.blue} />
            <Text style={styles.sectionTitle}>SECURITY & PRIVACY LOCK</Text>
            <View style={styles.betaHeaderBadge}>
              <Ionicons name="flask-outline" size={11} color="#F59E0B" />
              <Text style={styles.betaHeaderBadgeText}>BETA</Text>
            </View>
          </View>

          {/* Beta Notice Banner */}
          <View style={styles.betaBannerBox}>
            <Ionicons name="information-circle-outline" size={16} color="#F59E0B" />
            <Text style={styles.betaBannerText}>
              Security Lock and PIN protection are currently in beta optimization and temporarily disabled.
            </Text>
          </View>

          {/* Biometric / PIN Lock Toggle (Disabled in Beta) */}
          <TouchableOpacity
            style={[styles.settingRow, styles.disabledSettingRow]}
            activeOpacity={0.7}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              showPopup({
                title: 'Feature in Beta',
                message: 'Biometric & PIN authentication is currently under testing and temporarily disabled for this release.',
                icon: 'flask-outline',
                iconColor: '#F59E0B',
                confirmText: 'Got It',
                onConfirm: closePopup,
              });
            }}
          >
            <View style={styles.settingMeta}>
              <View style={styles.settingTitleRow}>
                <Text style={[styles.settingTitle, styles.disabledText]}>App Lock (Biometric & PIN)</Text>
                <View style={styles.inlineBetaPill}>
                  <Text style={styles.inlineBetaPillText}>Beta</Text>
                </View>
              </View>
              <Text style={[styles.settingSub, styles.disabledSubText]}>Require authentication upon launch · Currently disabled</Text>
            </View>
            <Switch
              value={false}
              disabled={true}
              trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.purple }}
              thumbColor={isDark ? '#4B5563' : '#9CA3AF'}
            />
          </TouchableOpacity>

          {/* 4-Digit PIN Configuration (Disabled in Beta) */}
          <TouchableOpacity
            style={[styles.settingRow, styles.disabledSettingRow]}
            activeOpacity={0.7}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              showPopup({
                title: 'Feature in Beta',
                message: '4-Digit Security PIN configuration is currently under testing and temporarily disabled.',
                icon: 'flask-outline',
                iconColor: '#F59E0B',
                confirmText: 'Got It',
                onConfirm: closePopup,
              });
            }}
          >
            <View style={styles.settingMeta}>
              <View style={styles.settingTitleRow}>
                <Text style={[styles.settingTitle, styles.disabledText]}>4-Digit Security PIN</Text>
                <View style={styles.inlineBetaPill}>
                  <Text style={styles.inlineBetaPillText}>Beta</Text>
                </View>
              </View>
              <Text style={[styles.settingSub, styles.disabledSubText]}>Unavailable in Beta · Coming soon</Text>
            </View>
            <View style={styles.disabledLockBadge}>
              <Ionicons name="lock-closed-outline" size={16} color={colors.text.muted} />
            </View>
          </TouchableOpacity>

          <View style={styles.settingRow}>
            <View style={styles.settingMeta}>
              <View style={styles.settingTitleRow}>
                <Text style={styles.settingTitle}>Privacy Shield (App Switcher)</Text>
              </View>
              <Text style={styles.settingSub}>Obscure balances and ledger records in recent apps task view</Text>
            </View>
            <Switch
              value={privacyScreenEnabled}
              onValueChange={handleTogglePrivacyScreen}
              trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.purple }}
              thumbColor="#FFFFFF"
            />
          </View>

          <TouchableOpacity
            style={[styles.settingRow, { borderBottomWidth: 0 }]}
            activeOpacity={0.8}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setPasswordModalError('');
              setShowPasswordModal(true);
            }}
          >
            <View style={styles.settingMeta}>
              <View style={styles.settingTitleRow}>
                <Text style={styles.settingTitle}>Master Password (AES-256)</Text>
                <View style={{ backgroundColor: hasMasterPassword ? 'rgba(16, 185, 129, 0.15)' : (isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.04)'), paddingHorizontal: 6, paddingVertical: 2, borderRadius: 6 }}>
                  <Text style={{ color: hasMasterPassword ? colors.accent.green : colors.text.muted, fontSize: 10, fontWeight: '800' }}>
                    {hasMasterPassword ? 'Configured' : 'Not Set'}
                  </Text>
                </View>
              </View>
              <Text style={styles.settingSub}>
                {hasMasterPassword ? 'Local exports, snapshots, and cloud backups encrypted with AES-256-GCM' : 'Set a master password to encrypt local and cloud backups'}
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
          </TouchableOpacity>
        </View>

        {/* SECTION 3: NOTIFICATIONS */}
        <View style={styles.sectionCard}>
          <View style={styles.sectionHeaderRow}>
            <Ionicons name="notifications-outline" size={18} color={colors.accent.amber} />
            <Text style={styles.sectionTitle}>SMART NOTIFICATION SCHEDULE</Text>
          </View>

          {/* Master Switch */}
          <View style={[styles.settingRow, !dailyRemindersEnabled && { borderBottomWidth: 0 }]}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Daily Reminders</Text>
              <Text style={styles.settingSub}>Receive dynamic daily alerts for debts, bills & spending</Text>
            </View>
            <Switch
              value={dailyRemindersEnabled}
              onValueChange={handleToggleReminders}
              trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.purple }}
              thumbColor="#FFFFFF"
            />
          </View>

          {/* Granular Notification Channels */}
          {dailyRemindersEnabled && (
            <View style={styles.subNotificationContainer}>
              {/* Debts */}
              <View style={styles.subNotifRow}>
                <View style={[styles.subNotifIconBox, { backgroundColor: 'rgba(239, 68, 68, 0.15)' }]}>
                  <Ionicons name="card-outline" size={15} color={colors.accent.red} />
                </View>
                <View style={styles.settingMeta}>
                  <Text style={styles.subNotifTitle}>Pending Debt Reminders</Text>
                  <Text style={styles.subNotifSub}>Daily reminder of open debts to pay (e.g. "You have to pay Nazakat ₹200")</Text>
                </View>
                <Switch
                  value={debtsNotifEnabled}
                  onValueChange={handleToggleDebtsNotif}
                  trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.red }}
                  thumbColor="#FFFFFF"
                />
              </View>

              {/* Subscriptions */}
              <View style={styles.subNotifRow}>
                <View style={[styles.subNotifIconBox, { backgroundColor: 'rgba(168, 85, 247, 0.15)' }]}>
                  <Ionicons name="timer-outline" size={15} color={colors.accent.purple} />
                </View>
                <View style={styles.settingMeta}>
                  <Text style={styles.subNotifTitle}>Subscription Renewals</Text>
                  <Text style={styles.subNotifSub}>Alerts for upcoming renewals & expiring free trials</Text>
                </View>
                <Switch
                  value={subsNotifEnabled}
                  onValueChange={handleToggleSubsNotif}
                  trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.purple }}
                  thumbColor="#FFFFFF"
                />
              </View>

              {/* Daily Spending & Allowance */}
              <View style={styles.subNotifRow}>
                <View style={[styles.subNotifIconBox, { backgroundColor: 'rgba(16, 185, 129, 0.15)' }]}>
                  <Ionicons name="receipt-outline" size={15} color={colors.accent.green} />
                </View>
                <View style={styles.settingMeta}>
                  <Text style={styles.subNotifTitle}>Daily Spending & Allowance</Text>
                  <Text style={styles.subNotifSub}>Morning budget allowance & evening total spending summary</Text>
                </View>
                <Switch
                  value={spendingNotifEnabled}
                  onValueChange={handleToggleSpendingNotif}
                  trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.green }}
                  thumbColor="#FFFFFF"
                />
              </View>

              {/* Bank Accounts & Cash Flow */}
              <View style={styles.subNotifRow}>
                <View style={[styles.subNotifIconBox, { backgroundColor: 'rgba(2, 132, 199, 0.15)' }]}>
                  <Ionicons name="business-outline" size={15} color={colors.accent.blue} />
                </View>
                <View style={styles.settingMeta}>
                  <Text style={styles.subNotifTitle}>Bank Accounts & Cash Flow</Text>
                  <Text style={styles.subNotifSub}>Liquid reserve pulses & monthly account balance tracking</Text>
                </View>
                <Switch
                  value={accountsNotifEnabled}
                  onValueChange={handleToggleAccountsNotif}
                  trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.blue }}
                  thumbColor="#FFFFFF"
                />
              </View>

              {/* Credit Returns */}
              <View style={styles.subNotifRow}>
                <View style={[styles.subNotifIconBox, { backgroundColor: 'rgba(59, 130, 246, 0.15)' }]}>
                  <Ionicons name="people-outline" size={15} color={colors.accent.blue} />
                </View>
                <View style={styles.settingMeta}>
                  <Text style={styles.subNotifTitle}>Credit Item Returns</Text>
                  <Text style={styles.subNotifSub}>Reminders for money or items owed to you by others</Text>
                </View>
                <Switch
                  value={creditsNotifEnabled}
                  onValueChange={handleToggleCreditsNotif}
                  trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.blue }}
                  thumbColor="#FFFFFF"
                />
              </View>

              {/* Natural Smart Timing */}
              <View style={[styles.subNotifRow, { borderBottomWidth: 0 }]}>
                <View style={[styles.subNotifIconBox, { backgroundColor: 'rgba(217, 119, 6, 0.15)' }]}>
                  <Ionicons name="time-outline" size={15} color={colors.accent.amber} />
                </View>
                <View style={styles.settingMeta}>
                  <Text style={styles.subNotifTitle}>Natural Smart Timing</Text>
                  <Text style={styles.subNotifSub}>Dynamic time variance (+/- 15 mins) and weekend schedule shifts</Text>
                </View>
                <Switch
                  value={smartTimingEnabled}
                  onValueChange={handleToggleSmartTiming}
                  trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.amber }}
                  thumbColor="#FFFFFF"
                />
              </View>
            </View>
          )}
        </View>

        {/* SECTION 4: BUDGET & CATEGORY MANAGER */}
        <View style={styles.sectionCard}>
          <View style={styles.sectionHeaderRow}>
            <Ionicons name="pie-chart-outline" size={18} color={colors.accent.green} />
            <Text style={styles.sectionTitle}>BUDGET CAPS & CATEGORIES</Text>
          </View>

          {/* Monthly Budget Input */}
          <View style={styles.settingRow}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Overall Monthly Budget Cap</Text>
              <Text style={styles.settingSub}>Current: {budget.amount > 0 ? `${budget.amount} ${currency.code}` : 'None Set'}</Text>
            </View>
            <View style={styles.budgetInputWrap}>
              <TextInput
                style={styles.budgetTextInput}
                value={budgetInput}
                onChangeText={setBudgetInput}
                keyboardType="numeric"
                placeholder="Amount"
                placeholderTextColor={colors.text.muted}
              />
              <TouchableOpacity style={styles.saveBudgetBtn} onPress={handleSaveBudget}>
                <Ionicons name="checkmark" size={16} color="#FFFFFF" />
              </TouchableOpacity>
            </View>
          </View>

          {/* Manage Custom Categories Route */}
          <TouchableOpacity
            style={[styles.settingRow, { borderBottomWidth: 0 }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              router.push('/modals/manage-categories');
            }}
            activeOpacity={0.8}
          >
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Manage Custom Categories</Text>
              <Text style={styles.settingSub}>Create custom category icons, colors, and groups</Text>
            </View>
            <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
          </TouchableOpacity>
        </View>

        {/* SECTION 5: DATA VAULT & SYSTEM INFO */}
        <View style={styles.sectionCard}>
          <View style={styles.sectionHeaderRow}>
            <Ionicons name="file-tray-full-outline" size={18} color={colors.accent.purple} />
            <Text style={styles.sectionTitle}>DATA VAULT & SYSTEM BUILD</Text>
          </View>

          {/* Data Vault CTA */}
          <TouchableOpacity
            style={styles.settingRow}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              router.push('/modals/tool-data-vault');
            }}
            activeOpacity={0.8}
          >
            <View style={styles.settingMeta}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                <Text style={styles.settingTitle}>Local Data Vault & Snapshots</Text>
                <View style={{ backgroundColor: 'rgba(168, 85, 247, 0.15)', paddingHorizontal: 6, paddingVertical: 2, borderRadius: 6 }}>
                  <Text style={{ color: colors.accent.purple, fontSize: 10, fontWeight: '800' }}>10PM Auto</Text>
                </View>
              </View>
              <Text style={styles.settingSub}>On-device snapshots, device folder mirror & CSV export</Text>
            </View>
            <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.settingRow}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              router.push('/modals/cloud-backup');
            }}
            activeOpacity={0.8}
          >
            <View style={styles.settingMeta}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                <Text style={styles.settingTitle}>Cloud Backup & Sync</Text>
                <View style={{ backgroundColor: cloudConnection ? 'rgba(16, 185, 129, 0.15)' : 'rgba(245, 158, 11, 0.15)', paddingHorizontal: 6, paddingVertical: 2, borderRadius: 6 }}>
                  <Text style={{ color: cloudConnection ? colors.accent.green : colors.accent.amber, fontSize: 10, fontWeight: '800' }}>
                    {cloudConnection ? 'Connected' : 'Not Connected'}
                  </Text>
                </View>
              </View>
              <Text style={styles.settingSub}>
                {cloudConnection
                  ? `${cloudConnection.providerName} · ${cloudConnection.accountLabel}`
                  : 'Sync encrypted vault backups with Google Drive or WebDAV'}
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.settingRow}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              router.push('/modals/user-manual');
            }}
            activeOpacity={0.8}
          >
            <View style={styles.settingMeta}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                <Text style={styles.settingTitle}>User Handbook & Operational Wiki</Text>
                <View style={{ backgroundColor: 'rgba(13, 148, 136, 0.15)', paddingHorizontal: 6, paddingVertical: 2, borderRadius: 6 }}>
                  <Text style={{ color: '#0D9488', fontSize: 10, fontWeight: '800' }}>9 Chapters</Text>
                </View>
              </View>
              <Text style={styles.settingSub}>Complete offline guide to SubDebt system mechanics</Text>
            </View>
            <Ionicons name="book-outline" size={18} color="#0D9488" />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.settingRow}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              Linking.openURL('https://subdebt.zer0k7lab.tech/');
            }}
            activeOpacity={0.8}
          >
            <View style={styles.settingMeta}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                <Text style={styles.settingTitle}>Official Web Portal & Online Wiki</Text>
                <View style={{ backgroundColor: 'rgba(59, 130, 246, 0.15)', paddingHorizontal: 6, paddingVertical: 2, borderRadius: 6 }}>
                  <Text style={{ color: colors.accent.blue, fontSize: 10, fontWeight: '800' }}>Live Web</Text>
                </View>
              </View>
              <Text style={styles.settingSub}>subdebt.zer0k7lab.tech · Documentation, security & guides</Text>
            </View>
            <Ionicons name="globe-outline" size={18} color={colors.accent.blue} />
          </TouchableOpacity>

          <TouchableOpacity style={[styles.settingRow, { borderBottomWidth: 0 }]} onPress={handleExportData} activeOpacity={0.8} disabled={exporting}>
            <View style={styles.settingMeta}>
              <Text style={styles.settingTitle}>Export Ledger JSON File</Text>
              <Text style={styles.settingSub}>Generate encrypted backup file</Text>
            </View>
            {exporting ? <ActivityIndicator size="small" color={colors.accent.purple} /> : <Ionicons name="share-outline" size={18} color={colors.text.muted} />}
          </TouchableOpacity>
        </View>

        {/* ABOUT FOOTER */}
        <View style={styles.aboutFooter}>
          <Image
            source={require('../../assets/icon.png')}
            style={styles.aboutLogo}
          />
          <Text style={styles.aboutAppName}>SubDebt Manager</Text>
          <Text style={styles.aboutVersion}>v{currentVersion}</Text>

          <View style={styles.aboutBadgeRow}>
            {[
              { icon: 'shield-checkmark', label: '100% Offline' },
              { icon: 'lock-closed', label: 'On-Device Vault' },
              { icon: 'logo-github', label: 'Open Source' },
              { icon: 'ban', label: 'Zero Ads' },
            ].map((item) => (
              <View key={item.label} style={styles.aboutBadge}>
                <Ionicons name={item.icon as any} size={12} color={colors.accent.purple} />
                <Text style={styles.aboutBadgeText}>{item.label}</Text>
              </View>
            ))}
          </View>

          <TouchableOpacity
            style={[styles.aboutCheckUpdateBtn, { marginBottom: 10, borderColor: '#0D9488' }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowWhatsNew(true);
            }}
            activeOpacity={0.8}
          >
            <Ionicons name="newspaper-outline" size={16} color="#0D9488" />
            <Text style={[styles.aboutCheckUpdateText, { color: '#0D9488' }]}>What's New in v{currentVersion}</Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.aboutCheckUpdateBtn}
            onPress={handleCheckUpdate}
            activeOpacity={0.8}
            disabled={checkingUpdate}
          >
            {checkingUpdate ? (
              <ActivityIndicator size="small" color={colors.accent.purple} />
            ) : (
              <>
                <Ionicons name="refresh-outline" size={16} color={colors.accent.purple} />
                <Text style={styles.aboutCheckUpdateText}>Check for Updates</Text>
              </>
            )}
          </TouchableOpacity>

          <View style={styles.telemetryCard}>
            <View style={styles.telemetryHeader}>
              <Ionicons name="shield-checkmark-outline" size={13} color="#10B981" />
              <Text style={styles.telemetryTitle}>Privacy & Anonymous Diagnostics</Text>
            </View>
            <Text style={styles.telemetryText}>
              SubDebt only logs minimal anonymous device stats (app version and device model) to help verify app stability and prevent crashes. We never collect or see your financial records, transactions, names, or balances.
            </Text>
          </View>

          <TouchableOpacity
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              Linking.openURL('https://subdebt.zer0k7lab.tech/');
            }}
            activeOpacity={0.7}
          >
            <Text style={styles.aboutMadeWith}>
              Built by zer0k7 Lab · subdebt.zer0k7lab.tech
            </Text>
          </TouchableOpacity>
        </View>
      </FormScrollView>

      {/* Currency Picker Modal */}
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

      <WhatsNewModal
        visible={showWhatsNew}
        onDismiss={() => setShowWhatsNew(false)}
      />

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
    </SafeAreaView>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: { flex: 1, backgroundColor: colors.bg },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingHorizontal: 20,
      paddingVertical: 14,
    },
    closeBtn: {
      width: 36,
      height: 36,
      borderRadius: 18,
      backgroundColor: colors.glass.card,
      alignItems: 'center',
      justifyContent: 'center',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    headerTitle: {
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '800',
      letterSpacing: 0.8,
    },
    content: { paddingHorizontal: 20, paddingBottom: 40, gap: 16 },
    topInfoBadge: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingVertical: 8,
      borderRadius: 12,
      backgroundColor: colors.accent.alpha(isDark ? 0.12 : 0.06),
      borderWidth: 0.5,
      borderColor: colors.accent.alpha(0.2),
    },
    topInfoText: {
      color: colors.accent.purple,
      fontSize: 11,
      fontWeight: '700',
    },
    sectionCard: {
      padding: 16,
      borderRadius: 22,
      backgroundColor: colors.glass.card,
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      gap: 10,
    },
    sectionHeaderRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      paddingBottom: 6,
      borderBottomWidth: 0.5,
      borderBottomColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.06)',
    },
    sectionTitle: {
      color: colors.text.tertiary,
      fontSize: 11,
      fontWeight: '800',
      letterSpacing: 0.8,
    },
    settingRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingVertical: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: isDark ? 'rgba(255, 255, 255, 0.05)' : 'rgba(0, 0, 0, 0.04)',
    },
    settingMeta: { flex: 1, paddingRight: 10 },
    settingTitle: {
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '700',
    },
    settingSub: {
      color: colors.text.secondary,
      fontSize: 11,
      marginTop: 2,
    },
    rowRightPill: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 4,
      borderRadius: 10,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(0, 0, 0, 0.04)',
    },
    rowRightPillText: {
      color: colors.text.primary,
      fontSize: 12,
      fontWeight: '700',
    },
    segmentedRow: {
      flexDirection: 'row',
      alignItems: 'center',
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.05)',
      borderRadius: 10,
      padding: 2,
      gap: 2,
      height: 36,
    },
    segBtn: {
      height: 32,
      paddingHorizontal: 10,
      minWidth: 48,
      borderRadius: 8,
      alignItems: 'center',
      justifyContent: 'center',
    },
    segBtnActive: {
      backgroundColor: colors.accent.purple,
    },
    segBtnText: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '700',
      textAlign: 'center',
    },
    segBtnTextActive: {
      color: '#FFFFFF',
      fontWeight: '800',
    },
    pinFormBox: {
      padding: 12,
      borderRadius: 14,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.04)' : 'rgba(0, 0, 0, 0.03)',
      gap: 8,
    },
    pinFormLabel: { color: colors.text.secondary, fontSize: 11, fontWeight: '700' },
    pinInputRow: { flexDirection: 'row', gap: 10, alignItems: 'center' },
    pinInput: {
      flex: 1,
      height: 40,
      borderRadius: 10,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.08)' : '#FFFFFF',
      paddingHorizontal: 12,
      color: colors.text.primary,
      fontSize: 16,
      fontWeight: '800',
      letterSpacing: 4,
      textAlign: 'center',
    },
    savePinBtn: {
      paddingHorizontal: 12,
      height: 40,
      borderRadius: 10,
      backgroundColor: colors.accent.purple,
      alignItems: 'center',
      justifyContent: 'center',
    },
    savePinBtnText: { color: '#FFFFFF', fontSize: 12, fontWeight: '700' },
    removePinBtn: {
      paddingHorizontal: 12,
      height: 40,
      borderRadius: 10,
      backgroundColor: 'rgba(239, 68, 68, 0.15)',
      borderWidth: 1,
      borderColor: 'rgba(239, 68, 68, 0.3)',
      alignItems: 'center',
      justifyContent: 'center',
    },
    removePinBtnText: { color: colors.accent.red, fontSize: 12, fontWeight: '700' },
    betaHeaderBadge: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      marginLeft: 'auto',
      backgroundColor: isDark ? 'rgba(245, 158, 11, 0.15)' : 'rgba(245, 158, 11, 0.12)',
      paddingHorizontal: 8,
      paddingVertical: 2,
      borderRadius: 8,
      borderWidth: 0.5,
      borderColor: isDark ? 'rgba(245, 158, 11, 0.35)' : 'rgba(245, 158, 11, 0.25)',
    },
    betaHeaderBadgeText: {
      color: isDark ? '#FBBF24' : '#D97706',
      fontSize: 10,
      fontWeight: '800',
      letterSpacing: 0.5,
    },
    betaBannerBox: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      padding: 10,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(245, 158, 11, 0.08)' : 'rgba(245, 158, 11, 0.06)',
      borderWidth: 0.5,
      borderColor: isDark ? 'rgba(245, 158, 11, 0.2)' : 'rgba(245, 158, 11, 0.15)',
      marginVertical: 2,
    },
    betaBannerText: {
      flex: 1,
      color: isDark ? '#FCD34D' : '#B45309',
      fontSize: 11,
      lineHeight: 15,
      fontWeight: '600',
    },
    settingTitleRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
    },
    inlineBetaPill: {
      backgroundColor: isDark ? 'rgba(245, 158, 11, 0.15)' : 'rgba(245, 158, 11, 0.1)',
      paddingHorizontal: 6,
      paddingVertical: 1.5,
      borderRadius: 6,
    },
    inlineBetaPillText: {
      color: isDark ? '#FBBF24' : '#D97706',
      fontSize: 9,
      fontWeight: '700',
    },
    disabledSettingRow: {
      opacity: 0.65,
    },
    disabledText: {
      color: colors.text.secondary,
    },
    disabledSubText: {
      color: colors.text.muted,
    },
    disabledLockBadge: {
      width: 32,
      height: 32,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.04)' : 'rgba(0, 0, 0, 0.03)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    budgetInputWrap: { flexDirection: 'row', alignItems: 'center', gap: 6 },
    budgetTextInput: {
      width: 80,
      height: 36,
      borderRadius: 10,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.04)',
      paddingHorizontal: 10,
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '700',
      textAlign: 'center',
    },
    saveBudgetBtn: {
      width: 36,
      height: 36,
      borderRadius: 10,
      backgroundColor: colors.accent.purple,
      alignItems: 'center',
      justifyContent: 'center',
    },
    accentRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    accentSwatch: {
      width: 28,
      height: 28,
      borderRadius: 14,
      alignItems: 'center',
      justifyContent: 'center',
      borderWidth: 2,
      borderColor: 'transparent',
    },
    accentSwatchSelected: {
      borderColor: '#FFFFFF',
      transform: [{ scale: 1.15 }],
    },
    subNotificationContainer: {
      marginTop: 4,
      paddingTop: 4,
      borderTopWidth: 0.5,
      borderTopColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.06)',
      gap: 2,
    },
    subNotifRow: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingVertical: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: isDark ? 'rgba(255, 255, 255, 0.04)' : 'rgba(0, 0, 0, 0.03)',
      gap: 10,
    },
    subNotifIconBox: {
      width: 32,
      height: 32,
      borderRadius: 10,
      alignItems: 'center',
      justifyContent: 'center',
    },
    subNotifTitle: {
      color: colors.text.primary,
      fontSize: 12.5,
      fontWeight: '700',
    },
    subNotifSub: {
      color: colors.text.secondary,
      fontSize: 10.5,
      marginTop: 2,
      lineHeight: 14,
    },
    aboutFooter: {
      alignItems: 'center',
      paddingVertical: 28,
      paddingHorizontal: 20,
      gap: 6,
    },
    aboutLogo: {
      width: 56,
      height: 56,
      borderRadius: 16,
      marginBottom: 8,
    },
    aboutAppName: {
      color: colors.text.primary,
      fontSize: 17,
      fontWeight: '800',
      letterSpacing: -0.3,
    },
    aboutVersion: {
      color: colors.text.tertiary,
      fontSize: 12,
      fontWeight: '600',
      marginBottom: 12,
    },
    aboutBadgeRow: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      justifyContent: 'center',
      gap: 6,
      marginBottom: 16,
    },
    aboutBadge: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 8,
      paddingVertical: 4,
      borderRadius: 8,
      backgroundColor: colors.accent.alpha(isDark ? 0.1 : 0.06),
      borderWidth: 0.5,
      borderColor: colors.accent.alpha(isDark ? 0.2 : 0.12),
    },
    aboutBadgeText: {
      color: colors.text.secondary,
      fontSize: 10,
      fontWeight: '700',
    },
    aboutCheckUpdateBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingHorizontal: 20,
      paddingVertical: 10,
      borderRadius: 12,
      backgroundColor: colors.accent.alpha(isDark ? 0.12 : 0.08),
      borderWidth: 0.5,
      borderColor: colors.accent.alpha(isDark ? 0.25 : 0.15),
      marginBottom: 12,
    },
    aboutCheckUpdateText: {
      color: colors.accent.purple,
      fontSize: 13,
      fontWeight: '700',
    },
    aboutMadeWith: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '500',
    },
    telemetryCard: {
      marginTop: 6,
      marginBottom: 16,
      paddingHorizontal: 14,
      paddingVertical: 12,
      borderRadius: 12,
      backgroundColor: colors.accent.alpha(isDark ? 0.06 : 0.04),
      borderWidth: 0.5,
      borderColor: colors.accent.alpha(isDark ? 0.15 : 0.1),
      width: '100%',
    },
    telemetryHeader: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      marginBottom: 6,
    },
    telemetryTitle: {
      color: colors.text.primary,
      fontSize: 12,
      fontWeight: '700',
    },
    telemetryText: {
      color: colors.text.muted,
      fontSize: 11,
      lineHeight: 16,
    },
  });
