import {
  CHANNEL_DEFINITIONS,
  LEGACY_DATA_TYPES,
  LEGACY_TRIGGER_TYPES,
  MAX_ELAPSED_STAGE_KEYS,
  MAX_SYNC_RETRIES,
  NOTIFICATION_CHANNELS,
  NOTIFICATION_NAMESPACE,
  NOTIFICATION_SCHEMA_VERSION,
  RETIRED_LEGACY_CHANNEL_IDS,
  TEST_NOTIFICATION_BODY,
  TEST_NOTIFICATION_TITLE,
  TEST_REMINDER_DELAY_SECONDS,
} from '../constants/notifications';
import { STORAGE_KEYS } from '../storage/keys';
import { storage as defaultStorage } from '../storage/mmkv';
import {
  BudgetConfigLike,
  BudgetEvaluationInput,
  BudgetEvaluationResult,
  CreditRecordLike,
  DebtRecordLike,
  MigrationState,
  NotificationAdapter,
  NotificationChannelId,
  NotificationDiagnostics,
  NotificationPreferences,
  NotificationRegistry,
  NotificationSnapshot,
  NotificationStorageAdapter,
  NotificationSyncResult,
  NotificationSyncStatus,
  PendingOSNotification,
  PermissionState,
  RegistryEntry,
  SpendingRecordLike,
  SubscriptionRecordLike,
} from '../types/notifications';
import { createExpoNotificationAdapter } from './notificationAdapter';
import {
  buildBudgetEventId,
  computeBudgetCrossings,
  establishBaselineInState,
  loadBudgetAlertState,
  saveBudgetAlertState,
} from './notificationBudget';
import { buildBudgetCopy } from './notificationCopy';
import { getDeviceLocale, getDeviceTimeZone } from './notificationDate';
import { planNotifications, resolveItemOpaqueHash } from './notificationPlanner';
import {
  loadMigrationState,
  loadNotificationPreferences,
  readLegacyPreferences,
  saveMigrationState,
  saveNotificationPreferences,
} from './notificationPreferences';

const EMPTY_STATUS: NotificationSyncStatus = {
  lastSyncedAt: null,
  lastAttemptAt: null,
  pendingCount: 0,
  deferredCount: 0,
  earliestDeferredAtMs: null,
  nextFireAtMs: null,
  nextLabel: null,
  lastError: null,
  unsynced: false,
  retryCount: 0,
  pendingCleanupIds: [],
  revision: 0,
};

const EMPTY_REGISTRY: NotificationRegistry = {
  schemaVersion: 2,
  entries: {},
};

const LEGACY_ID_STORAGE_KEYS = [
  STORAGE_KEYS.NOTIF_DAILY_REMINDER_ID_LEGACY,
  STORAGE_KEYS.NOTIF_MORNING_REMINDER_ID_LEGACY,
  STORAGE_KEYS.NOTIF_AFTERNOON_REMINDER_ID_LEGACY,
  STORAGE_KEYS.NOTIF_EVENING_REMINDER_ID_LEGACY,
];

const OBSOLETE_LEGACY_PREF_KEYS = [
  STORAGE_KEYS.NOTIF_ACCOUNTS_ENABLED,
  STORAGE_KEYS.NOTIF_SMART_TIMING_ENABLED,
  STORAGE_KEYS.MORNING_REMINDER_TIME,
  STORAGE_KEYS.MIDDAY_REMINDER_TIME,
  STORAGE_KEYS.DAILY_REMINDER_TIME,
  STORAGE_KEYS.NOTIF_DEBTS_ENABLED,
  STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED,
  STORAGE_KEYS.NOTIF_SPENDING_ENABLED,
  STORAGE_KEYS.NOTIF_CREDITS_ENABLED,
  STORAGE_KEYS.NOTIF_LAST_BUDGET_THRESHOLD_LEGACY,
  STORAGE_KEYS.NOTIF_LAST_CAT_BUDGET_ALERTS_LEGACY,
];

export function isOwnedIdentifier(identifier: string): boolean {
  return identifier.startsWith(`${NOTIFICATION_NAMESPACE}:`);
}

export function isOwnedPending(
  req: PendingOSNotification,
  registry: NotificationRegistry
): boolean {
  if (isOwnedIdentifier(req.identifier)) return true;
  if (registry.entries[req.identifier]) return true;
  const ns = req.data?.ns;
  return ns === NOTIFICATION_NAMESPACE;
}

export function isLegacyPending(
  req: PendingOSNotification,
  legacyIds: Set<string>,
  registry: NotificationRegistry
): boolean {
  if (isOwnedPending(req, registry)) return false;
  if (legacyIds.has(req.identifier)) return true;
  if (req.channelId && (RETIRED_LEGACY_CHANNEL_IDS as readonly string[]).includes(req.channelId)) {
    return true;
  }
  if (req.triggerType && LEGACY_TRIGGER_TYPES.has(req.triggerType)) {
    return true;
  }
  const dataType = typeof req.data?.type === 'string' ? req.data.type : '';
  if (dataType && LEGACY_DATA_TYPES.has(dataType)) {
    return true;
  }
  return false;
}

function safeJsonParseArray<T>(raw: string | null): { items: T[]; error?: string } {
  if (raw === null) return { items: [] };
  try {
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) {
      return { items: [], error: 'Stored collection is not an array' };
    }
    return { items: parsed };
  } catch {
    return { items: [], error: 'Failed to parse stored collection' };
  }
}

function safeJsonParseObject<T>(raw: string | null): { value: T | null; error?: string } {
  if (raw === null) return { value: null };
  try {
    const parsed = JSON.parse(raw);
    if (typeof parsed !== 'object' || parsed === null) {
      return { value: null, error: 'Stored object is invalid' };
    }
    return { value: parsed as T };
  } catch {
    return { value: null, error: 'Failed to parse stored object' };
  }
}

function channelIdForCategory(category: string): NotificationChannelId {
  if (category === 'bills_recharges') return NOTIFICATION_CHANNELS.BILLS;
  if (category === 'subscriptions_trials') return NOTIFICATION_CHANNELS.SUBSCRIPTIONS;
  if (category === 'debts') return NOTIFICATION_CHANNELS.DEBTS;
  if (category === 'credits') return NOTIFICATION_CHANNELS.CREDITS;
  if (category === 'budget') return NOTIFICATION_CHANNELS.SPENDING;
  return NOTIFICATION_CHANNELS.DEFAULT;
}

export interface NotificationEngine {
  init(): Promise<void>;
  getForegroundDecision(): { shouldShow: boolean; shouldPlaySound: boolean };
  getPreferences(): Promise<NotificationPreferences>;
  updatePreferences(
    updater: Omit<Partial<NotificationPreferences>, 'categories'> & {
      categories?: Partial<NotificationPreferences['categories']>;
    }
  ): Promise<NotificationSyncResult>;
  setMasterEnabled(enabled: boolean): Promise<NotificationSyncResult>;
  setCategoryEnabled(
    key: keyof NotificationPreferences['categories'],
    enabled: boolean
  ): Promise<NotificationSyncResult>;
  setReminderTime(time24: string): Promise<NotificationSyncResult>;
  setDefaultLeadDays(days: number[]): Promise<NotificationSyncResult>;
  setPrivatePreview(privatePreview: boolean): Promise<NotificationSyncResult>;
  requestPermissionAndSync(): Promise<{ permission: PermissionState; result: NotificationSyncResult }>;
  sync(options?: { forceRebuild?: boolean; reason?: string }): Promise<NotificationSyncResult>;
  repairReminders(): Promise<NotificationSyncResult>;
  evaluateBudgetCrossings(input: BudgetEvaluationInput): Promise<BudgetEvaluationResult>;
  establishBudgetBaseline(entries?: SpendingRecordLike[]): Promise<void>;
  sendTestReminder(channelId?: NotificationChannelId): Promise<{
    success: boolean;
    scheduledAtMs?: number;
    error?: string;
  }>;
  cancelTestReminder(): Promise<void>;
  getDiagnostics(): Promise<NotificationDiagnostics>;
  recordElapsedStage(stageKey: string): Promise<void>;
  wipeOwnedNotifications(): Promise<void>;
  handlePostRestore(options?: { resetBudgetBaseline?: boolean }): Promise<NotificationSyncResult>;
}

export function createNotificationEngine(
  adapter: NotificationAdapter,
  store: NotificationStorageAdapter
): NotificationEngine {
  let revision = 0;
  let masterGate = true;
  let privatePreviewGate = true;
  let initialized = false;
  let queuePromise: Promise<void> = Promise.resolve();
  let dirtyPending = false;
  let dirtyForceRebuild = false;
  let lastResult: NotificationSyncResult | null = null;
  let lastSyncStatus: NotificationSyncStatus = { ...EMPTY_STATUS };
  let lastDeferredSnapshot: NotificationDiagnostics['deferred'] = [];
  let cachedTestId: string | null = null;
  let cachedTestAtMs: number | null = null;
  let listeners = false;
  let hydrationPromise: Promise<void> | null = null;

  const loadRegistry = async (): Promise<NotificationRegistry> => {
    const raw = await store.getString(STORAGE_KEYS.NOTIF_REGISTRY_V2);
    if (!raw) return { ...EMPTY_REGISTRY, entries: {} };
    try {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed === 'object' && parsed.entries && typeof parsed.entries === 'object') {
        return { schemaVersion: 2, entries: parsed.entries };
      }
    } catch {}
    return { ...EMPTY_REGISTRY, entries: {} };
  };

  const saveRegistry = async (registry: NotificationRegistry): Promise<void> => {
    await store.set(STORAGE_KEYS.NOTIF_REGISTRY_V2, JSON.stringify(registry));
  };

  const loadSyncStatus = async (): Promise<NotificationSyncStatus> => {
    const raw = await store.getString(STORAGE_KEYS.NOTIF_SYNC_STATUS_V2);
    if (!raw) return { ...EMPTY_STATUS };
    try {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed === 'object') {
        return {
          ...EMPTY_STATUS,
          ...parsed,
          pendingCleanupIds: Array.isArray(parsed.pendingCleanupIds) ? parsed.pendingCleanupIds : [],
        };
      }
    } catch {}
    return { ...EMPTY_STATUS };
  };

  const saveSyncStatus = async (status: NotificationSyncStatus): Promise<void> => {
    lastSyncStatus = status;
    await store.set(STORAGE_KEYS.NOTIF_SYNC_STATUS_V2, JSON.stringify(status));
  };

  const loadElapsedStageKeys = async (): Promise<string[]> => {
    const raw = await store.getString(STORAGE_KEYS.NOTIF_DISMISSED_STAGE_KEYS_V2);
    if (!raw) return [];
    try {
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed.filter((v) => typeof v === 'string') : [];
    } catch {
      return [];
    }
  };

  const saveElapsedStageKeys = async (keys: string[]): Promise<void> => {
    const trimmed = keys.slice(-MAX_ELAPSED_STAGE_KEYS);
    await store.set(STORAGE_KEYS.NOTIF_DISMISSED_STAGE_KEYS_V2, JSON.stringify(trimmed));
  };

  const loadLegacyStoredIds = async (): Promise<Set<string>> => {
    const ids = new Set<string>();
    const rawValues = await Promise.all(LEGACY_ID_STORAGE_KEYS.map((k) => store.getString(k)));
    for (const val of rawValues) {
      if (val && val.trim()) {
        for (const part of val.split(',')) {
          const clean = part.trim();
          if (clean) ids.add(clean);
        }
      }
    }

    const collectItemNotifIds = async (key: string) => {
      try {
        const raw = await store.getString(key);
        if (!raw) return;
        const parsed = JSON.parse(raw);
        if (!Array.isArray(parsed)) return;
        for (const item of parsed) {
          if (item && typeof item.notificationId === 'string' && item.notificationId.trim()) {
            for (const part of item.notificationId.split(',')) {
              const clean = part.trim();
              if (clean) ids.add(clean);
            }
          }
        }
      } catch {}
    };

    await Promise.all([
      collectItemNotifIds(STORAGE_KEYS.SUBSCRIPTIONS),
      collectItemNotifIds(STORAGE_KEYS.DEBTS),
      collectItemNotifIds(STORAGE_KEYS.CREDITS),
    ]);

    return ids;
  };

  const readSnapshot = async (): Promise<NotificationSnapshot> => {
    const prefs = await loadNotificationPreferences(store);
    masterGate = prefs.masterEnabled;
    privatePreviewGate = prefs.privatePreview;

    let dataLoadError: string | undefined;

    let subsRaw: string | null = null;
    let debtsRaw: string | null = null;
    let creditsRaw: string | null = null;
    let budgetRaw: string | null = null;
    let currencyRaw: string | null = null;
    let numberFormatRaw: string | null = null;
    let dateFormatRaw: string | null = null;

    try {
      [
        subsRaw,
        debtsRaw,
        creditsRaw,
        budgetRaw,
        currencyRaw,
        numberFormatRaw,
        dateFormatRaw,
      ] = await Promise.all([
        store.getString(STORAGE_KEYS.SUBSCRIPTIONS),
        store.getString(STORAGE_KEYS.DEBTS),
        store.getString(STORAGE_KEYS.CREDITS),
        store.getString(STORAGE_KEYS.MONTHLY_BUDGET),
        store.getString(STORAGE_KEYS.CURRENCY),
        store.getString(STORAGE_KEYS.NUMBER_FORMAT),
        store.getString(STORAGE_KEYS.DATE_FORMAT),
      ]);
    } catch (err) {
      dataLoadError = err instanceof Error ? err.message : 'Unable to read stored financial data';
    }

    const subsParsed = safeJsonParseArray<SubscriptionRecordLike>(subsRaw);
    const debtsParsed = safeJsonParseArray<DebtRecordLike>(debtsRaw);
    const creditsParsed = safeJsonParseArray<CreditRecordLike>(creditsRaw);
    const budgetParsed = safeJsonParseObject<BudgetConfigLike>(budgetRaw);

    if (!dataLoadError) {
      dataLoadError = subsParsed.error || debtsParsed.error || creditsParsed.error;
    }

    const elapsedStageKeys = await loadElapsedStageKeys();
    const numFmt =
      numberFormatRaw === 'european' || numberFormatRaw === 'space' ? numberFormatRaw : 'standard';
    const dtFmt =
      dateFormatRaw === 'MM/DD/YYYY' || dateFormatRaw === 'YYYY-MM-DD' ? dateFormatRaw : 'DD/MM/YYYY';

    return {
      revision,
      hydrated: true,
      preferences: prefs,
      subscriptions: subsParsed.items,
      debts: debtsParsed.items,
      credits: creditsParsed.items,
      budget: budgetParsed.value,
      currencyCode: currencyRaw || 'INR',
      locale: adapter.getLocale() || getDeviceLocale(),
      numberFormat: numFmt,
      dateFormat: dtFmt,
      timeZone: adapter.getTimeZone() || getDeviceTimeZone(),
      elapsedStageKeys,
      dataLoadError,
    };
  };

  const dismissPresentedByPredicate = async (
    predicate: (n: { identifier: string; channelId?: string | null; data?: Record<string, unknown> | null }) => boolean
  ): Promise<string[]> => {
    const errors: string[] = [];
    try {
      const presented = await adapter.getPresented();
      for (const n of presented) {
        if (predicate(n)) {
          try {
            await adapter.dismiss(n.identifier);
          } catch (err) {
            errors.push(err instanceof Error ? err.message : `Failed to dismiss ${n.identifier}`);
          }
        }
      }
    } catch {}
    return errors;
  };

  const runMigrationIfNeeded = async (): Promise<MigrationState> => {
    const state = await loadMigrationState(store);
    if (
      state.legacyInventoryDone &&
      state.legacyAlarmsCleaned &&
      state.preferencesMigrated &&
      state.budgetBaselineMigrated
    ) {
      return state;
    }

    let nextState: MigrationState = { ...state };

    if (!nextState.preferencesMigrated) {
      const existingV2 = await store.getString(STORAGE_KEYS.NOTIF_PREFERENCES_V2);
      if (!existingV2) {
        const legacyPrefs = await readLegacyPreferences(store);
        await saveNotificationPreferences(store, legacyPrefs);
        masterGate = legacyPrefs.masterEnabled;
        privatePreviewGate = legacyPrefs.privatePreview;
      }
      nextState.preferencesMigrated = true;
      await saveMigrationState(store, nextState);
    }

    if (!nextState.legacyInventoryDone || !nextState.legacyAlarmsCleaned) {
      const registry = await loadRegistry();
      const legacyIds = await loadLegacyStoredIds();
      let pending: PendingOSNotification[] = [];
      let readFailed = false;
      try {
        pending = await adapter.getAllScheduled();
      } catch {
        readFailed = true;
      }

      if (!readFailed) {
        nextState.legacyInventoryDone = true;
        const legacyMatches = pending.filter((p) => isLegacyPending(p, legacyIds, registry));
        let allCleaned = true;
        const failedIds: string[] = [];

        for (const leg of legacyMatches) {
          try {
            await adapter.cancel(leg.identifier);
          } catch {
            allCleaned = false;
            failedIds.push(leg.identifier);
          }
        }

        for (const legacyId of legacyIds) {
          if (!isOwnedIdentifier(legacyId) && !pending.some((p) => p.identifier === legacyId)) {
            try {
              await adapter.cancel(legacyId);
            } catch {}
          }
        }

        await dismissPresentedByPredicate((n) => {
          const dataType = typeof n.data?.type === 'string' ? n.data.type : '';
          return (
            legacyIds.has(n.identifier) ||
            LEGACY_DATA_TYPES.has(dataType) ||
            (Boolean(n.channelId) &&
              (RETIRED_LEGACY_CHANNEL_IDS as readonly string[]).includes(n.channelId as string))
          );
        });

        if (allCleaned) {
          nextState.legacyAlarmsCleaned = true;
          nextState.unobservableLegacyNote =
            legacyIds.size > 0 && legacyMatches.length === 0
              ? 'Legacy alarms were removed where observable; any overwritten OS alarms without metadata may expire silently.'
              : null;
          for (const key of LEGACY_ID_STORAGE_KEYS) {
            await store.delete(key);
          }
          for (const key of OBSOLETE_LEGACY_PREF_KEYS) {
            await store.delete(key);
          }
        } else {
          const status = await loadSyncStatus();
          status.pendingCleanupIds = Array.from(new Set([...status.pendingCleanupIds, ...failedIds]));
          status.unsynced = true;
          await saveSyncStatus(status);
        }
        await saveMigrationState(store, nextState);
      }
    }

    if (!nextState.budgetBaselineMigrated) {
      try {
        const [spendingRaw, budgetRaw, currencyRaw, budgetState] = await Promise.all([
          store.getString(STORAGE_KEYS.DAILY_SPENDING),
          store.getString(STORAGE_KEYS.MONTHLY_BUDGET),
          store.getString(STORAGE_KEYS.CURRENCY),
          loadBudgetAlertState(store),
        ]);
        const entries = safeJsonParseArray<SpendingRecordLike>(spendingRaw).items;
        const budget = safeJsonParseObject<BudgetConfigLike>(budgetRaw).value;
        const nextBudgetState = establishBaselineInState({
          state: budgetState,
          entries,
          budget,
          currencyCode: currencyRaw || 'INR',
          nowMs: adapter.getNowMs(),
          timeZone: adapter.getTimeZone() || getDeviceTimeZone(),
        });
        await saveBudgetAlertState(store, nextBudgetState);
        nextState.budgetBaselineMigrated = true;
        await saveMigrationState(store, nextState);
      } catch {}
    }

    if (
      nextState.legacyInventoryDone &&
      nextState.legacyAlarmsCleaned &&
      nextState.preferencesMigrated &&
      nextState.budgetBaselineMigrated &&
      !nextState.completedAt
    ) {
      nextState.completedAt = new Date(adapter.getNowMs()).toISOString();
      await saveMigrationState(store, nextState);
    }

    return nextState;
  };

  const executeReconciliation = async (
    runRevision: number,
    options: { forceRebuild?: boolean; reason?: string }
  ): Promise<NotificationSyncResult> => {
    const nowMs = adapter.getNowMs();
    const attemptIso = new Date(nowMs).toISOString();
    const previousStatus = await loadSyncStatus();
    const errors: string[] = [];
    let added = 0;
    let replaced = 0;
    let retained = 0;
    let cancelled = 0;

    if (runRevision < revision) {
      return {
        success: true,
        skipped: true,
        superseded: true,
        added: 0,
        replaced: 0,
        retained: 0,
        cancelled: 0,
        deferred: 0,
        errors: [],
        status: previousStatus,
      };
    }

    const migration = await runMigrationIfNeeded();
    if (runRevision < revision) {
      return {
        success: true,
        skipped: true,
        superseded: true,
        added: 0,
        replaced: 0,
        retained: 0,
        cancelled: 0,
        deferred: 0,
        errors: [],
        status: previousStatus,
      };
    }

    const snapshot = await readSnapshot();
    const registry = await loadRegistry();

    let capabilities;
    try {
      capabilities = await adapter.getCapabilities();
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Unable to read notification capabilities';
      const failedStatus: NotificationSyncStatus = {
        ...previousStatus,
        lastAttemptAt: attemptIso,
        lastError: message,
        unsynced: true,
        retryCount: Math.min(MAX_SYNC_RETRIES, previousStatus.retryCount + 1),
        revision: runRevision,
      };
      await saveSyncStatus(failedStatus);
      return {
        success: false,
        skipped: false,
        superseded: false,
        added: 0,
        replaced: 0,
        retained: 0,
        cancelled: 0,
        deferred: 0,
        errors: [message],
        status: failedStatus,
      };
    }

    if (capabilities.platform === 'android' && snapshot.preferences.masterEnabled) {
      try {
        await adapter.ensureChannels();
      } catch {}
    }

    let pendingOS: PendingOSNotification[];
    try {
      pendingOS = await adapter.getAllScheduled();
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Unable to read scheduled notifications';
      const failedStatus: NotificationSyncStatus = {
        ...previousStatus,
        lastAttemptAt: attemptIso,
        lastError: message,
        unsynced: true,
        retryCount: Math.min(MAX_SYNC_RETRIES, previousStatus.retryCount + 1),
        revision: runRevision,
      };
      await saveSyncStatus(failedStatus);
      return {
        success: false,
        skipped: false,
        superseded: false,
        added: 0,
        replaced: 0,
        retained: 0,
        cancelled: 0,
        deferred: 0,
        errors: [message],
        status: failedStatus,
      };
    }

    const legacyIds = await loadLegacyStoredIds();
    const pendingCleanupSet = new Set(previousStatus.pendingCleanupIds || []);

    const ownedPending = pendingOS.filter((p) => isOwnedPending(p, registry));
    const legacyPending = pendingOS.filter((p) => isLegacyPending(p, legacyIds, registry));
    const testId = cachedTestId || (await store.getString(STORAGE_KEYS.NOTIF_TEST_REQUEST_ID_V2));
    const unrelatedPendingCount = pendingOS.filter(
      (p) =>
        !isOwnedPending(p, registry) &&
        !isLegacyPending(p, legacyIds, registry) &&
        p.identifier !== testId
    ).length;

    const remainingCleanupIds: string[] = [];

    const cancelWithTracking = async (id: string): Promise<boolean> => {
      try {
        await adapter.cancel(id);
        cancelled++;
        return true;
      } catch (err) {
        errors.push(err instanceof Error ? err.message : `Failed to cancel ${id}`);
        remainingCleanupIds.push(id);
        return false;
      }
    };

    if (!snapshot.preferences.masterEnabled) {
      const toCancel = new Set<string>();
      for (const p of ownedPending) toCancel.add(p.identifier);
      for (const p of legacyPending) toCancel.add(p.identifier);
      for (const key of Object.keys(registry.entries)) toCancel.add(key);
      for (const key of pendingCleanupSet) toCancel.add(key);
      if (testId) toCancel.add(testId);

      for (const id of toCancel) {
        await cancelWithTracking(id);
      }

      const dismissErrors = await dismissPresentedByPredicate(
        (n) =>
          isOwnedIdentifier(n.identifier) ||
          Boolean(registry.entries[n.identifier]) ||
          n.data?.ns === NOTIFICATION_NAMESPACE ||
          legacyIds.has(n.identifier)
      );
      errors.push(...dismissErrors);

      let survivingOwned = 0;
      try {
        const afterPending = await adapter.getAllScheduled();
        survivingOwned = afterPending.filter(
          (p) => isOwnedPending(p, registry) || isLegacyPending(p, legacyIds, registry)
        ).length;
      } catch {
        survivingOwned = remainingCleanupIds.length;
      }

      const nextEntries: Record<string, RegistryEntry> = {};
      for (const id of remainingCleanupIds) {
        if (registry.entries[id]) nextEntries[id] = registry.entries[id];
      }
      await saveRegistry({ schemaVersion: 2, entries: nextEntries });
      await store.delete(STORAGE_KEYS.NOTIF_TEST_REQUEST_ID_V2);
      cachedTestId = null;
      cachedTestAtMs = null;
      lastDeferredSnapshot = [];

      const ok = errors.length === 0 && survivingOwned === 0;
      const status: NotificationSyncStatus = {
        lastSyncedAt: ok ? attemptIso : previousStatus.lastSyncedAt,
        lastAttemptAt: attemptIso,
        pendingCount: survivingOwned,
        deferredCount: 0,
        earliestDeferredAtMs: null,
        nextFireAtMs: null,
        nextLabel: null,
        lastError: ok
          ? null
          : survivingOwned > 0
          ? `${survivingOwned} old reminder(s) could not be cancelled yet.`
          : errors[0] || 'Cleanup incomplete',
        unsynced: !ok,
        retryCount: ok ? 0 : Math.min(MAX_SYNC_RETRIES, previousStatus.retryCount + 1),
        pendingCleanupIds: remainingCleanupIds,
        revision: runRevision,
      };
      await saveSyncStatus(status);
      return {
        success: ok,
        skipped: false,
        superseded: false,
        added: 0,
        replaced: 0,
        retained: 0,
        cancelled,
        deferred: 0,
        errors,
        status,
      };
    }

    if (snapshot.dataLoadError) {
      const status: NotificationSyncStatus = {
        ...previousStatus,
        lastAttemptAt: attemptIso,
        lastError: `Skipped rebuild to protect reminders: ${snapshot.dataLoadError}`,
        unsynced: true,
        retryCount: Math.min(MAX_SYNC_RETRIES, previousStatus.retryCount + 1),
        revision: runRevision,
      };
      await saveSyncStatus(status);
      return {
        success: false,
        skipped: true,
        superseded: false,
        added: 0,
        replaced: 0,
        retained: 0,
        cancelled: 0,
        deferred: 0,
        errors: [status.lastError || 'Data load failed'],
        status,
      };
    }

    if (snapshot.preferences.masterEnabled && capabilities.platform !== 'web') {
      if (capabilities.permission === 'denied') {
        const status: NotificationSyncStatus = {
          ...previousStatus,
          lastAttemptAt: attemptIso,
          pendingCount: 0,
          deferredCount: 0,
          nextFireAtMs: null,
          nextLabel: null,
          lastError: 'Notifications are blocked in Android settings.',
          unsynced: true,
          revision: runRevision,
        };
        await saveSyncStatus(status);
        return {
          success: false,
          skipped: true,
          superseded: false,
          added: 0,
          replaced: 0,
          retained: 0,
          cancelled: 0,
          deferred: 0,
          errors: [status.lastError || 'Permission denied'],
          status,
        };
      }
      if (capabilities.permission === 'undetermined') {
        const status: NotificationSyncStatus = {
          ...previousStatus,
          lastAttemptAt: attemptIso,
          pendingCount: 0,
          deferredCount: 0,
          nextFireAtMs: null,
          nextLabel: null,
          lastError: 'Allow notification permission so reminders can appear.',
          unsynced: true,
          revision: runRevision,
        };
        await saveSyncStatus(status);
        return {
          success: false,
          skipped: true,
          superseded: false,
          added: 0,
          replaced: 0,
          retained: 0,
          cancelled: 0,
          deferred: 0,
          errors: [status.lastError || 'Permission needed'],
          status,
        };
      }
    }

    for (const leg of legacyPending) {
      await cancelWithTracking(leg.identifier);
    }

    if (options.reason === 'user_repair') {
      for (const p of pendingOS) {
        if (!isOwnedPending(p, registry) && p.identifier !== testId) {
          await cancelWithTracking(p.identifier);
        }
      }
    }

    if (snapshot.preferences.privatePreview) {
      await dismissPresentedByPredicate(
        (n) => isOwnedIdentifier(n.identifier) || n.data?.ns === NOTIFICATION_NAMESPACE
      );
    }

    const availableCapacity = Math.max(0, capabilities.maxPendingRequests - unrelatedPendingCount);
    const plan = planNotifications(snapshot, nowMs, availableCapacity);
    lastDeferredSnapshot = plan.deferred;

    const desiredMap = new Map<string, (typeof plan.requests)[number]>();
    for (const req of plan.requests) {
      desiredMap.set(req.identifier, req);
    }

    const osMap = new Map<string, PendingOSNotification>();
    const duplicateOsIds: string[] = [];
    for (const p of ownedPending) {
      if (p.identifier === testId) continue;
      if (osMap.has(p.identifier)) {
        duplicateOsIds.push(p.identifier);
      } else {
        osMap.set(p.identifier, p);
      }
    }

    for (const dupId of duplicateOsIds) {
      await cancelWithTracking(dupId);
    }

    const obsoleteIds = new Set<string>();
    for (const id of osMap.keys()) {
      if (!desiredMap.has(id)) obsoleteIds.add(id);
    }
    for (const id of Object.keys(registry.entries)) {
      if (!desiredMap.has(id) && id !== testId) obsoleteIds.add(id);
    }
    for (const id of pendingCleanupSet) {
      if (!desiredMap.has(id) && id !== testId) obsoleteIds.add(id);
    }

    for (const id of obsoleteIds) {
      if (runRevision < revision) {
        return {
          success: true,
          skipped: true,
          superseded: true,
          added,
          replaced,
          retained,
          cancelled,
          deferred: plan.deferred.length,
          errors,
          status: previousStatus,
        };
      }
      await cancelWithTracking(id);
    }

    const nextEntries: Record<string, RegistryEntry> = {};

    for (const req of plan.requests) {
      if (runRevision < revision) {
        return {
          success: true,
          skipped: true,
          superseded: true,
          added,
          replaced,
          retained,
          cancelled,
          deferred: plan.deferred.length,
          errors,
          status: previousStatus,
        };
      }

      const existingReg = registry.entries[req.identifier];
      const existingOS = osMap.get(req.identifier);

      const unchanged =
        !options.forceRebuild &&
        existingOS &&
        existingReg &&
        existingReg.fingerprint === req.fingerprint &&
        existingOS.fireAtMs !== null &&
        existingOS.fireAtMs !== undefined &&
        Math.abs(existingOS.fireAtMs - req.fireAtMs) <= 60000;

      if (unchanged) {
        retained++;
        nextEntries[req.identifier] = existingReg;
        continue;
      }

      if (existingOS || existingReg) {
        try {
          await adapter.cancel(req.identifier);
        } catch (err) {
          errors.push(err instanceof Error ? err.message : `Failed to replace ${req.identifier}`);
          remainingCleanupIds.push(req.identifier);
          if (existingReg) nextEntries[req.identifier] = existingReg;
          continue;
        }
      }

      try {
        const scheduledId = await adapter.schedule({
          identifier: req.identifier,
          title: req.title,
          body: req.body,
          channelId: req.channelId,
          fireAtMs: req.fireAtMs,
          data: req.data as unknown as Record<string, unknown>,
          sound: true,
          priority: req.category === 'credits' ? 'default' : 'high',
        });

        if (runRevision < revision || !masterGate) {
          try {
            await adapter.cancel(scheduledId);
          } catch {
            remainingCleanupIds.push(scheduledId);
          }
          return {
            success: true,
            skipped: true,
            superseded: true,
            added,
            replaced,
            retained,
            cancelled: cancelled + 1,
            deferred: plan.deferred.length,
            errors,
            status: previousStatus,
          };
        }

        if (existingOS || existingReg) {
          replaced++;
        } else {
          added++;
        }

        nextEntries[scheduledId] = {
          identifier: scheduledId,
          fingerprint: req.fingerprint,
          fireAtMs: req.fireAtMs,
          channelId: req.channelId,
          category: req.category,
          isGroup: req.isGroup,
          memberLogicalIds: req.memberLogicalIds,
          memberItemIds: req.memberItemIds,
          displayLabel: req.displayLabel,
          sourceLabel: req.sourceLabel,
          previewTitle: req.title,
          previewBody: req.body,
          localDateKey: req.localDateKey,
          localTimeLabel: req.localTimeLabel,
          adjustedFromPreferred: req.adjustedFromPreferred,
          updatedAt: attemptIso,
        };
      } catch (err) {
        errors.push(err instanceof Error ? err.message : `Failed to schedule ${req.identifier}`);
        if (existingReg) nextEntries[req.identifier] = existingReg;
      }
    }

    await saveRegistry({ schemaVersion: 2, entries: nextEntries });

    const sortedNext = Object.values(nextEntries).sort((a, b) => a.fireAtMs - b.fireAtMs);
    const earliest = sortedNext.length > 0 ? sortedNext[0] : null;
    const ok = errors.length === 0 && remainingCleanupIds.length === 0;

    const status: NotificationSyncStatus = {
      lastSyncedAt: ok ? attemptIso : previousStatus.lastSyncedAt,
      lastAttemptAt: attemptIso,
      pendingCount: sortedNext.length,
      deferredCount: plan.deferred.length,
      earliestDeferredAtMs: plan.earliestDeferredAtMs,
      nextFireAtMs: earliest ? earliest.fireAtMs : null,
      nextLabel: earliest ? earliest.displayLabel : null,
      lastError: ok
        ? migration.unobservableLegacyNote
        : errors[0] || 'Some reminders could not be synced.',
      unsynced: !ok,
      retryCount: ok ? 0 : Math.min(MAX_SYNC_RETRIES, previousStatus.retryCount + 1),
      pendingCleanupIds: remainingCleanupIds,
      revision: runRevision,
    };

    await saveSyncStatus(status);
    return {
      success: ok,
      skipped: false,
      superseded: false,
      added,
      replaced,
      retained,
      cancelled,
      deferred: plan.deferred.length,
      errors,
      status,
    };
  };

  const enqueueSync = (options?: { forceRebuild?: boolean; reason?: string }): Promise<NotificationSyncResult> => {
    revision++;
    dirtyPending = true;
    if (options?.forceRebuild) {
      dirtyForceRebuild = true;
    }

    const resultPromise = new Promise<NotificationSyncResult>((resolve) => {
      queuePromise = queuePromise
        .catch(() => {})
        .then(async () => {
          if (!dirtyPending) {
            resolve(
              lastResult || {
                success: true,
                skipped: true,
                superseded: false,
                added: 0,
                replaced: 0,
                retained: 0,
                cancelled: 0,
                deferred: 0,
                errors: [],
                status: lastSyncStatus,
              }
            );
            return;
          }

          const targetRevision = revision;
          const force = dirtyForceRebuild;
          dirtyPending = false;
          dirtyForceRebuild = false;

          try {
            const res = await executeReconciliation(targetRevision, {
              forceRebuild: force,
              reason: options?.reason,
            });
            lastResult = res;
            resolve(res);
          } catch (err) {
            const message = err instanceof Error ? err.message : 'Notification sync failed';
            const status: NotificationSyncStatus = {
              ...lastSyncStatus,
              lastAttemptAt: new Date(adapter.getNowMs()).toISOString(),
              lastError: message,
              unsynced: true,
              retryCount: Math.min(MAX_SYNC_RETRIES, lastSyncStatus.retryCount + 1),
            };
            await saveSyncStatus(status).catch(() => {});
            const fallbackRes: NotificationSyncResult = {
              success: false,
              skipped: false,
              superseded: false,
              added: 0,
              replaced: 0,
              retained: 0,
              cancelled: 0,
              deferred: 0,
              errors: [message],
              status,
            };
            lastResult = fallbackRes;
            resolve(fallbackRes);
          }
        });
    });

    return resultPromise;
  };

  const init = async (): Promise<void> => {
    if (initialized) return;
    if (hydrationPromise) return hydrationPromise;
    hydrationPromise = (async () => {
      try {
        const prefs = await loadNotificationPreferences(store);
        masterGate = prefs.masterEnabled;
        privatePreviewGate = prefs.privatePreview;
        lastSyncStatus = await loadSyncStatus();
        if (adapter.getPlatform() === 'android' && prefs.masterEnabled) {
          await adapter.ensureChannels();
        }
        await enqueueSync({ reason: 'init' });
        initialized = true;
      } finally {
        hydrationPromise = null;
      }
    })();
    return hydrationPromise;
  };

  const getForegroundDecision = () => ({
    shouldShow: masterGate,
    shouldPlaySound: masterGate,
  });

  const getPreferences = async (): Promise<NotificationPreferences> => {
    const prefs = await loadNotificationPreferences(store);
    masterGate = prefs.masterEnabled;
    privatePreviewGate = prefs.privatePreview;
    return prefs;
  };

  const updatePreferences = async (
    updater: Omit<Partial<NotificationPreferences>, 'categories'> & {
      categories?: Partial<NotificationPreferences['categories']>;
    }
  ): Promise<NotificationSyncResult> => {
    const current = await loadNotificationPreferences(store);
    const next: NotificationPreferences = {
      ...current,
      ...updater,
      categories: {
        ...current.categories,
        ...(updater.categories || {}),
      },
      schemaVersion: 2,
      updatedAt: new Date(adapter.getNowMs()).toISOString(),
    };

    if (updater.masterEnabled === false) {
      masterGate = false;
    } else if (updater.masterEnabled === true) {
      masterGate = true;
    }
    if (typeof updater.privatePreview === 'boolean') {
      privatePreviewGate = updater.privatePreview;
    }

    const turningBudgetOn =
      (!current.categories.monthlyBudget && next.categories.monthlyBudget) ||
      (!current.categories.categoryBudgets && next.categories.categoryBudgets);

    await saveNotificationPreferences(store, next);

    if (turningBudgetOn) {
      await establishBudgetBaseline();
    }

    return await enqueueSync({
      forceRebuild:
        updater.privatePreview !== undefined ||
        updater.reminderTime !== undefined ||
        updater.defaultLeadDays !== undefined ||
        updater.masterEnabled === true,
      reason: 'preferences_updated',
    });
  };

  const setMasterEnabled = async (enabled: boolean): Promise<NotificationSyncResult> => {
    masterGate = enabled;
    return await updatePreferences({ masterEnabled: enabled });
  };

  const setCategoryEnabled = async (
    key: keyof NotificationPreferences['categories'],
    enabled: boolean
  ): Promise<NotificationSyncResult> => {
    return await updatePreferences({ categories: { [key]: enabled } });
  };

  const setReminderTime = async (time24: string): Promise<NotificationSyncResult> => {
    return await updatePreferences({ reminderTime: time24 });
  };

  const setDefaultLeadDays = async (days: number[]): Promise<NotificationSyncResult> => {
    return await updatePreferences({ defaultLeadDays: days });
  };

  const setPrivatePreview = async (privatePreview: boolean): Promise<NotificationSyncResult> => {
    privatePreviewGate = privatePreview;
    return await updatePreferences({ privatePreview });
  };

  const requestPermissionAndSync = async () => {
    const permission = await adapter.requestPermission();
    const result = await enqueueSync({ forceRebuild: true, reason: 'permission_granted' });
    return { permission, result };
  };

  const repairReminders = async (): Promise<NotificationSyncResult> => {
    return await enqueueSync({ forceRebuild: true, reason: 'user_repair' });
  };

  const establishBudgetBaseline = async (entries?: SpendingRecordLike[]): Promise<void> => {
    try {
      const [spendingRaw, budgetRaw, currencyRaw, budgetState] = await Promise.all([
        entries ? Promise.resolve(JSON.stringify(entries)) : store.getString(STORAGE_KEYS.DAILY_SPENDING),
        store.getString(STORAGE_KEYS.MONTHLY_BUDGET),
        store.getString(STORAGE_KEYS.CURRENCY),
        loadBudgetAlertState(store),
      ]);
      const list = entries || safeJsonParseArray<SpendingRecordLike>(spendingRaw).items;
      const budget = safeJsonParseObject<BudgetConfigLike>(budgetRaw).value;
      const next = establishBaselineInState({
        state: budgetState,
        entries: list,
        budget,
        currencyCode: currencyRaw || 'INR',
        nowMs: adapter.getNowMs(),
        timeZone: adapter.getTimeZone() || getDeviceTimeZone(),
      });
      await saveBudgetAlertState(store, next);
    } catch {}
  };

  const evaluateBudgetCrossings = async (
    input: BudgetEvaluationInput
  ): Promise<BudgetEvaluationResult> => {
    let resolved: BudgetEvaluationResult = { dispatched: false, suppressed: true, reason: 'skipped' };

    await new Promise<void>((resolveOuter) => {
      queuePromise = queuePromise
        .catch(() => {})
        .then(async () => {
          try {
            const prefs = await loadNotificationPreferences(store);
            masterGate = prefs.masterEnabled;
            privatePreviewGate = prefs.privatePreview;

            if (!prefs.masterEnabled) {
              resolved = { dispatched: false, suppressed: true, reason: 'master_off' };
              return;
            }
            if (!prefs.categories.monthlyBudget && !prefs.categories.categoryBudgets) {
              resolved = { dispatched: false, suppressed: true, reason: 'budget_alerts_off' };
              return;
            }

            const nowMs = input.nowMs ?? adapter.getNowMs();
            const tz = input.timeZone || adapter.getTimeZone() || getDeviceTimeZone();
            const locale = input.locale || adapter.getLocale() || getDeviceLocale();
            const numFmtRaw = await store.getString(STORAGE_KEYS.NUMBER_FORMAT);
            const numberFormat =
              input.numberFormat ||
              (numFmtRaw === 'european' || numFmtRaw === 'space' ? numFmtRaw : 'standard');

            const state = await loadBudgetAlertState(store);
            const evaluation = computeBudgetCrossings({
              state,
              entriesBefore: input.entriesBefore,
              entriesAfter: input.entriesAfter,
              budget: input.budget,
              currencyCode: input.currencyCode,
              convertAmount: input.convertAmount,
              nowMs,
              timeZone: tz,
              checkGlobal: prefs.categories.monthlyBudget,
              checkCategories: prefs.categories.categoryBudgets,
            });

            if (!evaluation.crossedGlobal && evaluation.crossedCategories.length === 0) {
              resolved = { dispatched: false, suppressed: true, reason: 'no_new_crossing' };
              return;
            }

            const copy = buildBudgetCopy({
              crossedGlobal: evaluation.crossedGlobal,
              crossedCategories: evaluation.crossedCategories,
              budgetAmount: Number(input.budget?.amount || 0),
              currencyCode: input.currencyCode,
              monthYear: evaluation.monthYear,
              locale,
              numberFormat,
              privatePreview: prefs.privatePreview,
            });

            const eventId = buildBudgetEventId(
              evaluation.monthKey,
              evaluation.crossedGlobal,
              evaluation.crossedCategories
            );

            await saveBudgetAlertState(store, evaluation.nextState);

            if (!masterGate) {
              resolved = { dispatched: false, suppressed: true, reason: 'master_off' };
              return;
            }

            const caps = await adapter.getCapabilities();
            if (caps.platform === 'android') {
              await adapter.ensureChannels();
            }

            await adapter.presentImmediate({
              identifier: eventId,
              title: copy.title,
              body: copy.body,
              channelId: NOTIFICATION_CHANNELS.SPENDING,
              data: {
                ns: NOTIFICATION_NAMESPACE,
                v: NOTIFICATION_SCHEMA_VERSION,
                kind: 'budget',
                category: 'budget',
                channelId: NOTIFICATION_CHANNELS.SPENDING,
                routeType: 'budget',
                monthKey: evaluation.monthKey,
                catKey:
                  evaluation.crossedCategories.length === 1 && !evaluation.crossedGlobal
                    ? evaluation.crossedCategories[0].category
                    : undefined,
                count: (evaluation.crossedGlobal ? 1 : 0) + evaluation.crossedCategories.length,
              },
              sound: true,
              priority: 'default',
            });

            resolved = {
              dispatched: true,
              suppressed: false,
              eventId,
              crossedGlobal: evaluation.crossedGlobal,
              crossedCategories: evaluation.crossedCategories,
              title: copy.title,
              body: copy.body,
            };
          } catch (err) {
            resolved = {
              dispatched: false,
              suppressed: true,
              reason: err instanceof Error ? err.message : 'budget_dispatch_failed',
            };
          } finally {
            resolveOuter();
          }
        });
    });

    return resolved;
  };

  const sendTestReminder = async (channelId?: NotificationChannelId) => {
    const prefs = await loadNotificationPreferences(store);
    if (!prefs.masterEnabled) {
      return { success: false, error: 'Notifications are turned off in SubDebt Settings.' };
    }

    const targetChannel = channelId || NOTIFICATION_CHANNELS.DEFAULT;
    const caps = await adapter.getCapabilities();
    if (caps.permission === 'denied') {
      return { success: false, error: 'Notifications are blocked by phone settings.' };
    }
    if (caps.permission === 'undetermined') {
      const perm = await adapter.requestPermission();
      if (perm !== 'granted' && perm !== 'provisional' && perm !== 'limited') {
        return { success: false, error: 'Notification permission was not granted.' };
      }
    }

    if (caps.platform === 'android') {
      await adapter.ensureChannels();
      const ch = caps.channels.find((c) => c.id === targetChannel);
      if (ch?.blocked) {
        return { success: false, error: `The "${ch.name}" channel is blocked in phone settings.` };
      }
    }

    await cancelTestReminder();

    const fireAtMs = adapter.getNowMs() + TEST_REMINDER_DELAY_SECONDS * 1000;
    const testId = `${NOTIFICATION_NAMESPACE}:test:${targetChannel}`;

    try {
      const scheduledId = await adapter.schedule({
        identifier: testId,
        title: TEST_NOTIFICATION_TITLE,
        body: TEST_NOTIFICATION_BODY,
        channelId: targetChannel,
        fireAtMs,
        data: {
          ns: NOTIFICATION_NAMESPACE,
          v: NOTIFICATION_SCHEMA_VERSION,
          kind: 'test',
          category: 'bills_recharges',
          channelId: targetChannel,
          routeType: 'settings',
          count: 1,
        },
        sound: true,
        priority: 'default',
      });
      cachedTestId = scheduledId;
      cachedTestAtMs = fireAtMs;
      await store.set(STORAGE_KEYS.NOTIF_TEST_REQUEST_ID_V2, scheduledId);
      return { success: true, scheduledAtMs: fireAtMs };
    } catch (err) {
      return {
        success: false,
        error: err instanceof Error ? err.message : 'Unable to schedule test reminder.',
      };
    }
  };

  const cancelTestReminder = async (): Promise<void> => {
    const existing = cachedTestId || (await store.getString(STORAGE_KEYS.NOTIF_TEST_REQUEST_ID_V2));
    if (existing) {
      try {
        await adapter.cancel(existing);
      } catch {}
    }
    await store.delete(STORAGE_KEYS.NOTIF_TEST_REQUEST_ID_V2);
    cachedTestId = null;
    cachedTestAtMs = null;
  };

  const recordElapsedStage = async (stageKey: string): Promise<void> => {
    if (!stageKey) return;
    const existing = await loadElapsedStageKeys();
    if (existing.includes(stageKey)) return;
    existing.push(stageKey);
    await saveElapsedStageKeys(existing);
  };

  const getDiagnostics = async (): Promise<NotificationDiagnostics> => {
    const [prefs, caps, registry, status, migration] = await Promise.all([
      loadNotificationPreferences(store),
      adapter.getCapabilities(),
      loadRegistry(),
      loadSyncStatus(),
      loadMigrationState(store),
    ]);

    const itemByHash = new Map<string, { id: string; kind: string }>();
    try {
      const [subsRaw, debtsRaw, creditsRaw] = await Promise.all([
        store.getString(STORAGE_KEYS.SUBSCRIPTIONS),
        store.getString(STORAGE_KEYS.DEBTS),
        store.getString(STORAGE_KEYS.CREDITS),
      ]);
      for (const s of safeJsonParseArray<SubscriptionRecordLike>(subsRaw).items) {
        itemByHash.set(resolveItemOpaqueHash(s.id), { id: s.id, kind: s.kind || 'subscription' });
      }
      for (const d of safeJsonParseArray<DebtRecordLike>(debtsRaw).items) {
        itemByHash.set(resolveItemOpaqueHash(d.id), { id: d.id, kind: 'debt' });
      }
      for (const c of safeJsonParseArray<CreditRecordLike>(creditsRaw).items) {
        itemByHash.set(resolveItemOpaqueHash(c.id), { id: c.id, kind: 'credit' });
      }
    } catch {}

    const upcoming = Object.values(registry.entries)
      .sort((a, b) => a.fireAtMs - b.fireAtMs)
      .map((entry) => {
        const singleItemId = entry.memberItemIds.length === 1 ? entry.memberItemIds[0] : undefined;
        const meta = singleItemId ? itemByHash.get(resolveItemOpaqueHash(singleItemId)) : undefined;
        return {
          identifier: entry.identifier,
          displayLabel: entry.displayLabel,
          sourceLabel: entry.sourceLabel,
          previewTitle: entry.previewTitle,
          previewBody: entry.previewBody,
          category: entry.category,
          channelId: entry.channelId,
          fireAtMs: entry.fireAtMs,
          localDateKey: entry.localDateKey,
          localTimeLabel: entry.localTimeLabel,
          isGroup: entry.isGroup,
          itemCount: entry.memberLogicalIds.length,
          itemId: singleItemId,
          itemKind: meta?.kind,
          adjustedFromPreferred: entry.adjustedFromPreferred,
        };
      });

    return {
      masterEnabled: prefs.masterEnabled,
      permission: caps.permission,
      canAskAgain: caps.canAskAgain,
      channels: caps.channels,
      platform: caps.platform,
      status,
      upcoming,
      deferred: lastDeferredSnapshot,
      testReminderScheduledAtMs:
        cachedTestAtMs && cachedTestAtMs > adapter.getNowMs() ? cachedTestAtMs : null,
      legacyCleanupNote: migration.unobservableLegacyNote,
    };
  };

  const wipeOwnedNotifications = async (): Promise<void> => {
    revision++;
    masterGate = false;
    const registry = await loadRegistry();
    const legacyIds = await loadLegacyStoredIds();
    try {
      const pending = await adapter.getAllScheduled();
      for (const p of pending) {
        if (isOwnedPending(p, registry) || isLegacyPending(p, legacyIds, registry)) {
          try {
            await adapter.cancel(p.identifier);
          } catch {}
        }
      }
    } catch {}
    await cancelTestReminder();
    await dismissPresentedByPredicate(
      (n) =>
        isOwnedIdentifier(n.identifier) ||
        Boolean(registry.entries[n.identifier]) ||
        n.data?.ns === NOTIFICATION_NAMESPACE ||
        legacyIds.has(n.identifier)
    );
    await Promise.all([
      store.delete(STORAGE_KEYS.NOTIF_REGISTRY_V2),
      store.delete(STORAGE_KEYS.NOTIF_BUDGET_ALERTS_V2),
      store.delete(STORAGE_KEYS.NOTIF_SYNC_STATUS_V2),
      store.delete(STORAGE_KEYS.NOTIF_HANDLED_RESPONSES_V2),
      store.delete(STORAGE_KEYS.NOTIF_DISMISSED_STAGE_KEYS_V2),
      store.delete(STORAGE_KEYS.NOTIF_TEST_REQUEST_ID_V2),
    ]);
    lastSyncStatus = { ...EMPTY_STATUS };
    lastDeferredSnapshot = [];
    const prefs = await loadNotificationPreferences(store);
    masterGate = prefs.masterEnabled;
  };

  const handlePostRestore = async (options?: {
    resetBudgetBaseline?: boolean;
  }): Promise<NotificationSyncResult> => {
    if (options?.resetBudgetBaseline !== false) {
      await establishBudgetBaseline();
    }
    return await enqueueSync({ forceRebuild: true, reason: 'post_restore' });
  };

  return {
    init,
    getForegroundDecision,
    getPreferences,
    updatePreferences,
    setMasterEnabled,
    setCategoryEnabled,
    setReminderTime,
    setDefaultLeadDays,
    setPrivatePreview,
    requestPermissionAndSync,
    sync: enqueueSync,
    repairReminders,
    evaluateBudgetCrossings,
    establishBudgetBaseline,
    sendTestReminder,
    cancelTestReminder,
    getDiagnostics,
    recordElapsedStage,
    wipeOwnedNotifications,
    handlePostRestore,
  };
}

let singletonEngine: NotificationEngine | null = null;

export function getNotificationEngine(): NotificationEngine {
  if (!singletonEngine) {
    singletonEngine = createNotificationEngine(createExpoNotificationAdapter(), defaultStorage);
  }
  return singletonEngine;
}

export function getChannelDefinitions() {
  return CHANNEL_DEFINITIONS;
}

export { channelIdForCategory };
