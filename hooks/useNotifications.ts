import { useCallback, useEffect, useState } from 'react';
import { AppState, Linking } from 'react-native';
import {
  NotificationChannelId,
  NotificationDiagnostics,
  NotificationPreferences,
} from '../types/notifications';
import { getNotificationEngine } from '../utils/notificationEngine';
import { subscribeVaultRestored } from '../utils/vaultEvents';
import { DEFAULT_PREFERENCES } from '../constants/notifications';

export function useNotifications() {
  const [preferences, setPreferences] = useState<NotificationPreferences>(DEFAULT_PREFERENCES);
  const [diagnostics, setDiagnostics] = useState<NotificationDiagnostics | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const refresh = useCallback(async () => {
    try {
      const engine = getNotificationEngine();
      const [prefs, diag] = await Promise.all([
        engine.getPreferences(),
        engine.getDiagnostics(),
      ]);
      setPreferences(prefs);
      setDiagnostics(diag);
    } catch {}
    setLoading(false);
  }, []);

  useEffect(() => {
    refresh();
    const unsubVault = subscribeVaultRestored(() => {
      refresh();
    });
    const appSub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        refresh();
      }
    });
    return () => {
      unsubVault();
      appSub.remove();
    };
  }, [refresh]);

  const setMasterEnabled = useCallback(async (enabled: boolean) => {
    setBusy(true);
    setPreferences((prev) => ({ ...prev, masterEnabled: enabled }));
    try {
      const engine = getNotificationEngine();
      if (enabled) {
        await engine.setMasterEnabled(true);
        const diag = await engine.getDiagnostics();
        if (diag.permission === 'undetermined') {
          await engine.requestPermissionAndSync();
        }
      } else {
        await engine.setMasterEnabled(false);
      }
      await refresh();
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const setCategoryEnabled = useCallback(
    async (key: keyof NotificationPreferences['categories'], enabled: boolean) => {
      setBusy(true);
      setPreferences((prev) => ({
        ...prev,
        categories: { ...prev.categories, [key]: enabled },
      }));
      try {
        await getNotificationEngine().setCategoryEnabled(key, enabled);
        await refresh();
      } finally {
        setBusy(false);
      }
    },
    [refresh]
  );

  const setReminderTime = useCallback(async (time24: string) => {
    setBusy(true);
    setPreferences((prev) => ({ ...prev, reminderTime: time24 }));
    try {
      await getNotificationEngine().setReminderTime(time24);
      await refresh();
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const setDefaultLeadDays = useCallback(async (days: number[]) => {
    const sorted = Array.from(new Set(days)).sort((a, b) => b - a);
    if (sorted.length === 0) return;
    setBusy(true);
    setPreferences((prev) => ({ ...prev, defaultLeadDays: sorted }));
    try {
      await getNotificationEngine().setDefaultLeadDays(sorted);
      await refresh();
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const setPrivatePreview = useCallback(async (privatePreview: boolean) => {
    setBusy(true);
    setPreferences((prev) => ({ ...prev, privatePreview }));
    try {
      await getNotificationEngine().setPrivatePreview(privatePreview);
      await refresh();
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const requestPermission = useCallback(async () => {
    setBusy(true);
    try {
      const res = await getNotificationEngine().requestPermissionAndSync();
      await refresh();
      return res.permission;
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const repairReminders = useCallback(async () => {
    setBusy(true);
    try {
      const res = await getNotificationEngine().repairReminders();
      await refresh();
      return res;
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const sendTestReminder = useCallback(async (channelId?: NotificationChannelId) => {
    setBusy(true);
    try {
      const res = await getNotificationEngine().sendTestReminder(channelId);
      await refresh();
      return res;
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const cancelTestReminder = useCallback(async () => {
    setBusy(true);
    try {
      await getNotificationEngine().cancelTestReminder();
      await refresh();
    } finally {
      setBusy(false);
    }
  }, [refresh]);

  const openSystemSettings = useCallback(async () => {
    try {
      await Linking.openSettings();
    } catch {}
  }, []);

  return {
    preferences,
    diagnostics,
    loading,
    busy,
    refresh,
    setMasterEnabled,
    setCategoryEnabled,
    setReminderTime,
    setDefaultLeadDays,
    setPrivatePreview,
    requestPermission,
    repairReminders,
    sendTestReminder,
    cancelTestReminder,
    openSystemSettings,
  };
}
