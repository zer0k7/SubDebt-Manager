import * as FileSystem from 'expo-file-system/legacy';
import * as Sharing from 'expo-sharing';
import Constants from 'expo-constants';
import { Platform } from 'react-native';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { encryptVaultData } from './cryptoVault';
import { unsealWalletItems } from './walletSecurity';
import { loadNotificationPreferences, toPortablePreferences } from './notificationPreferences';
import { PortableNotificationPreferences } from '../types/notifications';

export interface CloudMediaManifest {
  receiptImages?: Record<string, string>;
  walletImages?: Record<string, string>;
}

export interface ComprehensiveExportData {
  version: string;
  schemaVersion: number;
  exportedAt: string;
  platform: string;
  metadata: {
    totalSubscriptions: number;
    totalDebts: number;
    totalCredits: number;
    totalDailySpending: number;
    totalCustomCategories: number;
    totalIncomeEntries: number;
    totalAccounts: number;
    totalAccountTransactions: number;
    totalWalletItems?: number;
    totalReceiptImages?: number;
    totalWalletImages?: number;
  };
  subscriptions: any[];
  debts: any[];
  credits: any[];
  dailySpending: any[];
  monthlyBudget: any;
  customCategories: any[];
  customizedCategories?: any[];
  incomeEntries: any[];
  accounts: any[];
  accountTransactions: any[];
  accountCustomCategories: string[];
  walletItems?: any[];
  receiptImages?: Record<string, string>;
  walletImages?: Record<string, string>;
  mediaManifest?: CloudMediaManifest;
  settings: {
    currency?: string;
    weekStartDay?: string;
    numberFormat?: string;
    dateFormat?: string;
    cardDensityMode?: string;
    defaultPaymentMethod?: string;
    autoArchiveSettled?: string;
    themeMode?: string;
    accentColor?: string;
    defaultLaunchTab?: string;
    privacyModeEnabled?: boolean;
    privacyScreenEnabled?: boolean;
    dailyRemindersEnabled?: boolean;
    notifDebtsEnabled?: boolean;
    notifSubscriptionsEnabled?: boolean;
    notifSpendingEnabled?: boolean;
    notifCreditsEnabled?: boolean;
    notifAccountsEnabled?: boolean;
    notifSmartTimingEnabled?: boolean;
    morningReminderTime?: string;
    middayReminderTime?: string;
    dailyReminderTime?: string;
    notificationPreferences?: PortableNotificationPreferences;
    autoSnapshotEnabled?: boolean;
    autoSnapshotFrequency?: string;
    autoSnapshotTime?: string;
    encryptedBackupsEnabled?: boolean;
    cloudAutoBackupEnabled?: boolean;
    biometricAuthEnabled?: boolean;
    securityPinCode?: string;
    hasSeenOnboarding?: boolean;
  };
}

const safeParseArray = <T>(raw: string | null | undefined): T[] => {
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
};

const safeParseObject = <T>(raw: string | null | undefined): T | null => {
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw);
    return typeof parsed === 'object' && parsed !== null ? parsed : null;
  } catch {
    return null;
  }
};

const sanitizeFileName = (rawName: string): string =>
  rawName.replace(/[^a-zA-Z0-9._-]/g, '_');

const parseOptionalBool = (raw: string | null | undefined): boolean | undefined => {
  if (raw === 'true') return true;
  if (raw === 'false') return false;
  return undefined;
};

export const buildComprehensiveExportData = async (
  triggerType: string = 'manual'
): Promise<ComprehensiveExportData & { triggerType?: string }> => {
  const [
    subscriptionsRaw,
    debtsRaw,
    creditsRaw,
    dailySpendingRaw,
    monthlyBudgetRaw,
    customCategoriesRaw,
    customizedCategoriesRaw,
    incomeEntriesRaw,
    accountsRaw,
    accountTxsRaw,
    accountCustomCategoriesRaw,
    walletItemsRaw,
  ] = await Promise.all([
    storage.getString(STORAGE_KEYS.SUBSCRIPTIONS),
    storage.getString(STORAGE_KEYS.DEBTS),
    storage.getString(STORAGE_KEYS.CREDITS),
    storage.getString(STORAGE_KEYS.DAILY_SPENDING),
    storage.getString(STORAGE_KEYS.MONTHLY_BUDGET),
    storage.getString(STORAGE_KEYS.CUSTOM_CATEGORIES),
    storage.getString(STORAGE_KEYS.CATEGORIES_CUSTOMIZED),
    storage.getString(STORAGE_KEYS.INCOME_ENTRIES),
    storage.getString(STORAGE_KEYS.ACCOUNTS),
    storage.getString(STORAGE_KEYS.ACCOUNT_TRANSACTIONS),
    storage.getString(STORAGE_KEYS.ACCOUNT_CUSTOM_CATEGORIES),
    storage.getString(STORAGE_KEYS.WALLET_ITEMS),
  ]);

  const [
    currency,
    weekStartDay,
    numberFormat,
    dateFormat,
    cardDensityMode,
    defaultPaymentMethod,
    autoArchiveSettledRaw,
    themeMode,
    accentColor,
    defaultLaunchTab,
    privacyModeRaw,
    privacyScreenRaw,
    dailyReminderRaw,
    notifDebtsRaw,
    notifSubsRaw,
    notifSpendingRaw,
    notifCreditsRaw,
    notifAccountsRaw,
    notifSmartTimingRaw,
    morningTime,
    middayTime,
    dailyTime,
    autoSnapshotRaw,
    autoSnapshotFrequency,
    autoSnapshotTime,
    encryptedBackupsRaw,
    cloudAutoBackupRaw,
    biometricRaw,
    securityPinCode,
    hasSeenOnboardingRaw,
  ] = await Promise.all([
    storage.getString(STORAGE_KEYS.CURRENCY),
    storage.getString(STORAGE_KEYS.WEEK_START_DAY),
    storage.getString(STORAGE_KEYS.NUMBER_FORMAT),
    storage.getString(STORAGE_KEYS.DATE_FORMAT),
    storage.getString(STORAGE_KEYS.CARD_DENSITY_MODE),
    storage.getString(STORAGE_KEYS.DEFAULT_PAYMENT_METHOD),
    storage.getString(STORAGE_KEYS.AUTO_ARCHIVE_SETTLED),
    storage.getString(STORAGE_KEYS.APP_THEME),
    storage.getString(STORAGE_KEYS.APP_ACCENT_COLOR),
    storage.getString(STORAGE_KEYS.DEFAULT_LAUNCH_TAB),
    storage.getString(STORAGE_KEYS.PRIVACY_MODE_ENABLED),
    storage.getString(STORAGE_KEYS.PRIVACY_SCREEN_ENABLED),
    storage.getString(STORAGE_KEYS.DAILY_REMINDER_ENABLED),
    storage.getString(STORAGE_KEYS.NOTIF_DEBTS_ENABLED),
    storage.getString(STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED),
    storage.getString(STORAGE_KEYS.NOTIF_SPENDING_ENABLED),
    storage.getString(STORAGE_KEYS.NOTIF_CREDITS_ENABLED),
    storage.getString(STORAGE_KEYS.NOTIF_ACCOUNTS_ENABLED),
    storage.getString(STORAGE_KEYS.NOTIF_SMART_TIMING_ENABLED),
    storage.getString(STORAGE_KEYS.MORNING_REMINDER_TIME),
    storage.getString(STORAGE_KEYS.MIDDAY_REMINDER_TIME),
    storage.getString(STORAGE_KEYS.DAILY_REMINDER_TIME),
    storage.getString(STORAGE_KEYS.AUTO_SNAPSHOT_ENABLED),
    storage.getString(STORAGE_KEYS.AUTO_SNAPSHOT_FREQUENCY),
    storage.getString(STORAGE_KEYS.AUTO_SNAPSHOT_TIME),
    storage.getString(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED),
    storage.getString(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED),
    storage.getString(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED),
    storage.getString(STORAGE_KEYS.SECURITY_PIN_CODE),
    storage.getString(STORAGE_KEYS.HAS_SEEN_ONBOARDING),
  ]);

  const subscriptions = safeParseArray<any>(subscriptionsRaw).map(({ notificationId: _n, ...rest }) => rest);
  const debts = safeParseArray<any>(debtsRaw).map(({ notificationId: _n, ...rest }) => rest);
  const credits = safeParseArray<any>(creditsRaw).map(({ notificationId: _n, ...rest }) => rest);
  const currentNotifPrefs = await loadNotificationPreferences(storage);
  const portableNotifPrefs = toPortablePreferences(currentNotifPrefs);
  const dailySpending = safeParseArray<any>(dailySpendingRaw);
  const monthlyBudget = safeParseObject<any>(monthlyBudgetRaw);
  const customCategories = safeParseArray<any>(customCategoriesRaw);
  const customizedCategories = safeParseArray<any>(customizedCategoriesRaw);
  const incomeEntries = safeParseArray<any>(incomeEntriesRaw);
  const accounts = safeParseArray<any>(accountsRaw);
  const accountTransactions = safeParseArray<any>(accountTxsRaw);
  const accountCustomCategories = safeParseArray<string>(accountCustomCategoriesRaw);
  const sealedWalletItems = safeParseArray<any>(walletItemsRaw);
  const walletItems = sealedWalletItems.length > 0 ? await unsealWalletItems(sealedWalletItems) : [];

  const receiptImages: Record<string, string> = {};
  for (const item of dailySpending) {
    if (item && item.receiptImage && typeof item.receiptImage === 'string') {
      try {
        const fileInfo = await FileSystem.getInfoAsync(item.receiptImage);
        if (fileInfo.exists) {
          const rawName = item.receiptImage.split('/').pop();
          if (rawName) {
            const safeName = sanitizeFileName(rawName);
            const base64 = await FileSystem.readAsStringAsync(item.receiptImage, {
              encoding: FileSystem.EncodingType.Base64,
            });
            receiptImages[safeName] = base64;
          }
        }
      } catch {}
    }
  }

  const walletImages: Record<string, string> = {};
  for (const wItem of walletItems) {
    for (const uri of [wItem?.frontImageUri, wItem?.backImageUri]) {
      if (uri && typeof uri === 'string') {
        try {
          const fileInfo = await FileSystem.getInfoAsync(uri);
          if (fileInfo.exists) {
            const rawName = uri.split('/').pop();
            if (rawName) {
              const safeName = sanitizeFileName(rawName);
              const base64 = await FileSystem.readAsStringAsync(uri, {
                encoding: FileSystem.EncodingType.Base64,
              });
              walletImages[safeName] = base64;
            }
          }
        } catch {}
      }
    }
  }

  const receiptImagesCount = Object.keys(receiptImages).length;
  const walletImagesCount = Object.keys(walletImages).length;
  const appVersion = Constants.expoConfig?.version || '2.24.0';

  return {
    version: appVersion,
    schemaVersion: 7,
    exportedAt: new Date().toISOString(),
    platform: Platform.OS,
    triggerType,
    metadata: {
      totalSubscriptions: subscriptions.length,
      totalDebts: debts.length,
      totalCredits: credits.length,
      totalDailySpending: dailySpending.length,
      totalCustomCategories: customCategories.length,
      totalIncomeEntries: incomeEntries.length,
      totalAccounts: accounts.length,
      totalAccountTransactions: accountTransactions.length,
      totalWalletItems: walletItems.length,
      totalReceiptImages: receiptImagesCount,
      totalWalletImages: walletImagesCount,
    },
    subscriptions,
    debts,
    credits,
    dailySpending,
    monthlyBudget,
    customCategories,
    customizedCategories: customizedCategories.length > 0 ? customizedCategories : undefined,
    incomeEntries,
    accounts,
    accountTransactions,
    accountCustomCategories,
    walletItems,
    receiptImages: receiptImagesCount > 0 ? receiptImages : undefined,
    walletImages: walletImagesCount > 0 ? walletImages : undefined,
    settings: {
      currency: currency || undefined,
      weekStartDay: weekStartDay || undefined,
      numberFormat: numberFormat || undefined,
      dateFormat: dateFormat || undefined,
      cardDensityMode: cardDensityMode || undefined,
      defaultPaymentMethod: defaultPaymentMethod || undefined,
      autoArchiveSettled: autoArchiveSettledRaw || undefined,
      themeMode: themeMode || undefined,
      accentColor: accentColor || undefined,
      defaultLaunchTab: defaultLaunchTab || undefined,
      privacyModeEnabled: parseOptionalBool(privacyModeRaw),
      privacyScreenEnabled: parseOptionalBool(privacyScreenRaw),
      dailyRemindersEnabled: parseOptionalBool(dailyReminderRaw),
      notifDebtsEnabled: parseOptionalBool(notifDebtsRaw),
      notifSubscriptionsEnabled: parseOptionalBool(notifSubsRaw),
      notifSpendingEnabled: parseOptionalBool(notifSpendingRaw),
      notifCreditsEnabled: parseOptionalBool(notifCreditsRaw),
      notifAccountsEnabled: parseOptionalBool(notifAccountsRaw),
      notifSmartTimingEnabled: parseOptionalBool(notifSmartTimingRaw),
      morningReminderTime: morningTime || undefined,
      middayReminderTime: middayTime || undefined,
      dailyReminderTime: dailyTime || undefined,
      notificationPreferences: portableNotifPrefs,
      autoSnapshotEnabled: parseOptionalBool(autoSnapshotRaw),
      autoSnapshotFrequency: autoSnapshotFrequency || undefined,
      autoSnapshotTime: autoSnapshotTime || undefined,
      encryptedBackupsEnabled: parseOptionalBool(encryptedBackupsRaw),
      cloudAutoBackupEnabled: parseOptionalBool(cloudAutoBackupRaw),
      biometricAuthEnabled: parseOptionalBool(biometricRaw),
      securityPinCode: securityPinCode || undefined,
      hasSeenOnboarding: parseOptionalBool(hasSeenOnboardingRaw),
    },
  };
};

export const exportAllData = async (password?: string): Promise<boolean> => {
  try {
    const exportData = await buildComprehensiveExportData('manual');

    const now = new Date();
    const dateStr = now.toISOString().split('T')[0];
    const timeStr = now.toTimeString().split(' ')[0].replace(/:/g, '');

    const encEnabled = (await storage.getString(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED)) === 'true';
    const masterPassword =
      password || (encEnabled ? await storage.getString(STORAGE_KEYS.BACKUP_MASTER_PASSWORD) : null);

    let content = JSON.stringify(exportData, null, 2);
    let fileName = `SubDebt_FullBackup_${dateStr}_${timeStr}.json`;

    if (masterPassword) {
      content = await encryptVaultData(content, masterPassword);
      fileName = `SubDebt_EncryptedBackup_${dateStr}_${timeStr}.json`;
    }

    const filePath = `${FileSystem.cacheDirectory}${fileName}`;
    await FileSystem.writeAsStringAsync(filePath, content, {
      encoding: FileSystem.EncodingType.UTF8,
    });

    const isAvailable = await Sharing.isAvailableAsync();
    if (isAvailable) {
      await Sharing.shareAsync(filePath, {
        mimeType: 'application/json',
        dialogTitle: masterPassword ? 'Export SubDebt Encrypted Vault Backup' : 'Export SubDebt Full Backup',
        UTI: 'public.json',
      });
      return true;
    }

    return false;
  } catch (error) {
    console.error('Full Backup Export failed:', error);
    return false;
  }
};
