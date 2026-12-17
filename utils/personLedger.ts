import { Debt } from '../hooks/useDebts';
import { Credit } from '../hooks/useCredits';
import { isExpired } from './dateHelpers';

export type LedgerDirection = 'gave' | 'got';

export type LedgerEventKind =
  | 'credit_given'
  | 'credit_recovery'
  | 'debt_taken'
  | 'debt_repayment';

export interface PersonLedgerEvent {
  id: string;
  sourceRecordId: string;
  sourceType: 'debt' | 'credit';
  direction: LedgerDirection;
  kind: LedgerEventKind;
  amount: number;
  nativeAmount: number;
  nativeCurrency: string;
  date: string;
  title: string;
  notes?: string;
  runningBalanceAfter: number;
}

export interface PersonChartPoint {
  id: string;
  date: string;
  balance: number;
  delta: number;
  direction: LedgerDirection;
  title: string;
}

export interface PersonLedgerSummary {
  personKey: string;
  displayName: string;
  phoneNumber?: string;
  netBalance: number;
  totalYouGave: number;
  totalYouGot: number;
  openCreditPending: number;
  openDebtPending: number;
  entriesCount: number;
  lastActivityAt: string;
  nextDueDate?: string;
  hasOverdue: boolean;
  timelineNewestFirst: PersonLedgerEvent[];
  chartPoints: PersonChartPoint[];
  openDebts: Debt[];
  openCredits: Credit[];
}

export const normalizePersonKey = (name: string): string =>
  (name || '').trim().toLowerCase().replace(/\s+/g, ' ');

const toTime = (iso?: string): number => {
  if (!iso) return 0;
  const t = new Date(iso).getTime();
  return isNaN(t) ? 0 : t;
};

export const buildPersonLedgers = (
  debts: Debt[],
  credits: Credit[],
  convertToBase: (amount: number, fromCurrency: string) => number
): PersonLedgerSummary[] => {
  const buckets = new Map<
    string,
    {
      displayName: string;
      phoneNumber?: string;
      debts: Debt[];
      credits: Credit[];
    }
  >();

  const ensureBucket = (personName: string, phoneNumber?: string) => {
    const key = normalizePersonKey(personName);
    if (!key) return null;
    const existing = buckets.get(key);
    if (existing) {
      if (!existing.phoneNumber && phoneNumber?.trim()) {
        existing.phoneNumber = phoneNumber.trim();
      }
      if (personName.trim().length > existing.displayName.length) {
        existing.displayName = personName.trim();
      }
      return existing;
    }
    const created = {
      displayName: personName.trim(),
      phoneNumber: phoneNumber?.trim() || undefined,
      debts: [],
      credits: [],
    };
    buckets.set(key, created);
    return created;
  };

  for (const debt of debts) {
    const bucket = ensureBucket(debt.personName, debt.phoneNumber);
    if (bucket) bucket.debts.push(debt);
  }

  for (const credit of credits) {
    const bucket = ensureBucket(credit.personName, credit.phoneNumber);
    if (bucket) bucket.credits.push(credit);
  }

  const summaries: PersonLedgerSummary[] = [];

  for (const [personKey, bucket] of buckets.entries()) {
    const rawEvents: Omit<PersonLedgerEvent, 'runningBalanceAfter'>[] = [];
    let totalYouGave = 0;
    let totalYouGot = 0;
    let openCreditPending = 0;
    let openDebtPending = 0;
    let nextDueDate: string | undefined;
    let hasOverdue = false;

    const considerDue = (dueIso: string | undefined, isSettled: boolean) => {
      if (!dueIso || isSettled) return;
      if (isExpired(dueIso)) hasOverdue = true;
      if (!nextDueDate || toTime(dueIso) < toTime(nextDueDate)) {
        nextDueDate = dueIso;
      }
    };

    const openCredits: Credit[] = [];
    for (const credit of bucket.credits) {
      const creditBase = convertToBase(credit.amount, credit.currency);
      totalYouGave += creditBase;

      const lentDate = credit.lentDate || credit.createdAt;
      rawEvents.push({
        id: `cr-${credit.id}`,
        sourceRecordId: credit.id,
        sourceType: 'credit',
        direction: 'gave',
        kind: 'credit_given',
        amount: creditBase,
        nativeAmount: credit.amount,
        nativeCurrency: credit.currency,
        date: lentDate,
        title: credit.purpose || 'Money Lent',
        notes: credit.notes,
      });

      const recordedPaidNative = (credit.payments || []).reduce((s, p) => s + p.amount, 0);
      for (const payment of credit.payments || []) {
        const payBase = convertToBase(payment.amount, credit.currency);
        totalYouGot += payBase;
        rawEvents.push({
          id: `crp-${credit.id}-${payment.id}`,
          sourceRecordId: credit.id,
          sourceType: 'credit',
          direction: 'got',
          kind: 'credit_recovery',
          amount: payBase,
          nativeAmount: payment.amount,
          nativeCurrency: credit.currency,
          date: payment.returnedDate,
          title: credit.purpose ? `Received · ${credit.purpose}` : 'Payment Received',
          notes: payment.notes,
        });
      }

      if (credit.isReturned && recordedPaidNative < credit.amount - 0.01) {
        const unrecordedNative = credit.amount - recordedPaidNative;
        const unrecordedBase = convertToBase(unrecordedNative, credit.currency);
        totalYouGot += unrecordedBase;
        rawEvents.push({
          id: `cr-settle-${credit.id}`,
          sourceRecordId: credit.id,
          sourceType: 'credit',
          direction: 'got',
          kind: 'credit_recovery',
          amount: unrecordedBase,
          nativeAmount: unrecordedNative,
          nativeCurrency: credit.currency,
          date: credit.returnedDate || lentDate,
          title: credit.purpose ? `Settled · ${credit.purpose}` : 'Marked Settled',
          notes: credit.notes,
        });
      }

      if (!credit.isReturned) {
        openCredits.push(credit);
        const remNative = Math.max(0, credit.amount - recordedPaidNative);
        openCreditPending += convertToBase(remNative, credit.currency);
        considerDue(credit.expectedReturnDate, false);
      }
    }

    const openDebts: Debt[] = [];
    for (const debt of bucket.debts) {
      const debtBase = convertToBase(debt.amount, debt.currency);
      totalYouGot += debtBase;

      const takenDate = debt.takenDate || debt.createdAt;
      rawEvents.push({
        id: `db-${debt.id}`,
        sourceRecordId: debt.id,
        sourceType: 'debt',
        direction: 'got',
        kind: 'debt_taken',
        amount: debtBase,
        nativeAmount: debt.amount,
        nativeCurrency: debt.currency,
        date: takenDate,
        title: debt.purpose || 'Money Borrowed',
        notes: debt.notes,
      });

      const recordedPaidNative = (debt.payments || []).reduce((s, p) => s + p.amount, 0);
      for (const payment of debt.payments || []) {
        const payBase = convertToBase(payment.amount, debt.currency);
        totalYouGave += payBase;
        rawEvents.push({
          id: `dbp-${debt.id}-${payment.id}`,
          sourceRecordId: debt.id,
          sourceType: 'debt',
          direction: 'gave',
          kind: 'debt_repayment',
          amount: payBase,
          nativeAmount: payment.amount,
          nativeCurrency: debt.currency,
          date: payment.paidDate,
          title: debt.purpose ? `Paid Back · ${debt.purpose}` : 'Debt Paid Back',
          notes: payment.notes,
        });
      }

      if (debt.isPaid && recordedPaidNative < debt.amount - 0.01) {
        const unrecordedNative = debt.amount - recordedPaidNative;
        const unrecordedBase = convertToBase(unrecordedNative, debt.currency);
        totalYouGave += unrecordedBase;
        rawEvents.push({
          id: `db-settle-${debt.id}`,
          sourceRecordId: debt.id,
          sourceType: 'debt',
          direction: 'gave',
          kind: 'debt_repayment',
          amount: unrecordedBase,
          nativeAmount: unrecordedNative,
          nativeCurrency: debt.currency,
          date: debt.paidDate || takenDate,
          title: debt.purpose ? `Settled · ${debt.purpose}` : 'Marked Paid',
          notes: debt.notes,
        });
      }

      if (!debt.isPaid) {
        openDebts.push(debt);
        const remNative = Math.max(0, debt.amount - recordedPaidNative);
        openDebtPending += convertToBase(remNative, debt.currency);
        considerDue(debt.dueDate, false);
      }
    }

    rawEvents.sort((a, b) => toTime(a.date) - toTime(b.date));

    let running = 0;
    const chronological: PersonLedgerEvent[] = [];
    const chartPoints: PersonChartPoint[] = [];

    for (const ev of rawEvents) {
      const signedDelta = ev.direction === 'gave' ? ev.amount : -ev.amount;
      running += signedDelta;
      chronological.push({
        ...ev,
        runningBalanceAfter: running,
      });
      chartPoints.push({
        id: ev.id,
        date: ev.date,
        balance: running,
        delta: signedDelta,
        direction: ev.direction,
        title: ev.title,
      });
    }

    const lastActivityAt =
      chronological.length > 0
        ? chronological[chronological.length - 1].date
        : new Date().toISOString();

    summaries.push({
      personKey,
      displayName: bucket.displayName,
      phoneNumber: bucket.phoneNumber,
      netBalance: Math.abs(running) < 0.01 ? 0 : running,
      totalYouGave,
      totalYouGot,
      openCreditPending,
      openDebtPending,
      entriesCount: chronological.length,
      lastActivityAt,
      nextDueDate,
      hasOverdue,
      timelineNewestFirst: [...chronological].reverse(),
      chartPoints,
      openDebts,
      openCredits,
    });
  }

  return summaries.sort((a, b) => toTime(b.lastActivityAt) - toTime(a.lastActivityAt));
};
