import * as Notifications from 'expo-notifications';
import {
  NOTIFICATION_CHANNELS,
} from '../constants/notifications';
import { BudgetEvaluationInput } from '../types/notifications';
import { getNotificationEngine } from './notificationEngine';

export { NOTIFICATION_CHANNELS };

let handlerInstalled = false;

export function installNotificationHandler(): void {
  if (handlerInstalled) return;
  handlerInstalled = true;
  Notifications.setNotificationHandler({
    handleNotification: async () => {
      const decision = getNotificationEngine().getForegroundDecision();
      return {
        shouldShowAlert: decision.shouldShow,
        shouldShowBanner: decision.shouldShow,
        shouldShowList: decision.shouldShow,
        shouldPlaySound: decision.shouldPlaySound,
        shouldSetBadge: decision.shouldShow,
      };
    },
  });
}

installNotificationHandler();

export async function syncNotifications(reason?: string) {
  return await getNotificationEngine().sync({ reason });
}

export async function repairNotifications() {
  return await getNotificationEngine().repairReminders();
}

export async function evaluateBudgetAlerts(input: BudgetEvaluationInput) {
  return await getNotificationEngine().evaluateBudgetCrossings(input);
}

export async function establishBudgetAlertBaseline() {
  return await getNotificationEngine().establishBudgetBaseline();
}

export async function cancelAllOwnedNotifications() {
  return await getNotificationEngine().setMasterEnabled(false);
}

export async function wipeOwnedNotifications() {
  return await getNotificationEngine().wipeOwnedNotifications();
}

export async function initNotificationSystem() {
  installNotificationHandler();
  await getNotificationEngine().init();
}

export async function rescheduleDailyReminder() {
  return await getNotificationEngine().sync({ reason: 'compat_reschedule' });
}

export async function cancelNotification(_notificationId?: string | null) {
  return await getNotificationEngine().sync({ reason: 'compat_cancel_item' });
}

export async function cancelAllNotifications() {
  return await getNotificationEngine().setMasterEnabled(false);
}
