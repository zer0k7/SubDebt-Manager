import {
  DEFAULT_PREFERENCES,
  DEFAULT_REMINDER_TIME,
  INITIAL_MIGRATION_STATE,
} from '../constants/notifications';
import { STORAGE_KEYS } from '../storage/keys';
import {
  MigrationState,
  NotificationPreferences,
  NotificationStorageAdapter,
  PortableNotificationPreferences,
} from '../types/notifications';
import { isValidTimeString } from './notificationDate';

function parseBool(value: string | null | undefined, fallback: boolean): boolean {
  if (value === 'true') return true;
  if (value === 'false') return false;
  return fallback;
}

function sanitizeLeadDays(raw: unknown, fallback: number[]): number[] {
  if (!Array.isArray(raw)) return [...fallback];
  const cleaned = Array.from(
    new Set(
      raw
        .filter((v) => typeof v === 'number' && Number.isFinite(v))
        .map((v) => Math.round(v))
        .filter((v) => v >= 0 && v <= 90)
    )
  ).sort((a, b) => b - a);
  return cleaned.length > 0 ? cleaned : [...fallback];
}

export function sanitizePreferences(
  raw: Partial<NotificationPreferences> | null | undefined,
  fallback: NotificationPreferences = DEFAULT_PREFERENCES
): NotificationPreferences {
  const categories = raw?.categories || fallback.categories;
  return {
    schemaVersion: 2,
    masterEnabled:
      typeof raw?.masterEnabled === 'boolean' ? raw.masterEnabled : fallback.masterEnabled,
    categories: {
      billsRecharges:
        typeof categories.billsRecharges === 'boolean'
          ? categories.billsRecharges
          : fallback.categories.billsRecharges,
      subscriptionsTrials:
        typeof categories.subscriptionsTrials === 'boolean'
          ? categories.subscriptionsTrials
          : fallback.categories.subscriptionsTrials,
      debts:
        typeof categories.debts === 'boolean' ? categories.debts : fallback.categories.debts,
      credits:
        typeof categories.credits === 'boolean'
          ? categories.credits
          : fallback.categories.credits,
      monthlyBudget:
        typeof categories.monthlyBudget === 'boolean'
          ? categories.monthlyBudget
          : fallback.categories.monthlyBudget,
      categoryBudgets:
        typeof categories.categoryBudgets === 'boolean'
          ? categories.categoryBudgets
          : fallback.categories.categoryBudgets,
    },
    reminderTime: isValidTimeString(raw?.reminderTime)
      ? raw.reminderTime
      : isValidTimeString(fallback.reminderTime)
      ? fallback.reminderTime
      : DEFAULT_REMINDER_TIME,
    defaultLeadDays: sanitizeLeadDays(raw?.defaultLeadDays, fallback.defaultLeadDays),
    privatePreview:
      typeof raw?.privatePreview === 'boolean' ? raw.privatePreview : fallback.privatePreview,
    updatedAt: typeof raw?.updatedAt === 'string' ? raw.updatedAt : fallback.updatedAt,
  };
}

export async function loadNotificationPreferences(
  store: NotificationStorageAdapter
): Promise<NotificationPreferences> {
  const rawV2 = await store.getString(STORAGE_KEYS.NOTIF_PREFERENCES_V2);
  if (rawV2) {
    try {
      const parsed = JSON.parse(rawV2);
      if (parsed && typeof parsed === 'object') {
        return sanitizePreferences(parsed, DEFAULT_PREFERENCES);
      }
    } catch {}
  }

  return await readLegacyPreferences(store);
}

export async function readLegacyPreferences(
  store: NotificationStorageAdapter
): Promise<NotificationPreferences> {
  const [
    masterRaw,
    subsRaw,
    debtsRaw,
    creditsRaw,
    spendingRaw,
    morningTimeRaw,
    dailyTimeRaw,
  ] = await Promise.all([
    store.getString(STORAGE_KEYS.DAILY_REMINDER_ENABLED),
    store.getString(STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED),
    store.getString(STORAGE_KEYS.NOTIF_DEBTS_ENABLED),
    store.getString(STORAGE_KEYS.NOTIF_CREDITS_ENABLED),
    store.getString(STORAGE_KEYS.NOTIF_SPENDING_ENABLED),
    store.getString(STORAGE_KEYS.MORNING_REMINDER_TIME),
    store.getString(STORAGE_KEYS.DAILY_REMINDER_TIME),
  ]);

  const masterEnabled = parseBool(masterRaw, true);
  const subsEnabled = parseBool(subsRaw, true);
  const debtsEnabled = parseBool(debtsRaw, true);
  const creditsEnabled = parseBool(creditsRaw, true);
  const spendingEnabled = parseBool(spendingRaw, true);

  const chosenTime = isValidTimeString(morningTimeRaw)
    ? morningTimeRaw
    : isValidTimeString(dailyTimeRaw)
    ? dailyTimeRaw
    : DEFAULT_REMINDER_TIME;

  return {
    schemaVersion: 2,
    masterEnabled,
    categories: {
      billsRecharges: subsEnabled,
      subscriptionsTrials: subsEnabled,
      debts: debtsEnabled,
      credits: creditsEnabled,
      monthlyBudget: spendingEnabled,
      categoryBudgets: false,
    },
    reminderTime: chosenTime,
    defaultLeadDays: [1, 0],
    privatePreview: false,
    updatedAt: new Date().toISOString(),
  };
}

export async function saveNotificationPreferences(
  store: NotificationStorageAdapter,
  prefs: NotificationPreferences
): Promise<NotificationPreferences> {
  const sanitized = sanitizePreferences(
    { ...prefs, updatedAt: new Date().toISOString() },
    DEFAULT_PREFERENCES
  );
  await store.set(STORAGE_KEYS.NOTIF_PREFERENCES_V2, JSON.stringify(sanitized));
  await store.set(STORAGE_KEYS.DAILY_REMINDER_ENABLED, String(sanitized.masterEnabled));
  return sanitized;
}

export async function loadMigrationState(
  store: NotificationStorageAdapter
): Promise<MigrationState> {
  const raw = await store.getString(STORAGE_KEYS.NOTIF_MIGRATION_STATE_V2);
  if (!raw) return { ...INITIAL_MIGRATION_STATE };
  try {
    const parsed = JSON.parse(raw);
    return {
      schemaVersion: 2,
      legacyInventoryDone: Boolean(parsed.legacyInventoryDone),
      legacyAlarmsCleaned: Boolean(parsed.legacyAlarmsCleaned),
      preferencesMigrated: Boolean(parsed.preferencesMigrated),
      budgetBaselineMigrated: Boolean(parsed.budgetBaselineMigrated),
      completedAt: typeof parsed.completedAt === 'string' ? parsed.completedAt : null,
      unobservableLegacyNote:
        typeof parsed.unobservableLegacyNote === 'string' ? parsed.unobservableLegacyNote : null,
    };
  } catch {
    return { ...INITIAL_MIGRATION_STATE };
  }
}

export async function saveMigrationState(
  store: NotificationStorageAdapter,
  state: MigrationState
): Promise<void> {
  await store.set(STORAGE_KEYS.NOTIF_MIGRATION_STATE_V2, JSON.stringify(state));
}

export function toPortablePreferences(prefs: NotificationPreferences): PortableNotificationPreferences {
  return {
    masterEnabled: prefs.masterEnabled,
    billsRecharges: prefs.categories.billsRecharges,
    subscriptionsTrials: prefs.categories.subscriptionsTrials,
    debts: prefs.categories.debts,
    credits: prefs.categories.credits,
    monthlyBudget: prefs.categories.monthlyBudget,
    categoryBudgets: prefs.categories.categoryBudgets,
    reminderTime: prefs.reminderTime,
    defaultLeadDays: prefs.defaultLeadDays,
    privatePreview: prefs.privatePreview,
  };
}

export function mergePortablePreferencesOnRestore(
  localCurrent: NotificationPreferences,
  incoming: PortableNotificationPreferences | null | undefined,
  legacyIncoming?: {
    dailyRemindersEnabled?: boolean;
    notifDebtsEnabled?: boolean;
    notifSubscriptionsEnabled?: boolean;
    notifSpendingEnabled?: boolean;
    notifCreditsEnabled?: boolean;
    morningReminderTime?: string;
    dailyReminderTime?: string;
  }
): NotificationPreferences {
  const preserveLocalMasterOff = localCurrent.masterEnabled === false;

  if (incoming && typeof incoming === 'object') {
    const nextTime = isValidTimeString(incoming.reminderTime)
      ? incoming.reminderTime
      : localCurrent.reminderTime;
    return sanitizePreferences(
      {
        schemaVersion: 2,
        masterEnabled: preserveLocalMasterOff
          ? false
          : typeof incoming.masterEnabled === 'boolean'
          ? incoming.masterEnabled
          : localCurrent.masterEnabled,
        categories: {
          billsRecharges:
            typeof incoming.billsRecharges === 'boolean'
              ? incoming.billsRecharges
              : localCurrent.categories.billsRecharges,
          subscriptionsTrials:
            typeof incoming.subscriptionsTrials === 'boolean'
              ? incoming.subscriptionsTrials
              : localCurrent.categories.subscriptionsTrials,
          debts:
            typeof incoming.debts === 'boolean'
              ? incoming.debts
              : localCurrent.categories.debts,
          credits:
            typeof incoming.credits === 'boolean'
              ? incoming.credits
              : localCurrent.categories.credits,
          monthlyBudget:
            typeof incoming.monthlyBudget === 'boolean'
              ? incoming.monthlyBudget
              : localCurrent.categories.monthlyBudget,
          categoryBudgets:
            typeof incoming.categoryBudgets === 'boolean'
              ? incoming.categoryBudgets
              : localCurrent.categories.categoryBudgets,
        },
        reminderTime: nextTime,
        defaultLeadDays: sanitizeLeadDays(incoming.defaultLeadDays, localCurrent.defaultLeadDays),
        privatePreview:
          typeof incoming.privatePreview === 'boolean'
            ? incoming.privatePreview
            : localCurrent.privatePreview,
        updatedAt: new Date().toISOString(),
      },
      localCurrent
    );
  }

  if (legacyIncoming && typeof legacyIncoming === 'object') {
    const nextTime = isValidTimeString(legacyIncoming.morningReminderTime)
      ? legacyIncoming.morningReminderTime
      : isValidTimeString(legacyIncoming.dailyReminderTime)
      ? legacyIncoming.dailyReminderTime
      : localCurrent.reminderTime;

    return sanitizePreferences(
      {
        schemaVersion: 2,
        masterEnabled: preserveLocalMasterOff
          ? false
          : typeof legacyIncoming.dailyRemindersEnabled === 'boolean'
          ? legacyIncoming.dailyRemindersEnabled
          : localCurrent.masterEnabled,
        categories: {
          billsRecharges:
            typeof legacyIncoming.notifSubscriptionsEnabled === 'boolean'
              ? legacyIncoming.notifSubscriptionsEnabled
              : localCurrent.categories.billsRecharges,
          subscriptionsTrials:
            typeof legacyIncoming.notifSubscriptionsEnabled === 'boolean'
              ? legacyIncoming.notifSubscriptionsEnabled
              : localCurrent.categories.subscriptionsTrials,
          debts:
            typeof legacyIncoming.notifDebtsEnabled === 'boolean'
              ? legacyIncoming.notifDebtsEnabled
              : localCurrent.categories.debts,
          credits:
            typeof legacyIncoming.notifCreditsEnabled === 'boolean'
              ? legacyIncoming.notifCreditsEnabled
              : localCurrent.categories.credits,
          monthlyBudget:
            typeof legacyIncoming.notifSpendingEnabled === 'boolean'
              ? legacyIncoming.notifSpendingEnabled
              : localCurrent.categories.monthlyBudget,
          categoryBudgets: localCurrent.categories.categoryBudgets,
        },
        reminderTime: nextTime,
        defaultLeadDays: localCurrent.defaultLeadDays,
        privatePreview: localCurrent.privatePreview,
        updatedAt: new Date().toISOString(),
      },
      localCurrent
    );
  }

  return localCurrent;
}
