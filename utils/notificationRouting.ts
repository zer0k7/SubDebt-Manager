import { MAX_HANDLED_RESPONSE_IDS, NOTIFICATION_NAMESPACE } from '../constants/notifications';
import { STORAGE_KEYS } from '../storage/keys';
import {
  CreditRecordLike,
  DebtRecordLike,
  NotificationStorageAdapter,
  SubscriptionRecordLike,
} from '../types/notifications';
import { resolveItemOpaqueHash } from './notificationPlanner';

export interface ResolvedTapDestination {
  pathname: string;
  params?: Record<string, string>;
}

export interface NotificationTapInput {
  responseKey: string;
  data: Record<string, unknown> | null | undefined;
}

function safeParseArray<T>(raw: string | null): T[] {
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export async function loadHandledResponseIds(
  store: NotificationStorageAdapter
): Promise<string[]> {
  const raw = await store.getString(STORAGE_KEYS.NOTIF_HANDLED_RESPONSES_V2);
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((v) => typeof v === 'string') : [];
  } catch {
    return [];
  }
}

export async function markResponseHandled(
  store: NotificationStorageAdapter,
  responseKey: string
): Promise<void> {
  if (!responseKey) return;
  const existing = await loadHandledResponseIds(store);
  if (existing.includes(responseKey)) return;
  existing.push(responseKey);
  const trimmed = existing.slice(-MAX_HANDLED_RESPONSE_IDS);
  await store.set(STORAGE_KEYS.NOTIF_HANDLED_RESPONSES_V2, JSON.stringify(trimmed));
}

export async function resolveNotificationTap(
  input: NotificationTapInput,
  store: NotificationStorageAdapter
): Promise<ResolvedTapDestination | null> {
  if (!input.responseKey || !input.data || typeof input.data !== 'object') {
    return null;
  }

  const handled = await loadHandledResponseIds(store);
  if (handled.includes(input.responseKey)) {
    return null;
  }

  await markResponseHandled(store, input.responseKey);

  const data = input.data;
  if (data.ns !== NOTIFICATION_NAMESPACE) {
    return { pathname: '/(tabs)/home' };
  }

  const routeType = typeof data.routeType === 'string' ? data.routeType : '';
  const routeKind = typeof data.routeKind === 'string' ? data.routeKind : '';
  const refId = typeof data.refId === 'string' ? data.refId : '';
  const category = typeof data.category === 'string' ? data.category : '';

  if (routeType === 'settings') {
    return { pathname: '/modals/settings' };
  }

  if (routeType === 'budget') {
    return { pathname: '/(tabs)/spending' };
  }

  if (routeType === 'group') {
    if (category === 'debts' || category === 'credits') {
      return { pathname: '/(tabs)/owed' };
    }
    if (category === 'bills_recharges' || category === 'subscriptions_trials') {
      return { pathname: '/(tabs)/subscriptions' };
    }
    return { pathname: '/(tabs)/home' };
  }

  if (routeType === 'item' && refId) {
    if (routeKind === 'debt') {
      const debts = safeParseArray<DebtRecordLike>(await store.getString(STORAGE_KEYS.DEBTS));
      const found = debts.find((d) => resolveItemOpaqueHash(d.id) === refId);
      if (found) {
        return { pathname: '/modals/edit-debt', params: { id: found.id } };
      }
      return { pathname: '/(tabs)/owed' };
    }

    if (routeKind === 'credit') {
      const credits = safeParseArray<CreditRecordLike>(await store.getString(STORAGE_KEYS.CREDITS));
      const found = credits.find((c) => resolveItemOpaqueHash(c.id) === refId);
      if (found) {
        return { pathname: '/modals/edit-credit', params: { id: found.id } };
      }
      return { pathname: '/(tabs)/owed' };
    }

    if (
      routeKind === 'subscription' ||
      routeKind === 'bill' ||
      routeKind === 'recharge' ||
      routeKind === 'trial'
    ) {
      const subs = safeParseArray<SubscriptionRecordLike>(
        await store.getString(STORAGE_KEYS.SUBSCRIPTIONS)
      );
      const found = subs.find((s) => resolveItemOpaqueHash(s.id) === refId);
      if (found) {
        return { pathname: '/modals/edit-subscription', params: { id: found.id } };
      }
      return { pathname: '/(tabs)/subscriptions' };
    }
  }

  return { pathname: '/(tabs)/home' };
}
