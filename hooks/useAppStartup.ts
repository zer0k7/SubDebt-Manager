import { useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';
import { useRouter } from 'expo-router';
import * as Notifications from 'expo-notifications';
import { storage } from '../storage/mmkv';
import { initNotificationSystem, syncNotifications } from '../utils/notificationHelpers';
import { NotificationTapInput, resolveNotificationTap } from '../utils/notificationRouting';
import { checkForUpdate, UpdateInfo } from '../utils/updateChecker';
import { checkAndRunScheduledSnapshot } from '../utils/vaultSnapshots';
import { registerDailyBackupBackgroundTask } from '../utils/backgroundBackupTask';
import { initTelemetry, logEvent } from '../utils/telemetry';

export function useAppStartup(ready: boolean) {
  const router = useRouter();
  const [pending, setPending] = useState<NotificationTapInput | null>(null);
  const [update, setUpdate] = useState<UpdateInfo | null>(null);
  const started = useRef(false);
  const lastResponse = useRef<string | null>(null);

  useEffect(() => {
    let active = true;
    const receive = (response: Notifications.NotificationResponse | null) => {
      if (!active || !response?.notification?.request) return;
      const { request, date } = response.notification;
      const responseKey = `${request.identifier}:${date || 0}`;
      if (responseKey === lastResponse.current) return;
      lastResponse.current = responseKey;
      setPending({ responseKey, data: request.content.data });
      Notifications.clearLastNotificationResponseAsync().catch(() => {});
    };
    const subscription = Notifications.addNotificationResponseReceivedListener(receive);
    Notifications.getLastNotificationResponseAsync()
      .then(response => {
        if (!lastResponse.current) receive(response);
      })
      .catch(() => {});
    return () => {
      active = false;
      subscription.remove();
    };
  }, []);

  useEffect(() => {
    if (!ready || !pending) return;
    setPending(null);
    resolveNotificationTap(pending, storage)
      .then(destination => {
        if (destination) router.push({ pathname: destination.pathname, params: destination.params });
      })
      .catch(() => {});
  }, [pending, ready, router]);

  useEffect(() => {
    if (!ready || started.current) return;
    started.current = true;
    initTelemetry();
    logEvent('app_started');
    initNotificationSystem();
    registerDailyBackupBackgroundTask();
    checkAndRunScheduledSnapshot();
    checkForUpdate().then(info => {
      if (info?.available) setUpdate(info);
    });
  }, [ready]);

  useEffect(() => {
    let previous = AppState.currentState;
    const subscription = AppState.addEventListener('change', next => {
      if (started.current && previous === 'background' && next === 'active') {
        checkAndRunScheduledSnapshot();
        syncNotifications('app_resume');
      }
      previous = next;
    });
    return () => subscription.remove();
  }, []);

  return { update, dismissUpdate: () => setUpdate(null) };
}
