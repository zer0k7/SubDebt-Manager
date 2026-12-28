import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import {
  CHANNEL_DEFINITIONS,
  PENDING_HEADROOM_ANDROID,
  PENDING_HEADROOM_IOS,
  PENDING_LIMIT_ANDROID,
  PENDING_LIMIT_IOS,
} from '../constants/notifications';
import {
  NotificationAdapter,
  NotificationChannelId,
  NotificationChannelState,
  OSNotificationCapabilities,
  PendingOSNotification,
  PermissionState,
  PresentedOSNotification,
} from '../types/notifications';
import { getDeviceLocale, getDeviceTimeZone } from './notificationDate';

function mapPermissionStatus(
  response: Notifications.NotificationPermissionsStatus
): PermissionState {
  if (Platform.OS === 'ios' && response.ios) {
    const iosStatus = response.ios.status;
    if (iosStatus === Notifications.IosAuthorizationStatus.PROVISIONAL) return 'provisional';
    if (iosStatus === Notifications.IosAuthorizationStatus.EPHEMERAL) return 'limited';
    if (iosStatus === Notifications.IosAuthorizationStatus.AUTHORIZED) return 'granted';
    if (iosStatus === Notifications.IosAuthorizationStatus.DENIED) return 'denied';
    return 'undetermined';
  }
  if (response.granted) return 'granted';
  if (response.status === 'denied') return 'denied';
  if (response.status === 'undetermined') return 'undetermined';
  return 'unavailable';
}

function extractTriggerFireAtMs(trigger: unknown): number | null {
  if (!trigger || typeof trigger !== 'object') return null;
  const t = trigger as Record<string, unknown>;
  if (typeof t.value === 'number' && Number.isFinite(t.value)) return t.value;
  if (typeof t.timestamp === 'number' && Number.isFinite(t.timestamp)) return t.timestamp;
  if (t.date instanceof Date) return t.date.getTime();
  if (typeof t.date === 'number' && Number.isFinite(t.date)) return t.date;
  if (typeof t.date === 'string') {
    const parsed = new Date(t.date).getTime();
    if (Number.isFinite(parsed)) return parsed;
  }
  return null;
}

function extractTriggerChannelId(trigger: unknown): string | null {
  if (!trigger || typeof trigger !== 'object') return null;
  const t = trigger as Record<string, unknown>;
  return typeof t.channelId === 'string' ? t.channelId : null;
}

function extractTriggerType(trigger: unknown): string | null {
  if (!trigger || typeof trigger !== 'object') return null;
  const t = trigger as Record<string, unknown>;
  return typeof t.type === 'string' ? t.type : null;
}

export function createExpoNotificationAdapter(): NotificationAdapter {
  const getPlatform = (): 'android' | 'ios' | 'web' => {
    if (Platform.OS === 'android') return 'android';
    if (Platform.OS === 'ios') return 'ios';
    return 'web';
  };

  const ensureChannels = async (): Promise<NotificationChannelState[]> => {
    if (Platform.OS !== 'android') return [];
    const results: NotificationChannelState[] = [];
    for (const def of CHANNEL_DEFINITIONS) {
      let existing: Notifications.NotificationChannel | null = null;
      try {
        existing = await Notifications.getNotificationChannelAsync(def.id);
      } catch {}

      if (!existing) {
        try {
          existing = await Notifications.setNotificationChannelAsync(def.id, {
            name: def.name,
            description: def.description,
            importance:
              def.importanceLevel === 'high'
                ? Notifications.AndroidImportance.HIGH
                : Notifications.AndroidImportance.DEFAULT,
            vibrationPattern: [0, 200, 150, 200],
            lightColor: def.lightColor,
            sound: 'default',
            showBadge: true,
          });
        } catch {}
      }

      if (existing) {
        results.push({
          id: def.id,
          name: existing.name || def.name,
          blocked: existing.importance === Notifications.AndroidImportance.NONE,
          importance: existing.importance,
        });
      }
    }
    return results;
  };

  const getCapabilities = async (): Promise<OSNotificationCapabilities> => {
    const platform = getPlatform();
    if (platform === 'web') {
      return {
        platform,
        permission: 'unavailable',
        canAskAgain: false,
        channels: [],
        maxPendingRequests: 0,
      };
    }

    let permission: PermissionState = 'unavailable';
    let canAskAgain = false;
    try {
      const perm = await Notifications.getPermissionsAsync();
      permission = mapPermissionStatus(perm);
      canAskAgain = Boolean(perm.canAskAgain);
    } catch {}

    let channels: NotificationChannelState[] = [];
    if (platform === 'android') {
      try {
        const osChannels = await Notifications.getNotificationChannelsAsync();
        const mapById = new Map<string, Notifications.NotificationChannel>();
        for (const ch of osChannels || []) {
          mapById.set(ch.id, ch);
        }
        channels = CHANNEL_DEFINITIONS.map((def) => {
          const found = mapById.get(def.id);
          if (!found) {
            return {
              id: def.id,
              name: def.name,
              blocked: false,
              importance:
                def.importanceLevel === 'high'
                  ? Notifications.AndroidImportance.HIGH
                  : Notifications.AndroidImportance.DEFAULT,
            };
          }
          return {
            id: def.id,
            name: found.name || def.name,
            blocked: found.importance === Notifications.AndroidImportance.NONE,
            importance: found.importance,
          };
        });
      } catch {}
    }

    const maxPendingRequests =
      platform === 'ios'
        ? PENDING_LIMIT_IOS - PENDING_HEADROOM_IOS
        : PENDING_LIMIT_ANDROID - PENDING_HEADROOM_ANDROID;

    return {
      platform,
      permission,
      canAskAgain,
      channels,
      maxPendingRequests,
    };
  };

  const requestPermission = async (): Promise<PermissionState> => {
    if (Platform.OS === 'web') return 'unavailable';
    if (Platform.OS === 'android') {
      await ensureChannels();
    }
    const response = await Notifications.requestPermissionsAsync({
      ios: {
        allowAlert: true,
        allowSound: true,
        allowBadge: true,
      },
    });
    return mapPermissionStatus(response);
  };

  const getAllScheduled = async (): Promise<PendingOSNotification[]> => {
    if (Platform.OS === 'web') return [];
    const list = await Notifications.getAllScheduledNotificationsAsync();
    return (list || []).map((req) => ({
      identifier: req.identifier,
      title: req.content?.title ?? null,
      body: req.content?.body ?? null,
      channelId: extractTriggerChannelId(req.trigger),
      triggerType: extractTriggerType(req.trigger),
      fireAtMs: extractTriggerFireAtMs(req.trigger),
      data: (req.content?.data as Record<string, unknown> | undefined) ?? null,
    }));
  };

  const schedule = async (request: {
    identifier: string;
    title: string;
    body: string;
    channelId: NotificationChannelId;
    fireAtMs: number;
    data: Record<string, unknown>;
    sound: boolean;
    priority: 'default' | 'high';
  }): Promise<string> => {
    if (!Number.isFinite(request.fireAtMs) || request.fireAtMs <= Date.now()) {
      throw new Error('Cannot schedule notification in the past or with invalid timestamp');
    }

    const trigger: Notifications.DateTriggerInput = {
      type: Notifications.SchedulableTriggerInputTypes.DATE,
      date: new Date(request.fireAtMs),
      ...(Platform.OS === 'android' ? { channelId: request.channelId } : {}),
    };

    return await Notifications.scheduleNotificationAsync({
      identifier: request.identifier,
      content: {
        title: request.title,
        body: request.body,
        data: request.data,
        sound: request.sound ? 'default' : false,
        priority:
          request.priority === 'high'
            ? Notifications.AndroidNotificationPriority.HIGH
            : Notifications.AndroidNotificationPriority.DEFAULT,
      },
      trigger,
    });
  };

  const cancel = async (identifier: string): Promise<void> => {
    if (Platform.OS === 'web') return;
    await Notifications.cancelScheduledNotificationAsync(identifier);
  };

  const getPresented = async (): Promise<PresentedOSNotification[]> => {
    if (Platform.OS === 'web') return [];
    try {
      const list = await Notifications.getPresentedNotificationsAsync();
      return (list || []).map((n) => ({
        identifier: n.request?.identifier,
        channelId: extractTriggerChannelId(n.request?.trigger),
        data: (n.request?.content?.data as Record<string, unknown> | undefined) ?? null,
      })).filter((n) => Boolean(n.identifier));
    } catch {
      return [];
    }
  };

  const dismiss = async (identifier: string): Promise<void> => {
    if (Platform.OS === 'web') return;
    await Notifications.dismissNotificationAsync(identifier);
  };

  const presentImmediate = async (request: {
    identifier: string;
    title: string;
    body: string;
    channelId: NotificationChannelId;
    data: Record<string, unknown>;
    sound: boolean;
    priority: 'default' | 'high';
  }): Promise<string> => {
    const trigger: Notifications.NotificationTriggerInput =
      Platform.OS === 'android' ? { channelId: request.channelId } : null;

    return await Notifications.scheduleNotificationAsync({
      identifier: request.identifier,
      content: {
        title: request.title,
        body: request.body,
        data: request.data,
        sound: request.sound ? 'default' : false,
        priority:
          request.priority === 'high'
            ? Notifications.AndroidNotificationPriority.HIGH
            : Notifications.AndroidNotificationPriority.DEFAULT,
      },
      trigger,
    });
  };

  return {
    getPlatform,
    ensureChannels,
    getCapabilities,
    requestPermission,
    getAllScheduled,
    schedule,
    cancel,
    getPresented,
    dismiss,
    presentImmediate,
    getNowMs: () => Date.now(),
    getTimeZone: getDeviceTimeZone,
    getLocale: getDeviceLocale,
  };
}
