import {
  DEFAULT_REMINDER_OFFSETS_BILL,
  DEFAULT_REMINDER_OFFSETS_CREDIT,
  DEFAULT_REMINDER_OFFSETS_DEBT,
  DEFAULT_REMINDER_OFFSETS_RECHARGE,
  DEFAULT_REMINDER_OFFSETS_SUBSCRIPTION,
  DEFAULT_REMINDER_OFFSETS_TRIAL,
  MAX_AUTO_RECUR_OCCURRENCES,
  MAX_CUSTOM_LEAD_DAYS,
  NOTIFICATION_CHANNELS,
  NOTIFICATION_NAMESPACE,
  NOTIFICATION_SCHEMA_VERSION,
} from '../constants/notifications';
import {
  CreditRecordLike,
  DebtRecordLike,
  DeferredReminder,
  ItemReminderPreview,
  LocalCalendarDate,
  NotificationChannelId,
  NotificationPreferences,
  NotificationSnapshot,
  PlannedNotificationRequest,
  PlannerOutput,
  ReminderCategory,
  ReminderMode,
  ReminderOccurrence,
  ReminderSourceKind,
  SubscriptionKind,
  SubscriptionRecordLike,
} from '../types/notifications';
import {
  buildGroupCopy,
  buildItemDetailedCopy,
  getPrivateItemCopy,
  isCategoryEnabled,
} from './notificationCopy';
import {
  addCalendarDays,
  advanceCycleDate,
  compareCalendarDates,
  getCalendarDateFromMs,
  parseTimeString,
  parseToLocalCalendarDate,
  resolveLocalWallClockInstant,
  resolveWithCutoff,
  toDateKey,
} from './notificationDate';

function hashFingerprint(input: string): string {
  let hash = 2166136261;
  for (let i = 0; i < input.length; i++) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0).toString(16).padStart(8, '0');
}

function sanitizeOpaqueId(raw: string): string {
  return hashFingerprint(String(raw || 'unknown'));
}

export function normalizeReminderOffsets(
  rawOffsets: number[] | undefined,
  reminderEnabled: boolean | undefined,
  defaults: number[]
): number[] {
  if (reminderEnabled === false) return [];
  if (Array.isArray(rawOffsets)) {
    const cleaned = Array.from(
      new Set(
        rawOffsets
          .filter((v) => typeof v === 'number' && Number.isFinite(v))
          .map((v) => Math.round(v))
          .filter((v) => v >= 0 && v <= MAX_CUSTOM_LEAD_DAYS)
      )
    ).sort((a, b) => b - a);
    return cleaned;
  }
  return [...defaults].sort((a, b) => b - a);
}

export function inferReminderMode(offsets: number[] | undefined, enabled?: boolean): ReminderMode {
  if (enabled === false) return 'off';
  if (!Array.isArray(offsets)) return 'both';
  if (offsets.length === 0) return 'off';
  const unique = Array.from(new Set(offsets.map((n) => Math.round(n)))).sort((a, b) => b - a);
  if (unique.length === 1 && unique[0] === 0) return 'same_day';
  if (unique.length === 1 && unique[0] === 1) return 'advance';
  if (unique.length === 2 && unique[0] === 1 && unique[1] === 0) return 'both';
  return 'custom';
}

export function offsetsFromReminderMode(mode: ReminderMode, customDay: number = 3): number[] {
  if (mode === 'off') return [];
  if (mode === 'same_day') return [0];
  if (mode === 'advance') return [1];
  if (mode === 'both') return [1, 0];
  const safe = Math.max(0, Math.min(MAX_CUSTOM_LEAD_DAYS, Math.round(customDay) || 1));
  return [safe];
}

function getKindMeta(kind: SubscriptionKind): {
  sourceKind: ReminderSourceKind;
  category: ReminderCategory;
  channelId: NotificationChannelId;
  defaults: number[];
  sourceLabel: string;
} {
  if (kind === 'bill') {
    return {
      sourceKind: 'bill',
      category: 'bills_recharges',
      channelId: NOTIFICATION_CHANNELS.BILLS,
      defaults: DEFAULT_REMINDER_OFFSETS_BILL,
      sourceLabel: 'Bills & recharges',
    };
  }
  if (kind === 'recharge') {
    return {
      sourceKind: 'recharge',
      category: 'bills_recharges',
      channelId: NOTIFICATION_CHANNELS.BILLS,
      defaults: DEFAULT_REMINDER_OFFSETS_RECHARGE,
      sourceLabel: 'Bills & recharges',
    };
  }
  return {
    sourceKind: 'subscription',
    category: 'subscriptions_trials',
    channelId: NOTIFICATION_CHANNELS.SUBSCRIPTIONS,
    defaults: DEFAULT_REMINDER_OFFSETS_SUBSCRIPTION,
    sourceLabel: 'Subscriptions & trials',
  };
}

function buildLogicalId(
  kind: ReminderSourceKind,
  itemId: string,
  occurrenceDateKey: string,
  stageDaysBefore: number
): string {
  return `${NOTIFICATION_NAMESPACE}:${kind}:${sanitizeOpaqueId(itemId)}:${occurrenceDateKey}:d${stageDaysBefore}`;
}

function buildStageKey(
  kind: ReminderSourceKind,
  itemId: string,
  occurrenceDateKey: string,
  stageDaysBefore: number
): string {
  return `${kind}:${sanitizeOpaqueId(itemId)}:${occurrenceDateKey}:d${stageDaysBefore}`;
}

function getRemainingAmount(total: number, payments?: Array<{ amount: number }>): number {
  const paid = Array.isArray(payments)
    ? payments.reduce((sum, p) => sum + (Number(p?.amount) || 0), 0)
    : 0;
  return Math.max(0, Math.round(((Number(total) || 0) - paid) * 100) / 100);
}

function collectSubscriptionOccurrences(
  sub: SubscriptionRecordLike,
  snapshot: NotificationSnapshot,
  nowMs: number,
  elapsedSet: Set<string>,
  ignoreElapsed: boolean = false
): ReminderOccurrence[] {
  if (!sub || !sub.id) return [];
  if (!sub.isActive || sub.status === 'paused' || sub.isCompleted) return [];

  const prefs = snapshot.preferences;
  const tz = snapshot.timeZone;
  const kind: SubscriptionKind = sub.kind || 'subscription';
  const isTrialActive = Boolean(sub.isTrial && sub.trialEndDate);

  const meta = isTrialActive
    ? {
        sourceKind: 'trial' as ReminderSourceKind,
        category: 'subscriptions_trials' as ReminderCategory,
        channelId: NOTIFICATION_CHANNELS.SUBSCRIPTIONS,
        defaults: DEFAULT_REMINDER_OFFSETS_TRIAL,
        sourceLabel: 'Free trial',
      }
    : getKindMeta(kind);

  if (!ignoreElapsed && !isCategoryEnabled(prefs.categories, meta.category)) {
    return [];
  }

  const offsets = normalizeReminderOffsets(
    sub.reminderDaysBefore,
    sub.reminderEnabled,
    prefs.defaultLeadDays && prefs.defaultLeadDays.length > 0
      ? prefs.defaultLeadDays
      : meta.defaults
  );
  if (offsets.length === 0) return [];

  const baseDateStr = isTrialActive ? sub.trialEndDate : sub.expiryDate;
  const firstOccurrence = parseToLocalCalendarDate(baseDateStr, tz);
  if (!firstOccurrence) return [];

  const shouldPrecomputeMultiple =
    !isTrialActive &&
    !sub.isOneOff &&
    sub.autoRenew === true &&
    kind === 'subscription';

  const anchorDay =
    sub.anchorDay && sub.anchorDay >= 1 && sub.anchorDay <= 31
      ? sub.anchorDay
      : firstOccurrence.day;

  const occurrenceDates: LocalCalendarDate[] = [firstOccurrence];
  if (shouldPrecomputeMultiple) {
    let cursor = firstOccurrence;
    const today = getCalendarDateFromMs(nowMs, tz);
    let safety = 0;
    while (compareCalendarDates(cursor, today) < 0 && safety < 240) {
      safety++;
      cursor = advanceCycleDate(cursor, sub.billingCycle, anchorDay, sub.customCycleDays);
    }
    if (compareCalendarDates(cursor, firstOccurrence) > 0) {
      occurrenceDates.length = 0;
      occurrenceDates.push(cursor);
    }
    let current = occurrenceDates[0];
    for (let i = 1; i < MAX_AUTO_RECUR_OCCURRENCES; i++) {
      current = advanceCycleDate(current, sub.billingCycle, anchorDay, sub.customCycleDays);
      occurrenceDates.push(current);
    }
  }

  const results: ReminderOccurrence[] = [];
  const privateCopy = getPrivateItemCopy();

  for (const occDate of occurrenceDates) {
    const occDateKey = toDateKey(occDate);

    for (const daysBefore of offsets) {
      const stageKey = buildStageKey(meta.sourceKind, sub.id, occDateKey, daysBefore);
      if (!ignoreElapsed && elapsedSet.has(stageKey)) {
        continue;
      }

      const targetDate = addCalendarDays(occDate, -daysBefore);
      let resolved = resolveWithCutoff(
        targetDate,
        prefs.reminderTime,
        occDate,
        isTrialActive || kind === 'bill' || kind === 'recharge' ? sub.cutoffTime : undefined,
        tz,
        nowMs
      );

      if ((!resolved || resolved.fireAtMs <= nowMs) && daysBefore === 0) {
        const today = getCalendarDateFromMs(nowMs, tz);
        if (compareCalendarDates(occDate, today) === 0) {
          for (const catchupHour of [12, 15, 18, 20]) {
            const candidate = resolveLocalWallClockInstant(occDate, catchupHour, 0, tz);
            if (candidate.fireAtMs > nowMs) {
              resolved = {
                ...candidate,
                adjustedFromPreferred: true,
                adjustmentReason: 'cutoff_earlier',
              };
              break;
            }
          }
        }
      }

      if (!resolved || resolved.fireAtMs <= nowMs) {
        continue;
      }

      const detailed = buildItemDetailedCopy({
        kind: meta.sourceKind,
        name: sub.name,
        amount: sub.amount,
        currency: sub.currency || snapshot.currencyCode,
        isShared: sub.isShared,
        myShareAmount: sub.myShareAmount,
        trialAutoCharge: sub.trialAutoCharge,
        occurrenceDate: occDate,
        locale: snapshot.locale,
        numberFormat: snapshot.numberFormat,
      });

      results.push({
        logicalId: buildLogicalId(meta.sourceKind, sub.id, occDateKey, daysBefore),
        stageKey,
        sourceKind: meta.sourceKind,
        category: meta.category,
        channelId: meta.channelId,
        itemId: sub.id,
        occurrenceDateKey: occDateKey,
        stageDaysBefore: daysBefore,
        fireAtMs: resolved.fireAtMs,
        localDateKey: resolved.localDateKey,
        localTimeLabel: resolved.localTimeLabel,
        adjustedFromPreferred: resolved.adjustedFromPreferred,
        adjustmentReason: resolved.adjustmentReason,
        title: detailed.title,
        body: detailed.body,
        privateTitle: privateCopy.title,
        privateBody: privateCopy.body,
        route: {
          type: 'item',
          kind: meta.sourceKind as 'subscription' | 'bill' | 'recharge' | 'trial',
          id: sub.id,
        },
        priority: daysBefore === 0 ? 1 : 2,
        displayLabel:
          prefs.privatePreview
            ? `${meta.sourceLabel} (${resolved.localDateKey})`
            : sub.name,
        sourceLabel: meta.sourceLabel,
      });
    }
  }

  return results;
}

function collectDebtOccurrences(
  debt: DebtRecordLike,
  snapshot: NotificationSnapshot,
  nowMs: number,
  elapsedSet: Set<string>,
  ignoreElapsed: boolean = false
): ReminderOccurrence[] {
  if (!debt || !debt.id || debt.isPaid || !debt.dueDate) return [];
  const prefs = snapshot.preferences;
  if (!ignoreElapsed && !prefs.categories.debts) return [];

  const remaining = getRemainingAmount(debt.amount, debt.payments);
  if (remaining <= 0) return [];

  const offsets = normalizeReminderOffsets(
    debt.reminderDaysBefore,
    debt.reminderEnabled,
    prefs.defaultLeadDays && prefs.defaultLeadDays.length > 0
      ? prefs.defaultLeadDays
      : DEFAULT_REMINDER_OFFSETS_DEBT
  );
  if (offsets.length === 0) return [];

  const tz = snapshot.timeZone;
  const dueDate = parseToLocalCalendarDate(debt.dueDate, tz);
  if (!dueDate) return [];

  const { hour, minute } = parseTimeString(prefs.reminderTime);
  const dueKey = toDateKey(dueDate);
  const privateCopy = getPrivateItemCopy();
  const results: ReminderOccurrence[] = [];

  for (const daysBefore of offsets) {
    const stageKey = buildStageKey('debt', debt.id, dueKey, daysBefore);
    if (!ignoreElapsed && elapsedSet.has(stageKey)) {
      continue;
    }

    const targetDate = addCalendarDays(dueDate, -daysBefore);
    const resolved = resolveLocalWallClockInstant(targetDate, hour, minute, tz);
    if (resolved.fireAtMs <= nowMs) continue;

    const detailed = buildItemDetailedCopy({
      kind: 'debt',
      name: debt.personName,
      amount: remaining,
      currency: debt.currency || snapshot.currencyCode,
      occurrenceDate: dueDate,
      locale: snapshot.locale,
      numberFormat: snapshot.numberFormat,
    });

    results.push({
      logicalId: buildLogicalId('debt', debt.id, dueKey, daysBefore),
      stageKey,
      sourceKind: 'debt',
      category: 'debts',
      channelId: NOTIFICATION_CHANNELS.DEBTS,
      itemId: debt.id,
      occurrenceDateKey: dueKey,
      stageDaysBefore: daysBefore,
      fireAtMs: resolved.fireAtMs,
      localDateKey: resolved.localDateKey,
      localTimeLabel: resolved.localTimeLabel,
      adjustedFromPreferred: resolved.adjustedFromPreferred,
      adjustmentReason: resolved.adjustmentReason,
      title: detailed.title,
      body: detailed.body,
      privateTitle: privateCopy.title,
      privateBody: privateCopy.body,
      route: { type: 'item', kind: 'debt', id: debt.id },
      priority: daysBefore === 0 ? 1 : 2,
      displayLabel: prefs.privatePreview ? `Money I owe (${resolved.localDateKey})` : debt.personName,
      sourceLabel: 'Money I owe',
    });
  }

  return results;
}

function collectCreditOccurrences(
  credit: CreditRecordLike,
  snapshot: NotificationSnapshot,
  nowMs: number,
  elapsedSet: Set<string>,
  ignoreElapsed: boolean = false
): ReminderOccurrence[] {
  if (!credit || !credit.id || credit.isReturned || !credit.expectedReturnDate) return [];
  const prefs = snapshot.preferences;
  if (!ignoreElapsed && !prefs.categories.credits) return [];

  const remaining = getRemainingAmount(credit.amount, credit.payments);
  if (remaining <= 0) return [];

  const offsets = normalizeReminderOffsets(
    credit.reminderDaysBefore,
    credit.reminderEnabled,
    prefs.defaultLeadDays && prefs.defaultLeadDays.length > 0
      ? prefs.defaultLeadDays
      : DEFAULT_REMINDER_OFFSETS_CREDIT
  );
  if (offsets.length === 0) return [];

  const tz = snapshot.timeZone;
  const returnDate = parseToLocalCalendarDate(credit.expectedReturnDate, tz);
  if (!returnDate) return [];

  const { hour, minute } = parseTimeString(prefs.reminderTime);
  const returnKey = toDateKey(returnDate);
  const privateCopy = getPrivateItemCopy();
  const results: ReminderOccurrence[] = [];

  for (const daysBefore of offsets) {
    const stageKey = buildStageKey('credit', credit.id, returnKey, daysBefore);
    if (!ignoreElapsed && elapsedSet.has(stageKey)) {
      continue;
    }

    const targetDate = addCalendarDays(returnDate, -daysBefore);
    const resolved = resolveLocalWallClockInstant(targetDate, hour, minute, tz);
    if (resolved.fireAtMs <= nowMs) continue;

    const detailed = buildItemDetailedCopy({
      kind: 'credit',
      name: credit.personName,
      amount: remaining,
      currency: credit.currency || snapshot.currencyCode,
      occurrenceDate: returnDate,
      locale: snapshot.locale,
      numberFormat: snapshot.numberFormat,
    });

    results.push({
      logicalId: buildLogicalId('credit', credit.id, returnKey, daysBefore),
      stageKey,
      sourceKind: 'credit',
      category: 'credits',
      channelId: NOTIFICATION_CHANNELS.CREDITS,
      itemId: credit.id,
      occurrenceDateKey: returnKey,
      stageDaysBefore: daysBefore,
      fireAtMs: resolved.fireAtMs,
      localDateKey: resolved.localDateKey,
      localTimeLabel: resolved.localTimeLabel,
      adjustedFromPreferred: resolved.adjustedFromPreferred,
      adjustmentReason: resolved.adjustmentReason,
      title: detailed.title,
      body: detailed.body,
      privateTitle: privateCopy.title,
      privateBody: privateCopy.body,
      route: { type: 'item', kind: 'credit', id: credit.id },
      priority: daysBefore === 0 ? 1 : 2,
      displayLabel: prefs.privatePreview
        ? `Money owed to me (${resolved.localDateKey})`
        : credit.personName,
      sourceLabel: 'Money owed to me',
    });
  }

  return results;
}

function buildPlannedRequestFromGroup(
  groupKey: string,
  members: ReminderOccurrence[],
  snapshot: NotificationSnapshot
): PlannedNotificationRequest {
  const sorted = [...members].sort((a, b) => a.logicalId.localeCompare(b.logicalId));
  const first = sorted[0];
  const isGroup = sorted.length > 1;
  const privatePreview = snapshot.preferences.privatePreview;

  const title = isGroup
    ? buildGroupCopy(sorted, first.category, privatePreview).title
    : privatePreview
    ? first.privateTitle
    : first.title;
  const body = isGroup
    ? buildGroupCopy(sorted, first.category, privatePreview).body
    : privatePreview
    ? first.privateBody
    : first.body;

  const identifier = isGroup
    ? `${NOTIFICATION_NAMESPACE}:grp:${first.channelId}:${first.fireAtMs}`
    : first.logicalId;

  const refId = !isGroup ? sanitizeOpaqueId(first.itemId) : undefined;
  const data: PlannedNotificationRequest['data'] = {
    ns: NOTIFICATION_NAMESPACE,
    v: NOTIFICATION_SCHEMA_VERSION,
    kind: isGroup ? 'group' : first.sourceKind,
    category: first.category,
    channelId: first.channelId,
    routeType: isGroup ? 'group' : first.route.type,
    routeKind: !isGroup && first.route.type === 'item' ? first.route.kind : undefined,
    refId,
    fireDateKey: first.localDateKey,
    count: sorted.length,
  };

  const memberLogicalIds = sorted.map((m) => m.logicalId);
  const memberItemIds = Array.from(new Set(sorted.map((m) => m.itemId)));
  const fingerprintInput = JSON.stringify({
    id: identifier,
    members: memberLogicalIds,
    fireAtMs: first.fireAtMs,
    channelId: first.channelId,
    title,
    body,
    privatePreview,
    locale: snapshot.locale,
    data,
  });

  const displayLabel = isGroup
    ? privatePreview
      ? `${sorted.length} reminders`
      : `${sorted.length} items (${first.sourceLabel})`
    : first.displayLabel;

  return {
    identifier,
    isGroup,
    groupKey,
    channelId: first.channelId,
    category: first.category,
    fireAtMs: first.fireAtMs,
    localDateKey: first.localDateKey,
    localTimeLabel: first.localTimeLabel,
    title,
    body,
    fingerprint: hashFingerprint(fingerprintInput),
    data,
    memberLogicalIds,
    memberItemIds,
    displayLabel,
    sourceLabel: first.sourceLabel,
    adjustedFromPreferred: sorted.some((m) => m.adjustedFromPreferred),
    adjustmentReason: sorted.find((m) => m.adjustmentReason)?.adjustmentReason,
  };
}

export function planNotifications(
  snapshot: NotificationSnapshot,
  nowMs: number,
  availableCapacity: number
): PlannerOutput {
  const safeCapacity = Math.max(0, Math.floor(availableCapacity));

  if (!snapshot.hydrated || !snapshot.preferences.masterEnabled) {
    return {
      requests: [],
      occurrences: [],
      deferred: [],
      earliestDeferredAtMs: null,
      availableCapacity: safeCapacity,
      usedCapacity: 0,
    };
  }

  const elapsedSet = new Set(snapshot.elapsedStageKeys || []);
  const allOccurrences: ReminderOccurrence[] = [];

  for (const sub of snapshot.subscriptions || []) {
    allOccurrences.push(...collectSubscriptionOccurrences(sub, snapshot, nowMs, elapsedSet));
  }
  for (const debt of snapshot.debts || []) {
    allOccurrences.push(...collectDebtOccurrences(debt, snapshot, nowMs, elapsedSet));
  }
  for (const credit of snapshot.credits || []) {
    allOccurrences.push(...collectCreditOccurrences(credit, snapshot, nowMs, elapsedSet));
  }

  const groupedMap = new Map<string, ReminderOccurrence[]>();
  for (const occ of allOccurrences) {
    const groupKey = `${occ.channelId}:${occ.fireAtMs}`;
    const existing = groupedMap.get(groupKey);
    if (existing) {
      existing.push(occ);
    } else {
      groupedMap.set(groupKey, [occ]);
    }
  }

  const candidates = Array.from(groupedMap.entries()).map(([groupKey, members]) => {
    const minPriority = Math.min(...members.map((m) => m.priority));
    const request = buildPlannedRequestFromGroup(groupKey, members, snapshot);
    return { request, members, minPriority };
  });

  candidates.sort((a, b) => {
    if (a.request.fireAtMs !== b.request.fireAtMs) {
      return a.request.fireAtMs - b.request.fireAtMs;
    }
    if (a.minPriority !== b.minPriority) {
      return a.minPriority - b.minPriority;
    }
    return a.request.identifier.localeCompare(b.request.identifier);
  });

  const selected = candidates.slice(0, safeCapacity);
  const overflow = candidates.slice(safeCapacity);

  const deferred: DeferredReminder[] = [];
  for (const item of overflow) {
    for (const member of item.members) {
      deferred.push({
        logicalId: member.logicalId,
        itemId: member.itemId,
        sourceKind: member.sourceKind,
        category: member.category,
        fireAtMs: member.fireAtMs,
        localDateKey: member.localDateKey,
        localTimeLabel: member.localTimeLabel,
        displayLabel: member.displayLabel,
        reason: 'quota_exhausted',
      });
    }
  }

  deferred.sort((a, b) => a.fireAtMs - b.fireAtMs);

  return {
    requests: selected.map((s) => s.request),
    occurrences: allOccurrences.sort((a, b) => a.fireAtMs - b.fireAtMs),
    deferred,
    earliestDeferredAtMs: deferred.length > 0 ? deferred[0].fireAtMs : null,
    availableCapacity: safeCapacity,
    usedCapacity: selected.length,
  };
}

export function previewItemReminders(params: {
  preferences: NotificationPreferences;
  timeZone: string;
  locale: string;
  nowMs: number;
  kind: 'subscription' | 'bill' | 'recharge' | 'debt' | 'credit';
  targetDate: string | null | undefined;
  isActive?: boolean;
  isCompleted?: boolean;
  isTrial?: boolean;
  cutoffTime?: string;
  reminderDaysBefore?: number[];
  reminderEnabled?: boolean;
}): ItemReminderPreview {
  const { preferences, timeZone, locale, nowMs, kind, targetDate } = params;

  if (!preferences.masterEnabled) {
    return {
      status: 'master_off',
      statusMessage: 'Notifications are off in SubDebt Settings.',
      nextOccurrences: [],
    };
  }

  if (params.isCompleted) {
    return {
      status: 'completed',
      statusMessage: 'Completed item — no reminders will be sent.',
      nextOccurrences: [],
    };
  }

  if (params.isActive === false) {
    return {
      status: 'paused',
      statusMessage: 'Paused — resume to schedule reminders.',
      nextOccurrences: [],
    };
  }

  const category: ReminderCategory =
    kind === 'bill' || kind === 'recharge'
      ? 'bills_recharges'
      : kind === 'debt'
      ? 'debts'
      : kind === 'credit'
      ? 'credits'
      : 'subscriptions_trials';

  if (!isCategoryEnabled(preferences.categories, category)) {
    return {
      status: 'category_off',
      statusMessage: 'This reminder category is turned off in Settings.',
      nextOccurrences: [],
    };
  }

  if (!targetDate) {
    return {
      status: 'no_date',
      statusMessage: 'No due date set — reminders will not be scheduled.',
      nextOccurrences: [],
    };
  }

  const defaults =
    kind === 'bill'
      ? DEFAULT_REMINDER_OFFSETS_BILL
      : kind === 'recharge'
      ? DEFAULT_REMINDER_OFFSETS_RECHARGE
      : kind === 'debt'
      ? DEFAULT_REMINDER_OFFSETS_DEBT
      : kind === 'credit'
      ? DEFAULT_REMINDER_OFFSETS_CREDIT
      : params.isTrial
      ? DEFAULT_REMINDER_OFFSETS_TRIAL
      : DEFAULT_REMINDER_OFFSETS_SUBSCRIPTION;

  const offsets = normalizeReminderOffsets(params.reminderDaysBefore, params.reminderEnabled, defaults);
  if (offsets.length === 0) {
    return {
      status: 'off',
      statusMessage: 'Reminders turned off for this item.',
      nextOccurrences: [],
    };
  }

  const occDate = parseToLocalCalendarDate(targetDate, timeZone);
  if (!occDate) {
    return {
      status: 'no_date',
      statusMessage: 'Invalid date — reminders will not be scheduled.',
      nextOccurrences: [],
    };
  }

  const upcoming: ItemReminderPreview['nextOccurrences'] = [];
  for (const daysBefore of offsets) {
    const target = addCalendarDays(occDate, -daysBefore);
    const resolved = resolveWithCutoff(
      target,
      preferences.reminderTime,
      occDate,
      kind === 'subscription' && !params.isTrial ? undefined : params.cutoffTime,
      timeZone,
      nowMs
    );
    if (resolved && resolved.fireAtMs > nowMs) {
      upcoming.push({
        stageDaysBefore: daysBefore,
        fireAtMs: resolved.fireAtMs,
        localDateKey: resolved.localDateKey,
        localTimeLabel: resolved.localTimeLabel,
        adjustedFromPreferred: resolved.adjustedFromPreferred,
        adjustmentReason: resolved.adjustmentReason,
      });
    }
  }

  upcoming.sort((a, b) => a.fireAtMs - b.fireAtMs);

  if (upcoming.length === 0) {
    const today = getCalendarDateFromMs(nowMs, timeZone);
    if (compareCalendarDates(occDate, today) < 0) {
      return {
        status: 'expired',
        statusMessage: 'Date has already passed.',
        nextOccurrences: [],
      };
    }
    return {
      status: 'past_time',
      statusMessage: `Reminder time (${preferences.reminderTime}) has passed for today.`,
      nextOccurrences: [],
    };
  }

  const hasCutoffShift = upcoming.some((u) => u.adjustmentReason === 'cutoff_earlier');
  const firstLabel = `${upcoming[0].localDateKey} at ${upcoming[0].localTimeLabel}`;
  const msg = hasCutoffShift
    ? `Adjusted earlier to respect cutoff. Next: ${firstLabel}.`
    : `Next reminder: ${firstLabel} (${upcoming.length} scheduled).`;

  return {
    status: 'scheduled',
    statusMessage: msg,
    nextOccurrences: upcoming,
  };
}

export function resolveItemOpaqueHash(itemId: string): string {
  return sanitizeOpaqueId(itemId);
}
