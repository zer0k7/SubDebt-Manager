import { useState, useCallback, useEffect, useMemo } from 'react';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import * as Crypto from 'expo-crypto';
import { scheduleDebtReminder, cancelNotification, rescheduleDailyReminder } from '../utils/notificationHelpers';
import { subscribeVaultRestored } from '../utils/vaultEvents';

export type ConvertFn = (amount: number, fromCurrency: string) => number;

export interface DebtPayment {
  id: string;
  amount: number;
  paidDate: string;
  notes?: string;
}

export interface Debt {
  id: string;
  personName: string;
  phoneNumber?: string;
  amount: number;
  currency: string;
  purpose?: string;
  takenDate: string;
  dueDate?: string;
  isPaid: boolean;
  paidDate?: string;
  notes?: string;
  payments?: DebtPayment[];
  notificationId?: string;
  createdAt: string;
}

export interface DebtInput {
  personName: string;
  phoneNumber?: string;
  amount: number;
  currency: string;
  purpose?: string;
  takenDate: string;
  dueDate?: string;
  notes?: string;
  isPaid?: boolean;
}

export const useDebts = () => {
  const [debts, setDebts] = useState<Debt[]>([]);
  const [isLoaded, setIsLoaded] = useState(false);

  const loadDebts = useCallback(async () => {
    try {
      const raw = await storage.getString(STORAGE_KEYS.DEBTS);
      if (raw) {
        const parsed = JSON.parse(raw);
        setDebts(parsed);
      } else {
        setDebts([]);
      }
    } catch {
      setDebts([]);
    }
    setIsLoaded(true);
  }, []);

  useEffect(() => {
    loadDebts();
    const unsub = subscribeVaultRestored(() => {
      loadDebts();
    });
    return unsub;
  }, [loadDebts]);

  const saveDebts = useCallback(async (debtsList: Debt[]) => {
    setDebts(debtsList);
    await storage.set(STORAGE_KEYS.DEBTS, JSON.stringify(debtsList));
    rescheduleDailyReminder().catch(() => {});
  }, []);

  const addDebt = useCallback(async (input: DebtInput) => {
    const id = Crypto.randomUUID();
    let notificationId: string | undefined;

    if (!input.isPaid && input.dueDate) {
      notificationId = await scheduleDebtReminder(id, input.personName, input.dueDate) || undefined;
    }

    const newDebt: Debt = {
      ...input,
      id,
      isPaid: input.isPaid ?? false,
      notificationId,
      createdAt: new Date().toISOString(),
    };

    const updated = [newDebt, ...debts];
    await saveDebts(updated);
    return newDebt;
  }, [debts, saveDebts]);

  const updateDebt = useCallback(async (id: string, updates: Partial<DebtInput>) => {
    const debtToUpdate = debts.find(d => d.id === id);
    if (!debtToUpdate) return;

    let newNotificationId = debtToUpdate.notificationId;

    if (
      (updates.personName && updates.personName !== debtToUpdate.personName) ||
      (updates.dueDate && updates.dueDate !== debtToUpdate.dueDate) ||
      (updates.isPaid !== undefined && updates.isPaid !== debtToUpdate.isPaid)
    ) {
      if (debtToUpdate.notificationId) {
        await cancelNotification(debtToUpdate.notificationId);
      }

      const updatedName = updates.personName || debtToUpdate.personName;
      const updatedDueDate = updates.dueDate || debtToUpdate.dueDate;
      const updatedIsPaid = updates.isPaid !== undefined ? updates.isPaid : debtToUpdate.isPaid;

      if (!updatedIsPaid && updatedDueDate) {
        newNotificationId = await scheduleDebtReminder(id, updatedName, updatedDueDate) || undefined;
      } else {
        newNotificationId = undefined;
      }
    }

    const updated = debts.map((debt) =>
      debt.id === id ? { ...debt, ...updates, notificationId: newNotificationId } : debt
    );
    await saveDebts(updated);
  }, [debts, saveDebts]);

  const deleteDebt = useCallback(async (id: string) => {
    const debtToDelete = debts.find(d => d.id === id);
    if (debtToDelete?.notificationId) {
      await cancelNotification(debtToDelete.notificationId);
    }
    const updated = debts.filter((debt) => debt.id !== id);
    saveDebts(updated);
  }, [debts, saveDebts]);

  const markDebtAsPaid = useCallback(async (id: string) => {
    const debtToUpdate = debts.find(d => d.id === id);
    if (debtToUpdate?.notificationId) {
      await cancelNotification(debtToUpdate.notificationId);
    }

    const updated = debts.map((debt) =>
      debt.id === id
        ? { ...debt, isPaid: true, paidDate: new Date().toISOString(), notificationId: undefined }
        : debt
    );
    saveDebts(updated);
  }, [debts, saveDebts]);

  const markDebtAsUnpaid = useCallback(async (id: string) => {
    const debtToUpdate = debts.find(d => d.id === id);
    if (!debtToUpdate) return;

    let newNotificationId: string | undefined;
    if (debtToUpdate.dueDate) {
      newNotificationId = await scheduleDebtReminder(id, debtToUpdate.personName, debtToUpdate.dueDate) || undefined;
    }

    const updated = debts.map((debt) =>
      debt.id === id
        ? { ...debt, isPaid: false, paidDate: undefined, notificationId: newNotificationId }
        : debt
    );
    saveDebts(updated);
  }, [debts, saveDebts]);

  const getRemainingAmount = useCallback((debt: Debt) => {
    const totalPaid = (debt.payments || []).reduce((sum, p) => sum + p.amount, 0);
    return Math.max(0, debt.amount - totalPaid);
  }, []);

  const addPayment = useCallback((debtId: string, paymentAmount: number, notes?: string) => {
    const updated = debts.map((debt) => {
      if (debt.id === debtId) {
        const newPayment: DebtPayment = {
          id: Crypto.randomUUID(),
          amount: paymentAmount,
          paidDate: new Date().toISOString(),
          notes,
        };
        const payments = [...(debt.payments || []), newPayment];
        const remaining = debt.amount - payments.reduce((sum, p) => sum + p.amount, 0);
        const isPaid = remaining <= 0;
        
        return {
          ...debt,
          payments,
          isPaid,
          paidDate: isPaid ? new Date().toISOString() : debt.paidDate,
        };
      }
      return debt;
    });
    saveDebts(updated);
  }, [debts, saveDebts]);

  const settlePersonDebtsFifo = useCallback(async (
    personKey: string,
    totalPaymentInBase: number,
    notes: string | undefined,
    convertFn: ConvertFn,
    fromBaseFn: (amountInBase: number, targetCurrency: string) => number
  ): Promise<{ appliedInBase: number; excessInBase: number; settledIds: string[] }> => {
    let remainingInBase = totalPaymentInBase;
    const normalizedTarget = personKey.trim().toLowerCase().replace(/\s+/g, ' ');

    const openIndices = debts
      .map((debt, index) => ({ debt, index }))
      .filter(
        ({ debt }) =>
          !debt.isPaid &&
          debt.personName.trim().toLowerCase().replace(/\s+/g, ' ') === normalizedTarget
      )
      .sort((a, b) => new Date(a.debt.takenDate || a.debt.createdAt).getTime() - new Date(b.debt.takenDate || b.debt.createdAt).getTime());

    const updatesByIndex = new Map<number, Debt>();
    const settledIds: string[] = [];
    const nowIso = new Date().toISOString();

    for (const { debt, index } of openIndices) {
      if (remainingInBase <= 0.005) break;
      const openNative = Math.max(0, debt.amount - (debt.payments || []).reduce((s, p) => s + p.amount, 0));
      const openInBase = convertFn(openNative, debt.currency);
      if (openInBase <= 0) continue;

      const allocateBase = Math.min(remainingInBase, openInBase);
      const isFullRow = allocateBase >= openInBase - 0.005;
      const allocateNative = isFullRow ? openNative : Number(fromBaseFn(allocateBase, debt.currency).toFixed(2));

      if (allocateNative <= 0) continue;

      const newPayment: DebtPayment = {
        id: Crypto.randomUUID(),
        amount: allocateNative,
        paidDate: nowIso,
        notes,
      };
      const payments = [...(debt.payments || []), newPayment];
      const remainingAfter = debt.amount - payments.reduce((s, p) => s + p.amount, 0);
      const isPaid = remainingAfter <= 0.01;

      if (isPaid && debt.notificationId) {
        await cancelNotification(debt.notificationId);
      }

      if (isPaid) {
        settledIds.push(debt.id);
      }

      updatesByIndex.set(index, {
        ...debt,
        payments,
        isPaid,
        paidDate: isPaid ? nowIso : debt.paidDate,
        notificationId: isPaid ? undefined : debt.notificationId,
      });

      remainingInBase = Math.max(0, remainingInBase - allocateBase);
    }

    if (updatesByIndex.size > 0) {
      const nextList = debts.map((debt, index) => updatesByIndex.get(index) || debt);
      await saveDebts(nextList);
    }

    return {
      appliedInBase: totalPaymentInBase - remainingInBase,
      excessInBase: remainingInBase,
      settledIds,
    };
  }, [debts, saveDebts]);

  const deletePayment = useCallback((debtId: string, paymentId: string) => {
    const updated = debts.map((debt) => {
      if (debt.id === debtId) {
        const payments = (debt.payments || []).filter((p) => p.id !== paymentId);
        const remaining = debt.amount - payments.reduce((sum, p) => sum + p.amount, 0);
        const isPaid = remaining <= 0;
        
        return {
          ...debt,
          payments,
          isPaid,
          paidDate: isPaid ? debt.paidDate || new Date().toISOString() : undefined,
        };
      }
      return debt;
    });
    saveDebts(updated);
  }, [debts, saveDebts]);

  const getDebtById = useCallback((id: string) => {
    return debts.find((debt) => debt.id === id);
  }, [debts]);

  const getTotalPendingAmount = useCallback((convertFn?: ConvertFn) => {
    return debts
      .filter((debt) => !debt.isPaid)
      .reduce((total, debt) => {
        const remaining = getRemainingAmount(debt);
        return total + (convertFn ? convertFn(remaining, debt.currency) : remaining);
      }, 0);
  }, [debts, getRemainingAmount]);

  const getTotalPaidAmount = useCallback((convertFn?: ConvertFn) => {
    return debts.reduce((total, debt) => {
      const paymentsTotal = (debt.payments || []).reduce((sum, p) => {
        return sum + (convertFn ? convertFn(p.amount, debt.currency) : p.amount);
      }, 0);
      return total + paymentsTotal;
    }, 0);
  }, [debts]);

  const [autoArchiveSetting, setAutoArchiveSetting] = useState('never');

  useEffect(() => {
    storage.getString(STORAGE_KEYS.AUTO_ARCHIVE_SETTLED).then((val) => {
      if (val) setAutoArchiveSetting(val);
    });
  }, [debts]);

  const filteredDebtsByArchive = useMemo(() => {
    if (autoArchiveSetting === 'never') return debts;
    const now = Date.now();
    let maxMs = 0;
    if (autoArchiveSetting === '30_days') maxMs = 30 * 24 * 60 * 60 * 1000;
    else if (autoArchiveSetting === '90_days') maxMs = 90 * 24 * 60 * 60 * 1000;
    else if (autoArchiveSetting === '1_year') maxMs = 365 * 24 * 60 * 60 * 1000;

    if (maxMs === 0) return debts;

    return debts.filter((d: Debt) => {
      if (!d.isPaid) return true;
      const createdTime = new Date(d.createdAt).getTime();
      return (now - createdTime) <= maxMs;
    });
  }, [debts, autoArchiveSetting]);

  return {
    debts: filteredDebtsByArchive,
    rawDebts: debts,
    isLoaded,
    addDebt,
    updateDebt,
    deleteDebt,
    markDebtAsPaid,
    markDebtAsUnpaid,
    addPayment,
    settlePersonDebtsFifo,
    deletePayment,
    getRemainingAmount,
    getDebtById,
    getTotalPendingAmount,
    getTotalPaidAmount,
    refresh: loadDebts,
  };
};
