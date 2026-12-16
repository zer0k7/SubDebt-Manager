import * as DocumentPicker from 'expo-document-picker';
import * as FileSystem from 'expo-file-system/legacy';
import * as Crypto from 'expo-crypto';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { rescheduleDailyReminder, checkAndTriggerBudgetAlerts } from './notificationHelpers';
import { ensureReceiptDirectoryExists } from './receiptHelper';
import { ensureWalletPhotoDirectoryExists, WALLET_PHOTOS_DIR } from './walletPhotos';
import { sealWalletItems, unsealWalletItems } from './walletSecurity';
import { isEncryptedVaultPayload, decryptVaultData } from './cryptoVault';
import { emitVaultRestored } from './vaultEvents';

export interface ImportResult {
  success: boolean;
  cancelled?: boolean;
  subscriptionsCount: number;
  debtsCount: number;
  creditsCount: number;
  spendingCount: number;
  categoriesCount: number;
  incomeCount?: number;
  accountsCount?: number;
  accountTransactionsCount?: number;
  walletItemsCount?: number;
  settingsRestored: boolean;
  isEncrypted?: boolean;
  encryptedContent?: string;
  error?: string;
}

const emptyImportResult = (overrides: Partial<ImportResult> = {}): ImportResult => ({
  success: false,
  subscriptionsCount: 0,
  debtsCount: 0,
  creditsCount: 0,
  spendingCount: 0,
  categoriesCount: 0,
  incomeCount: 0,
  accountsCount: 0,
  accountTransactionsCount: 0,
  walletItemsCount: 0,
  settingsRestored: false,
  ...overrides,
});

const safeParseArray = <T>(raw: string | null | undefined): T[] => {
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
};

const getItemIdentifier = (item: any): string => {
  if (!item || typeof item !== 'object') return '';
  return String(item.id || item._id || item.uuid || item.name || '');
};

const sanitizeFileName = (rawName: string): string =>
  rawName.replace(/[^a-zA-Z0-9._-]/g, '_');

const mergeByIds = async (storageKey: string, incoming: any[]): Promise<number> => {
  if (!incoming || incoming.length === 0) return 0;
  const existingRaw = await storage.getString(storageKey);
  const existing = safeParseArray<any>(existingRaw);
  const existingIds = new Set(existing.map(getItemIdentifier).filter(Boolean));

  const validNewItems: any[] = [];
  for (const item of incoming) {
    if (!item || typeof item !== 'object') continue;
    const identifier = getItemIdentifier(item);
    if (identifier && existingIds.has(identifier)) {
      continue;
    }
    const sanitizedItem = { ...item };
    if (!sanitizedItem.id && !sanitizedItem.name) {
      sanitizedItem.id = Crypto.randomUUID();
    }
    existingIds.add(getItemIdentifier(sanitizedItem));
    validNewItems.push(sanitizedItem);
  }

  const merged = [...existing, ...validNewItems];
  await storage.set(storageKey, JSON.stringify(merged));
  return validNewItems.length;
};

export const pickAndImportData = async (
  mode: 'merge' | 'replace' = 'merge',
  password?: string
): Promise<ImportResult> => {
  try {
    const result = await DocumentPicker.getDocumentAsync({
      type: ['application/json', '*/*'],
      copyToCacheDirectory: true,
    });

    if (result.canceled || !result.assets || result.assets.length === 0) {
      return emptyImportResult({
        cancelled: true,
        error: 'User cancelled file selection',
      });
    }

    const file = result.assets[0];
    const fileContent = await FileSystem.readAsStringAsync(file.uri);
    let data: any;

    try {
      data = JSON.parse(fileContent);
    } catch {
      return emptyImportResult({
        error: 'Selected file is not valid JSON data',
      });
    }

    if (isEncryptedVaultPayload(data)) {
      if (!password) {
        return emptyImportResult({
          isEncrypted: true,
          encryptedContent: fileContent,
          error: 'ENCRYPTED_VAULT_PASSWORD_REQUIRED',
        });
      }
      const decryptedStr = await decryptVaultData(fileContent, password);
      data = JSON.parse(decryptedStr);
    }

    return await importDataObj(data, mode);
  } catch (error) {
    return emptyImportResult({
      error: error instanceof Error ? error.message : 'Import failed',
    });
  }
};

export const importEncryptedPayload = async (
  encryptedJson: string,
  password: string,
  mode: 'merge' | 'replace' = 'merge'
): Promise<ImportResult> => {
  try {
    const decryptedJson = await decryptVaultData(encryptedJson, password);
    const data = JSON.parse(decryptedJson);
    return await importDataObj(data, mode);
  } catch (error) {
    return emptyImportResult({
      error: error instanceof Error ? error.message : 'Decryption failed',
    });
  }
};

const restoreReceiptImages = async (receiptImagesMap?: Record<string, string>): Promise<void> => {
  if (!receiptImagesMap || typeof receiptImagesMap !== 'object') return;
  try {
    await ensureReceiptDirectoryExists();
    const entries = Object.entries(receiptImagesMap);
    for (const [rawName, base64Data] of entries) {
      if (rawName && typeof base64Data === 'string') {
        try {
          const safeName = sanitizeFileName(rawName.split('/').pop() || rawName);
          const targetUri = `${FileSystem.documentDirectory}receipts/${safeName}`;
          await FileSystem.writeAsStringAsync(targetUri, base64Data, {
            encoding: FileSystem.EncodingType.Base64,
          });
        } catch {}
      }
    }
  } catch {}
};

const sanitizeDailySpending = (items: any[]): any[] => {
  const receiptsDir = `${FileSystem.documentDirectory}receipts/`;
  return items.map((item) => {
    if (item && item.receiptImage && typeof item.receiptImage === 'string') {
      const rawName = item.receiptImage.split('/').pop();
      if (rawName) {
        return {
          ...item,
          receiptImage: `${receiptsDir}${sanitizeFileName(rawName)}`,
        };
      }
    }
    return item;
  });
};

const restoreWalletImages = async (walletImagesMap?: Record<string, string>): Promise<void> => {
  if (!walletImagesMap || typeof walletImagesMap !== 'object') return;
  try {
    await ensureWalletPhotoDirectoryExists();
    for (const [rawName, base64Data] of Object.entries(walletImagesMap)) {
      if (rawName && typeof base64Data === 'string') {
        try {
          const safeName = sanitizeFileName(rawName.split('/').pop() || rawName);
          const targetUri = `${WALLET_PHOTOS_DIR}${safeName}`;
          await FileSystem.writeAsStringAsync(targetUri, base64Data, {
            encoding: FileSystem.EncodingType.Base64,
          });
        } catch {}
      }
    }
  } catch {}
};

const sanitizeWalletItemUris = (items: any[]): any[] => {
  return items.map((item) => {
    if (!item || typeof item !== 'object') return item;
    const nextItem = { ...item };
    for (const key of ['frontImageUri', 'backImageUri']) {
      const uri = nextItem[key];
      if (uri && typeof uri === 'string') {
        const rawName = uri.split('/').pop();
        if (rawName) {
          nextItem[key] = `${WALLET_PHOTOS_DIR}${sanitizeFileName(rawName)}`;
        }
      }
    }
    return nextItem;
  });
};

export const importDataObj = async (
  data: any,
  mode: 'merge' | 'replace' = 'merge'
): Promise<ImportResult> => {
  try {
    if (!data || typeof data !== 'object') {
      return emptyImportResult({ error: 'Invalid backup file format' });
    }

    await Promise.all([
      restoreReceiptImages(data.receiptImages),
      restoreWalletImages(data.walletImages),
    ]);

    const subscriptions = Array.isArray(data.subscriptions) ? data.subscriptions : [];
    const debts = Array.isArray(data.debts) ? data.debts : [];
    const credits = Array.isArray(data.credits) ? data.credits : [];
    const rawDailySpending = Array.isArray(data.dailySpending) ? data.dailySpending : [];
    const dailySpending = sanitizeDailySpending(rawDailySpending);
    const customCategories = Array.isArray(data.customCategories) ? data.customCategories : [];
    const incomeEntries = Array.isArray(data.incomeEntries) ? data.incomeEntries : [];
    const accounts = Array.isArray(data.accounts) ? data.accounts : [];
    const accountTransactions = Array.isArray(data.accountTransactions) ? data.accountTransactions : [];
    const rawWalletItems = Array.isArray(data.walletItems) ? data.walletItems : [];
    const incomingWalletItems = sanitizeWalletItemUris(rawWalletItems);
    const monthlyBudget = data.monthlyBudget;
    const settings = data.settings || {};

    let subCount = 0;
    let debtCount = 0;
    let credCount = 0;
    let spendCount = 0;
    let catCount = 0;
    let incomeCount = 0;
    let accCount = 0;
    let accTxCount = 0;
    let walletItemsCount = 0;
    let settingsRestored = false;

    if (mode === 'replace') {
      const sealedWallet = incomingWalletItems.length > 0 ? await sealWalletItems(incomingWalletItems) : [];
      await Promise.all([
        storage.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify(subscriptions)),
        storage.set(STORAGE_KEYS.DEBTS, JSON.stringify(debts)),
        storage.set(STORAGE_KEYS.CREDITS, JSON.stringify(credits)),
        storage.set(STORAGE_KEYS.DAILY_SPENDING, JSON.stringify(dailySpending)),
        storage.set(STORAGE_KEYS.CUSTOM_CATEGORIES, JSON.stringify(customCategories)),
        storage.set(STORAGE_KEYS.INCOME_ENTRIES, JSON.stringify(incomeEntries)),
        storage.set(STORAGE_KEYS.ACCOUNTS, JSON.stringify(accounts)),
        storage.set(STORAGE_KEYS.ACCOUNT_TRANSACTIONS, JSON.stringify(accountTransactions)),
        storage.set(STORAGE_KEYS.WALLET_ITEMS, JSON.stringify(sealedWallet)),
      ]);

      if (Array.isArray(data.accountCustomCategories)) {
        await storage.set(STORAGE_KEYS.ACCOUNT_CUSTOM_CATEGORIES, JSON.stringify(data.accountCustomCategories));
      } else {
        await storage.delete(STORAGE_KEYS.ACCOUNT_CUSTOM_CATEGORIES);
      }

      if (Array.isArray(data.customizedCategories) && data.customizedCategories.length > 0) {
        await storage.set(STORAGE_KEYS.CATEGORIES_CUSTOMIZED, JSON.stringify(data.customizedCategories));
      } else {
        await storage.delete(STORAGE_KEYS.CATEGORIES_CUSTOMIZED);
      }

      if (monthlyBudget) {
        await storage.set(STORAGE_KEYS.MONTHLY_BUDGET, JSON.stringify(monthlyBudget));
      } else {
        await storage.delete(STORAGE_KEYS.MONTHLY_BUDGET);
      }

      subCount = subscriptions.length;
      debtCount = debts.length;
      credCount = credits.length;
      spendCount = dailySpending.length;
      catCount = customCategories.length;
      incomeCount = incomeEntries.length;
      accCount = accounts.length;
      accTxCount = accountTransactions.length;
      walletItemsCount = incomingWalletItems.length;
    } else {
      subCount = await mergeByIds(STORAGE_KEYS.SUBSCRIPTIONS, subscriptions);
      debtCount = await mergeByIds(STORAGE_KEYS.DEBTS, debts);
      credCount = await mergeByIds(STORAGE_KEYS.CREDITS, credits);
      spendCount = await mergeByIds(STORAGE_KEYS.DAILY_SPENDING, dailySpending);
      catCount = await mergeByIds(STORAGE_KEYS.CUSTOM_CATEGORIES, customCategories);
      incomeCount = await mergeByIds(STORAGE_KEYS.INCOME_ENTRIES, incomeEntries);
      accCount = await mergeByIds(STORAGE_KEYS.ACCOUNTS, accounts);
      accTxCount = await mergeByIds(STORAGE_KEYS.ACCOUNT_TRANSACTIONS, accountTransactions);

      if (incomingWalletItems.length > 0) {
        const existingWalletRaw = await storage.getString(STORAGE_KEYS.WALLET_ITEMS);
        const existingSealed = safeParseArray<any>(existingWalletRaw);
        const existingUnsealed = existingSealed.length > 0 ? await unsealWalletItems(existingSealed) : [];
        const existingIds = new Set(existingUnsealed.map(getItemIdentifier).filter(Boolean));
        const addedItems: any[] = [];
        for (const wItem of incomingWalletItems) {
          if (!wItem || typeof wItem !== 'object') continue;
          const identifier = getItemIdentifier(wItem);
          if (identifier && existingIds.has(identifier)) continue;
          const nextW = { ...wItem };
          if (!nextW.id) nextW.id = Crypto.randomUUID();
          existingIds.add(getItemIdentifier(nextW));
          addedItems.push(nextW);
        }
        const mergedSealed = await sealWalletItems([...existingUnsealed, ...addedItems]);
        await storage.set(STORAGE_KEYS.WALLET_ITEMS, JSON.stringify(mergedSealed));
        walletItemsCount = addedItems.length;
      }

      if (Array.isArray(data.accountCustomCategories) && data.accountCustomCategories.length > 0) {
        const existingRaw = await storage.getString(STORAGE_KEYS.ACCOUNT_CUSTOM_CATEGORIES);
        const existingCats = safeParseArray<string>(existingRaw);
        const mergedCats = Array.from(new Set([...existingCats, ...data.accountCustomCategories]));
        await storage.set(STORAGE_KEYS.ACCOUNT_CUSTOM_CATEGORIES, JSON.stringify(mergedCats));
      }

      if (Array.isArray(data.customizedCategories) && data.customizedCategories.length > 0) {
        const existingCustomizedRaw = await storage.getString(STORAGE_KEYS.CATEGORIES_CUSTOMIZED);
        const existingCustomized = safeParseArray<any>(existingCustomizedRaw);
        const existingMap = new Map(existingCustomized.map((c: any) => [c.id || c.name, c]));
        for (const item of data.customizedCategories) {
          const key = item.id || item.name;
          if (key && !existingMap.has(key)) {
            existingCustomized.push(item);
          }
        }
        await storage.set(STORAGE_KEYS.CATEGORIES_CUSTOMIZED, JSON.stringify(existingCustomized));
      }

      if (monthlyBudget) {
        const existingBudgetRaw = await storage.getString(STORAGE_KEYS.MONTHLY_BUDGET);
        if (!existingBudgetRaw) {
          await storage.set(STORAGE_KEYS.MONTHLY_BUDGET, JSON.stringify(monthlyBudget));
        }
      }
    }

    if (settings && typeof settings === 'object') {
      if (settings.currency) await storage.set(STORAGE_KEYS.CURRENCY, settings.currency);
      if (settings.weekStartDay) await storage.set(STORAGE_KEYS.WEEK_START_DAY, settings.weekStartDay);
      if (settings.numberFormat) await storage.set(STORAGE_KEYS.NUMBER_FORMAT, settings.numberFormat);
      if (settings.dateFormat) await storage.set(STORAGE_KEYS.DATE_FORMAT, settings.dateFormat);
      if (settings.cardDensityMode) await storage.set(STORAGE_KEYS.CARD_DENSITY_MODE, settings.cardDensityMode);
      if (settings.defaultPaymentMethod) await storage.set(STORAGE_KEYS.DEFAULT_PAYMENT_METHOD, settings.defaultPaymentMethod);
      if (settings.autoArchiveSettled !== undefined) await storage.set(STORAGE_KEYS.AUTO_ARCHIVE_SETTLED, String(settings.autoArchiveSettled));
      if (settings.themeMode) await storage.set(STORAGE_KEYS.APP_THEME, settings.themeMode);
      if (settings.accentColor) await storage.set(STORAGE_KEYS.APP_ACCENT_COLOR, settings.accentColor);
      if (settings.defaultLaunchTab) await storage.set(STORAGE_KEYS.DEFAULT_LAUNCH_TAB, settings.defaultLaunchTab);
      if (settings.privacyModeEnabled !== undefined) await storage.set(STORAGE_KEYS.PRIVACY_MODE_ENABLED, String(settings.privacyModeEnabled));
      if (settings.privacyScreenEnabled !== undefined) await storage.set(STORAGE_KEYS.PRIVACY_SCREEN_ENABLED, String(settings.privacyScreenEnabled));
      if (settings.dailyRemindersEnabled !== undefined) await storage.set(STORAGE_KEYS.DAILY_REMINDER_ENABLED, String(settings.dailyRemindersEnabled));
      if (settings.notifDebtsEnabled !== undefined) await storage.set(STORAGE_KEYS.NOTIF_DEBTS_ENABLED, String(settings.notifDebtsEnabled));
      if (settings.notifSubscriptionsEnabled !== undefined) await storage.set(STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED, String(settings.notifSubscriptionsEnabled));
      if (settings.notifSpendingEnabled !== undefined) await storage.set(STORAGE_KEYS.NOTIF_SPENDING_ENABLED, String(settings.notifSpendingEnabled));
      if (settings.notifCreditsEnabled !== undefined) await storage.set(STORAGE_KEYS.NOTIF_CREDITS_ENABLED, String(settings.notifCreditsEnabled));
      if (settings.notifAccountsEnabled !== undefined) await storage.set(STORAGE_KEYS.NOTIF_ACCOUNTS_ENABLED, String(settings.notifAccountsEnabled));
      if (settings.notifSmartTimingEnabled !== undefined) await storage.set(STORAGE_KEYS.NOTIF_SMART_TIMING_ENABLED, String(settings.notifSmartTimingEnabled));
      if (settings.morningReminderTime) await storage.set(STORAGE_KEYS.MORNING_REMINDER_TIME, settings.morningReminderTime);
      if (settings.middayReminderTime) await storage.set(STORAGE_KEYS.MIDDAY_REMINDER_TIME, settings.middayReminderTime);
      if (settings.dailyReminderTime) await storage.set(STORAGE_KEYS.DAILY_REMINDER_TIME, settings.dailyReminderTime);
      if (settings.autoSnapshotEnabled !== undefined) await storage.set(STORAGE_KEYS.AUTO_SNAPSHOT_ENABLED, String(settings.autoSnapshotEnabled));
      if (settings.autoSnapshotFrequency) await storage.set(STORAGE_KEYS.AUTO_SNAPSHOT_FREQUENCY, settings.autoSnapshotFrequency);
      if (settings.autoSnapshotTime) await storage.set(STORAGE_KEYS.AUTO_SNAPSHOT_TIME, settings.autoSnapshotTime);
      if (settings.encryptedBackupsEnabled !== undefined) await storage.set(STORAGE_KEYS.ENCRYPTED_BACKUPS_ENABLED, String(settings.encryptedBackupsEnabled));
      if (settings.cloudAutoBackupEnabled !== undefined) await storage.set(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED, String(settings.cloudAutoBackupEnabled));
      if (settings.biometricAuthEnabled !== undefined) await storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, String(settings.biometricAuthEnabled));
      if (settings.securityPinCode) await storage.set(STORAGE_KEYS.SECURITY_PIN_CODE, settings.securityPinCode);
      if (settings.hasSeenOnboarding !== undefined) await storage.set(STORAGE_KEYS.HAS_SEEN_ONBOARDING, String(settings.hasSeenOnboarding));
      settingsRestored = true;
    }

    await rescheduleDailyReminder().catch(() => {});
    await checkAndTriggerBudgetAlerts().catch(() => {});
    emitVaultRestored();

    return {
      success: true,
      subscriptionsCount: subCount,
      debtsCount: debtCount,
      creditsCount: credCount,
      spendingCount: spendCount,
      categoriesCount: catCount,
      incomeCount,
      accountsCount: accCount,
      accountTransactionsCount: accTxCount,
      walletItemsCount,
      settingsRestored,
    };
  } catch (error) {
    return emptyImportResult({
      error: error instanceof Error ? error.message : 'Import failed',
    });
  }
};
