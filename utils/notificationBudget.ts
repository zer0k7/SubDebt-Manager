import { BUDGET_THRESHOLDS, NOTIFICATION_NAMESPACE } from '../constants/notifications';
import { STORAGE_KEYS } from '../storage/keys';
import {
  BudgetAlertState,
  BudgetConfigLike,
  NotificationStorageAdapter,
  SpendingRecordLike,
} from '../types/notifications';
import {
  getCalendarDateFromMs,
  parseToLocalCalendarDate,
  toMonthKey,
} from './notificationDate';

function roundMoney(amount: number): number {
  return Math.round(amount * 100) / 100;
}

function isEligibleExpense(
  entry: SpendingRecordLike,
  monthKey: string,
  timeZone: string
): boolean {
  if (!entry) return false;
  if (entry.isTransfer) return false;
  if (entry.entryType && entry.entryType !== 'expense') return false;
  const amount = Number(entry.amount);
  if (!Number.isFinite(amount) || amount <= 0) return false;
  const parsedDate = parseToLocalCalendarDate(entry.spentAt, timeZone);
  if (!parsedDate) return false;
  return toMonthKey(parsedDate) === monthKey;
}

export function computeMonthlyBudgetTotals(params: {
  entries: SpendingRecordLike[];
  monthKey: string;
  timeZone: string;
  convertAmount?: (amount: number, fromCurrency: string) => number;
  defaultCurrency: string;
}): { globalTotal: number; categoryTotals: Record<string, number> } {
  let globalTotal = 0;
  const categoryTotals: Record<string, number> = {};

  for (const entry of params.entries || []) {
    if (!isEligibleExpense(entry, params.monthKey, params.timeZone)) continue;
    const rawAmt = Number(entry.amount) || 0;
    const converted = params.convertAmount
      ? params.convertAmount(rawAmt, entry.currency || params.defaultCurrency)
      : rawAmt;
    if (!Number.isFinite(converted) || converted <= 0) continue;

    globalTotal = roundMoney(globalTotal + converted);
    const catKey = (entry.category || '').trim().toLowerCase();
    if (catKey) {
      categoryTotals[catKey] = roundMoney((categoryTotals[catKey] || 0) + converted);
    }
  }

  return { globalTotal, categoryTotals };
}

export function getHighestReachedThreshold(total: number, limit: number): number {
  if (!Number.isFinite(limit) || limit <= 0) return 0;
  const pct = (total / limit) * 100;
  let reached = 0;
  for (const t of BUDGET_THRESHOLDS) {
    if (pct >= t - 1e-9) {
      reached = t;
    }
  }
  return reached;
}

export function getConsumedThresholdsUpTo(threshold: number): number[] {
  return BUDGET_THRESHOLDS.filter((t) => t <= threshold);
}

export function buildBudgetScopeKey(monthKey: string, scope: string): string {
  return `${monthKey}:${scope.trim().toLowerCase()}`;
}

export function buildBudgetEventId(
  monthKey: string,
  crossedGlobal?: number,
  crossedCategories?: Array<{ category: string; threshold: number }>
): string {
  const parts: string[] = [monthKey];
  if (crossedGlobal) parts.push(`g${crossedGlobal}`);
  const sortedCats = [...(crossedCategories || [])].sort((a, b) =>
    a.category.localeCompare(b.category)
  );
  for (const c of sortedCats) {
    let h = 2166136261;
    const s = c.category.toLowerCase();
    for (let i = 0; i < s.length; i++) {
      h ^= s.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    parts.push(`c${(h >>> 0).toString(16)}_${c.threshold}`);
  }
  return `${NOTIFICATION_NAMESPACE}:budget:${parts.join(':')}`;
}

export async function loadBudgetAlertState(
  store: NotificationStorageAdapter
): Promise<BudgetAlertState> {
  const raw = await store.getString(STORAGE_KEYS.NOTIF_BUDGET_ALERTS_V2);
  if (!raw) {
    return { schemaVersion: 2, records: {} };
  }
  try {
    const parsed = JSON.parse(raw);
    if (parsed && typeof parsed === 'object' && parsed.records && typeof parsed.records === 'object') {
      return { schemaVersion: 2, records: parsed.records };
    }
  } catch {}
  return { schemaVersion: 2, records: {} };
}

export async function saveBudgetAlertState(
  store: NotificationStorageAdapter,
  state: BudgetAlertState
): Promise<void> {
  await store.set(STORAGE_KEYS.NOTIF_BUDGET_ALERTS_V2, JSON.stringify(state));
}

export function establishBaselineInState(params: {
  state: BudgetAlertState;
  entries: SpendingRecordLike[];
  budget: BudgetConfigLike | null;
  currencyCode: string;
  convertAmount?: (amount: number, fromCurrency: string) => number;
  nowMs: number;
  timeZone: string;
}): BudgetAlertState {
  const today = getCalendarDateFromMs(params.nowMs, params.timeZone);
  const monthKey = toMonthKey(today);
  const nowIso = new Date(params.nowMs).toISOString();
  const nextRecords = { ...params.state.records };

  if (!params.budget) {
    return { schemaVersion: 2, records: nextRecords };
  }

  const totals = computeMonthlyBudgetTotals({
    entries: params.entries,
    monthKey,
    timeZone: params.timeZone,
    convertAmount: params.convertAmount,
    defaultCurrency: params.currencyCode,
  });

  if (Number(params.budget.amount) > 0) {
    const reached = getHighestReachedThreshold(totals.globalTotal, Number(params.budget.amount));
    if (reached > 0) {
      const scopeKey = buildBudgetScopeKey(monthKey, 'global');
      const existing = nextRecords[scopeKey]?.thresholds || [];
      const merged = Array.from(new Set([...existing, ...getConsumedThresholdsUpTo(reached)])).sort(
        (a, b) => a - b
      );
      nextRecords[scopeKey] = { thresholds: merged, updatedAt: nowIso };
    }
  }

  const limits = params.budget.categoryLimits || {};
  for (const [catName, rawLimit] of Object.entries(limits)) {
    const limit = Number(rawLimit);
    if (!Number.isFinite(limit) || limit <= 0) continue;
    const catKey = catName.trim().toLowerCase();
    const reached = getHighestReachedThreshold(totals.categoryTotals[catKey] || 0, limit);
    if (reached > 0) {
      const scopeKey = buildBudgetScopeKey(monthKey, `cat:${catKey}`);
      const existing = nextRecords[scopeKey]?.thresholds || [];
      const merged = Array.from(new Set([...existing, ...getConsumedThresholdsUpTo(reached)])).sort(
        (a, b) => a - b
      );
      nextRecords[scopeKey] = { thresholds: merged, updatedAt: nowIso };
    }
  }

  return { schemaVersion: 2, records: nextRecords };
}

export function computeBudgetCrossings(params: {
  state: BudgetAlertState;
  entriesBefore: SpendingRecordLike[];
  entriesAfter: SpendingRecordLike[];
  budget: BudgetConfigLike | null;
  currencyCode: string;
  convertAmount?: (amount: number, fromCurrency: string) => number;
  nowMs: number;
  timeZone: string;
  checkGlobal: boolean;
  checkCategories: boolean;
}): {
  monthKey: string;
  monthYear: { year: number; month: number };
  crossedGlobal?: number;
  crossedCategories: Array<{ category: string; threshold: number }>;
  nextState: BudgetAlertState;
} {
  const today = getCalendarDateFromMs(params.nowMs, params.timeZone);
  const monthKey = toMonthKey(today);
  const monthYear = { year: today.year, month: today.month };
  const nowIso = new Date(params.nowMs).toISOString();
  const nextRecords = { ...params.state.records };

  if (!params.budget || (!params.checkGlobal && !params.checkCategories)) {
    return {
      monthKey,
      monthYear,
      crossedCategories: [],
      nextState: { schemaVersion: 2, records: nextRecords },
    };
  }

  const beforeTotals = computeMonthlyBudgetTotals({
    entries: params.entriesBefore,
    monthKey,
    timeZone: params.timeZone,
    convertAmount: params.convertAmount,
    defaultCurrency: params.currencyCode,
  });

  const afterTotals = computeMonthlyBudgetTotals({
    entries: params.entriesAfter,
    monthKey,
    timeZone: params.timeZone,
    convertAmount: params.convertAmount,
    defaultCurrency: params.currencyCode,
  });

  let crossedGlobal: number | undefined;
  const globalLimit = Number(params.budget.amount);
  if (params.checkGlobal && Number.isFinite(globalLimit) && globalLimit > 0) {
    const prevReached = getHighestReachedThreshold(beforeTotals.globalTotal, globalLimit);
    const nextReached = getHighestReachedThreshold(afterTotals.globalTotal, globalLimit);
    const scopeKey = buildBudgetScopeKey(monthKey, 'global');
    const consumed = new Set(nextRecords[scopeKey]?.thresholds || []);

    if (nextReached > prevReached && !consumed.has(nextReached)) {
      crossedGlobal = nextReached;
      const merged = Array.from(
        new Set([...consumed, ...getConsumedThresholdsUpTo(nextReached)])
      ).sort((a, b) => a - b);
      nextRecords[scopeKey] = { thresholds: merged, updatedAt: nowIso };
    }
  }

  const crossedCategories: Array<{ category: string; threshold: number }> = [];
  if (params.checkCategories && params.budget.categoryLimits) {
    for (const [catName, rawLimit] of Object.entries(params.budget.categoryLimits)) {
      const limit = Number(rawLimit);
      if (!Number.isFinite(limit) || limit <= 0) continue;
      const catKey = catName.trim().toLowerCase();
      const prevReached = getHighestReachedThreshold(beforeTotals.categoryTotals[catKey] || 0, limit);
      const nextReached = getHighestReachedThreshold(afterTotals.categoryTotals[catKey] || 0, limit);
      const scopeKey = buildBudgetScopeKey(monthKey, `cat:${catKey}`);
      const consumed = new Set(nextRecords[scopeKey]?.thresholds || []);

      if (nextReached > prevReached && !consumed.has(nextReached)) {
        crossedCategories.push({ category: catName, threshold: nextReached });
        const merged = Array.from(
          new Set([...consumed, ...getConsumedThresholdsUpTo(nextReached)])
        ).sort((a, b) => a - b);
        nextRecords[scopeKey] = { thresholds: merged, updatedAt: nowIso };
      }
    }
  }

  return {
    monthKey,
    monthYear,
    crossedGlobal,
    crossedCategories,
    nextState: { schemaVersion: 2, records: nextRecords },
  };
}
