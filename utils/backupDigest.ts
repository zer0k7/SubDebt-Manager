import * as Crypto from 'expo-crypto';
import { ComprehensiveExportData } from './exportData';

export const getLocalDateKey = (date: Date = new Date()): string => {
  const yyyy = date.getFullYear();
  const mm = String(date.getMonth() + 1).padStart(2, '0');
  const dd = String(date.getDate()).padStart(2, '0');
  return `${yyyy}-${mm}-${dd}`;
};

export const getPreviousLocalDateKey = (date: Date = new Date()): string => {
  const prev = new Date(date.getTime());
  prev.setDate(prev.getDate() - 1);
  return getLocalDateKey(prev);
};

export const computeShortSha256 = async (value: string, length: number = 16): Promise<string> => {
  const digest = await Crypto.digestStringAsync(Crypto.CryptoDigestAlgorithm.SHA256, value);
  return digest.slice(0, length);
};

export const computeVaultDataDigest = async (
  data: ComprehensiveExportData
): Promise<string> => {
  const receiptDigestEntries = await Promise.all(
    Object.keys(data.receiptImages || {})
      .sort()
      .map(async (name) => [name, await computeShortSha256(data.receiptImages![name], 16)])
  );

  const walletDigestEntries = await Promise.all(
    Object.keys(data.walletImages || {})
      .sort()
      .map(async (name) => [name, await computeShortSha256(data.walletImages![name], 16)])
  );

  const canonicalPayload = {
    subscriptions: data.subscriptions,
    debts: data.debts,
    credits: data.credits,
    dailySpending: data.dailySpending,
    monthlyBudget: data.monthlyBudget,
    customCategories: data.customCategories,
    customizedCategories: data.customizedCategories,
    incomeEntries: data.incomeEntries,
    accounts: data.accounts,
    accountTransactions: data.accountTransactions,
    accountCustomCategories: data.accountCustomCategories,
    walletItems: data.walletItems,
    receiptDigestEntries,
    walletDigestEntries,
    settings: data.settings,
  };

  return Crypto.digestStringAsync(
    Crypto.CryptoDigestAlgorithm.SHA256,
    JSON.stringify(canonicalPayload)
  );
};

export interface DailyScheduleCheckInput {
  lastAutoDate: string | null;
  todayStr: string;
  yesterdayStr: string;
  currentHour: number;
  currentHash: string;
  lastHash: string | null;
  targetHour?: number;
}

export const shouldRunDailyAutoBackup = ({
  lastAutoDate,
  todayStr,
  yesterdayStr,
  currentHour,
  currentHash,
  lastHash,
  targetHour = 22,
}: DailyScheduleCheckInput): boolean => {
  if (!lastHash) {
    return true;
  }

  if (currentHash === lastHash) {
    return false;
  }

  if (lastAutoDate === todayStr) {
    return false;
  }

  if (!lastAutoDate || lastAutoDate < yesterdayStr) {
    return true;
  }

  return currentHour >= targetHour;
};
