import { useState, useCallback, useEffect } from 'react';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import * as Crypto from 'expo-crypto';
import { getIconKeyFromName } from '../utils/subscriptionIcons';
import { syncNotifications } from '../utils/notificationHelpers';
import { calculateNextCycleIso } from '../utils/notificationDate';
import { SubscriptionKind } from '../types/notifications';

export type ConvertFn = (amount: number, fromCurrency: string) => number;

export type BillingCycle = 'monthly' | 'yearly' | 'weekly' | 'custom';

export interface Subscription {
  id: string;
  name: string;
  kind?: SubscriptionKind;
  description?: string;
  amount: number;
  currency: string;
  billingCycle: BillingCycle;
  customCycleDays?: number;
  anchorDay?: number;
  isOneOff?: boolean;
  isCompleted?: boolean;
  startDate: string;
  expiryDate: string;
  category?: string;
  color?: string;
  iconKey?: string;
  isActive: boolean;
  notificationId?: string;
  createdAt: string;
  isTrial?: boolean;
  trialEndDate?: string;
  trialAutoCharge?: boolean;
  cutoffTime?: string;
  isShared?: boolean;
  totalPlanAmount?: number;
  myShareAmount?: number;
  sharedWithCount?: number;
  paymentMethod?: string;
  reminderDaysBefore?: number[];
  reminderEnabled?: boolean;
  autoRenew?: boolean;
  urlOrNotes?: string;
  status?: 'active' | 'paused' | 'trial' | 'expired';
}

export interface SubscriptionInput {
  name: string;
  kind?: SubscriptionKind;
  description?: string;
  amount: number;
  currency: string;
  billingCycle: BillingCycle;
  customCycleDays?: number;
  anchorDay?: number;
  isOneOff?: boolean;
  isCompleted?: boolean;
  startDate: string;
  expiryDate: string;
  category?: string;
  color?: string;
  iconKey?: string;
  isActive: boolean;
  isTrial?: boolean;
  trialEndDate?: string;
  trialAutoCharge?: boolean;
  cutoffTime?: string;
  isShared?: boolean;
  totalPlanAmount?: number;
  myShareAmount?: number;
  sharedWithCount?: number;
  paymentMethod?: string;
  reminderDaysBefore?: number[];
  reminderEnabled?: boolean;
  autoRenew?: boolean;
  urlOrNotes?: string;
}

export function calculateNextRenewalDate(
  currentDateStr: string,
  cycle: BillingCycle,
  options?: { anchorDay?: number; customCycleDays?: number }
): string {
  return calculateNextCycleIso(currentDateStr, cycle, options);
}

export const useSubscriptions = () => {
  const [subscriptions, setSubscriptions] = useState<Subscription[]>([]);
  const [isLoaded, setIsLoaded] = useState(false);

  const loadSubscriptions = useCallback(async () => {
    try {
      const raw = await storage.getString(STORAGE_KEYS.SUBSCRIPTIONS);
      if (raw) {
        const parsed = JSON.parse(raw);
        setSubscriptions(parsed);
      } else {
        setSubscriptions([]);
      }
    } catch {
      setSubscriptions([]);
    }
    setIsLoaded(true);
  }, []);

  useEffect(() => {
    loadSubscriptions();
  }, [loadSubscriptions]);

  const saveSubscriptions = useCallback(async (subs: Subscription[]) => {
    setSubscriptions(subs);
    await storage.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify(subs));
    syncNotifications('subscriptions_changed').catch(() => {});
  }, []);

  const addSubscription = useCallback(async (input: SubscriptionInput) => {
    const id = Crypto.randomUUID();
    const anchorDay = input.anchorDay || (input.expiryDate ? new Date(input.expiryDate).getDate() : undefined);

    const newSubscription: Subscription = {
      ...input,
      id,
      kind: input.kind || 'subscription',
      anchorDay: Number.isFinite(anchorDay) ? anchorDay : undefined,
      iconKey: input.iconKey || getIconKeyFromName(input.name),
      notificationId: undefined,
      createdAt: new Date().toISOString(),
      status: !input.isActive ? 'paused' : input.isTrial ? 'trial' : 'active',
    };

    const updated = [newSubscription, ...subscriptions];
    await saveSubscriptions(updated);
    return newSubscription;
  }, [subscriptions, saveSubscriptions]);

  const updateSubscription = useCallback(async (id: string, updates: Partial<SubscriptionInput>) => {
    const subToUpdate = subscriptions.find(s => s.id === id);
    if (!subToUpdate) return;

    const merged = { ...subToUpdate, ...updates };
    const updated = subscriptions.map((sub) => {
      if (sub.id === id) {
        const updatedSub: Subscription = {
          ...sub,
          ...updates,
          notificationId: undefined,
          iconKey: updates.iconKey || (updates.name ? getIconKeyFromName(updates.name) : sub.iconKey),
          status: !merged.isActive ? 'paused' : merged.isTrial ? 'trial' : 'active',
        };
        return updatedSub;
      }
      return sub;
    });
    await saveSubscriptions(updated);
  }, [subscriptions, saveSubscriptions]);

  const deleteSubscription = useCallback(async (id: string) => {
    const updated = subscriptions.filter((sub) => sub.id !== id);
    await saveSubscriptions(updated);
  }, [subscriptions, saveSubscriptions]);

  const toggleSubscriptionActive = useCallback(async (id: string) => {
    const subToToggle = subscriptions.find(s => s.id === id);
    if (!subToToggle) return;

    const newActive = !subToToggle.isActive;
    const updated = subscriptions.map((sub) =>
      sub.id === id
        ? {
            ...sub,
            isActive: newActive,
            status: (newActive ? (sub.isTrial ? 'trial' : 'active') : 'paused') as Subscription['status'],
            notificationId: undefined,
          }
        : sub
    );
    await saveSubscriptions(updated);
  }, [subscriptions, saveSubscriptions]);

  const markAsRenewed = useCallback(async (
    id: string,
    options?: { logToSpending?: boolean; spendingCategory?: string; notes?: string; nextExpiryDate?: string; markCompletedOnly?: boolean }
  ) => {
    const sub = subscriptions.find(s => s.id === id);
    if (!sub) return;

    const effectiveAmount = sub.isShared && sub.myShareAmount ? sub.myShareAmount : sub.amount;

    if (options?.logToSpending) {
      try {
        const rawSpending = await storage.getString(STORAGE_KEYS.DAILY_SPENDING);
        const entries = rawSpending ? JSON.parse(rawSpending) : [];
        const newSpendingEntry = {
          id: Crypto.randomUUID(),
          title: sub.kind === 'bill' ? `${sub.name} Bill` : sub.kind === 'recharge' ? `${sub.name} Recharge` : `${sub.name} Subscription`,
          amount: effectiveAmount,
          currency: sub.currency,
          category: options.spendingCategory || sub.category || 'Subscriptions',
          spentAt: new Date().toISOString(),
          notes: options.notes || `Renewal (${sub.billingCycle})`,
          createdAt: new Date().toISOString(),
        };
        await storage.set(STORAGE_KEYS.DAILY_SPENDING, JSON.stringify([newSpendingEntry, ...entries]));
      } catch {}
    }

    if (options?.markCompletedOnly || sub.isOneOff) {
      const completedList = subscriptions.map((s) =>
        s.id === id
          ? {
              ...s,
              isCompleted: true,
              isActive: false,
              status: 'paused' as const,
              notificationId: undefined,
            }
          : s
      );
      await saveSubscriptions(completedList);
      return;
    }

    const oldExpiry = (sub.isTrial && sub.trialEndDate ? sub.trialEndDate : sub.expiryDate) || new Date().toISOString();
    const nextExpiry = options?.nextExpiryDate
      ? options.nextExpiryDate
      : calculateNextRenewalDate(oldExpiry, sub.billingCycle, {
          anchorDay: sub.anchorDay,
          customCycleDays: sub.customCycleDays,
        });

    const updated = subscriptions.map((s) => {
      if (s.id === id) {
        return {
          ...s,
          startDate: oldExpiry,
          expiryDate: nextExpiry,
          isActive: true,
          isCompleted: false,
          isTrial: false,
          trialEndDate: undefined,
          status: 'active' as const,
          notificationId: undefined,
        };
      }
      return s;
    });

    await saveSubscriptions(updated);
  }, [subscriptions, saveSubscriptions]);

  const duplicateSubscription = useCallback(async (id: string) => {
    const sub = subscriptions.find(s => s.id === id);
    if (!sub) return;

    const newSub: Subscription = {
      ...sub,
      id: Crypto.randomUUID(),
      name: `${sub.name} (Copy)`,
      notificationId: undefined,
      createdAt: new Date().toISOString(),
    };

    const updated = [newSub, ...subscriptions];
    await saveSubscriptions(updated);
    return newSub;
  }, [subscriptions, saveSubscriptions]);

  const getSubscriptionById = useCallback((id: string) => {
    return subscriptions.find((sub) => sub.id === id);
  }, [subscriptions]);

  /**
   * Monthly normalized burn rate for all active subscriptions.
   */
  const getMonthlyBurnRate = useCallback((convertFn?: ConvertFn) => {
    return subscriptions
      .filter((s) => s.isActive && !s.isTrial)
      .reduce((sum, s) => {
        const amt = s.isShared && s.myShareAmount ? s.myShareAmount : s.amount;
        const converted = convertFn ? convertFn(amt, s.currency) : amt;
        if (s.billingCycle === 'weekly') return sum + converted * 4.33;
        if (s.billingCycle === 'monthly') return sum + converted;
        if (s.billingCycle === 'yearly') return sum + converted / 12;
        return sum + converted;
      }, 0);
  }, [subscriptions]);

  /**
   * Yearly normalized outflow.
   */
  const getYearlyBurnRate = useCallback((convertFn?: ConvertFn) => {
    return getMonthlyBurnRate(convertFn) * 12;
  }, [getMonthlyBurnRate]);

  const getTotalAmount = useCallback((convertFn?: ConvertFn) => {
    const now = Date.now();
    return subscriptions
      .filter((sub) => {
        if (!sub.isActive) return false;
        if (!sub.expiryDate) return true;
        return new Date(sub.expiryDate).getTime() > now;
      })
      .reduce((total, sub) => {
        const amt = sub.isShared && sub.myShareAmount ? sub.myShareAmount : sub.amount;
        return total + (convertFn ? convertFn(amt, sub.currency) : amt);
      }, 0);
  }, [subscriptions]);

  return {
    subscriptions,
    isLoaded,
    addSubscription,
    updateSubscription,
    deleteSubscription,
    toggleSubscriptionActive,
    markAsRenewed,
    duplicateSubscription,
    getSubscriptionById,
    getTotalAmount,
    getMonthlyBurnRate,
    getYearlyBurnRate,
    refresh: loadSubscriptions,
  };
};
