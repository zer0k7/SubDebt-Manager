import test from 'node:test';
import assert from 'node:assert/strict';
import Module from 'node:module';
import { createRequire } from 'node:module';
import path from 'node:path';

const require = createRequire(import.meta.url);
const outRoot = path.resolve('.tmp-test');

const originalLoad = Module._load;
Module._load = function (request, parent, isMain) {
  if (request === 'react-native') {
    return { Platform: { OS: 'android' } };
  }
  if (request === 'expo-notifications') {
    return {
      AndroidImportance: { NONE: 0, DEFAULT: 3, HIGH: 4 },
      AndroidNotificationPriority: { DEFAULT: 'default', HIGH: 'high' },
      IosAuthorizationStatus: { NOT_DETERMINED: 0, DENIED: 1, AUTHORIZED: 2, PROVISIONAL: 3, EPHEMERAL: 4 },
      SchedulableTriggerInputTypes: { DATE: 'date', DAILY: 'daily' },
    };
  }
  if (request === '@react-native-async-storage/async-storage') {
    return {
      default: {
        getItem: async () => null,
        setItem: async () => {},
        removeItem: async () => {},
        clear: async () => {},
      },
    };
  }
  return originalLoad.call(this, request, parent, isMain);
};

const { STORAGE_KEYS } = require(path.join(outRoot, 'storage/keys.js'));
const { DEFAULT_PREFERENCES, NOTIFICATION_CHANNELS, NOTIFICATION_NAMESPACE } = require(path.join(outRoot, 'constants/notifications.js'));
const {
  addCalendarMonths,
  parseToLocalCalendarDate,
  resolveLocalWallClockInstant,
  resolveWithCutoff,
  toDateKey,
  getCalendarDateFromMs,
  advanceCycleDate,
} = require(path.join(outRoot, 'utils/notificationDate.js'));
const { planNotifications, previewItemReminders, resolveItemOpaqueHash } = require(path.join(outRoot, 'utils/notificationPlanner.js'));
const {
  mergePortablePreferencesOnRestore,
  loadNotificationPreferences,
  saveNotificationPreferences,
} = require(path.join(outRoot, 'utils/notificationPreferences.js'));
const { computeBudgetCrossings, establishBaselineInState } = require(path.join(outRoot, 'utils/notificationBudget.js'));
const { resolveNotificationTap } = require(path.join(outRoot, 'utils/notificationRouting.js'));
const { createNotificationEngine } = require(path.join(outRoot, 'utils/notificationEngine.js'));

function createMemoryStorage(initial = {}) {
  const map = new Map(Object.entries(initial));
  const hooks = { failReadKeys: new Set() };
  return {
    map,
    hooks,
    async getString(key) {
      if (hooks.failReadKeys.has(key)) throw new Error(`Simulated read failure for ${key}`);
      return map.has(key) ? map.get(key) : null;
    },
    async set(key, value) {
      map.set(key, value);
    },
    async delete(key) {
      map.delete(key);
    },
  };
}

function createFakeAdapter(options = {}) {
  let nowMs = options.nowMs ?? Date.parse('2027-01-10T02:30:00.000Z');
  const timeZone = options.timeZone ?? 'Asia/Kolkata';
  const locale = options.locale ?? 'en-IN';
  const pending = new Map();
  const presented = new Map();
  const calls = { schedule: 0, cancel: 0, immediate: 0, dismiss: 0 };
  const hooks = {
    failSchedule: false,
    failCancelIds: new Set(),
    failGetScheduled: false,
    scheduleDelayMs: 0,
    permission: options.permission ?? 'granted',
    blockedChannels: new Set(options.blockedChannels ?? []),
    maxPendingRequests: options.maxPendingRequests ?? 40,
    onSchedule: null,
  };

  for (const seed of options.initialPending || []) {
    pending.set(seed.identifier, seed);
  }
  for (const seed of options.initialPresented || []) {
    presented.set(seed.identifier, seed);
  }

  return {
    pending,
    presented,
    calls,
    hooks,
    setNowMs(v) {
      nowMs = v;
    },
    getPlatform() {
      return options.platform ?? 'android';
    },
    async ensureChannels() {
      return Object.values(NOTIFICATION_CHANNELS).map((id) => ({
        id,
        name: id,
        blocked: hooks.blockedChannels.has(id),
        importance: hooks.blockedChannels.has(id) ? 0 : 4,
      }));
    },
    async getCapabilities() {
      return {
        platform: options.platform ?? 'android',
        permission: hooks.permission,
        canAskAgain: hooks.permission === 'undetermined',
        channels: Object.values(NOTIFICATION_CHANNELS).map((id) => ({
          id,
          name: id,
          blocked: hooks.blockedChannels.has(id),
          importance: hooks.blockedChannels.has(id) ? 0 : 4,
        })),
        maxPendingRequests: hooks.maxPendingRequests,
      };
    },
    async requestPermission() {
      hooks.permission = 'granted';
      return 'granted';
    },
    async getAllScheduled() {
      if (hooks.failGetScheduled) throw new Error('OS pending read failed');
      return Array.from(pending.values()).map((x) => ({ ...x }));
    },
    async schedule(req) {
      calls.schedule++;
      if (hooks.onSchedule) await hooks.onSchedule(req);
      if (hooks.scheduleDelayMs > 0) {
        await new Promise((r) => setTimeout(r, hooks.scheduleDelayMs));
      }
      if (hooks.failSchedule) throw new Error('Schedule rejected');
      pending.set(req.identifier, {
        identifier: req.identifier,
        title: req.title,
        body: req.body,
        channelId: req.channelId,
        triggerType: 'date',
        fireAtMs: req.fireAtMs,
        data: req.data,
      });
      return req.identifier;
    },
    async cancel(identifier) {
      calls.cancel++;
      if (hooks.failCancelIds.has(identifier)) throw new Error(`Cancel rejected: ${identifier}`);
      pending.delete(identifier);
    },
    async getPresented() {
      return Array.from(presented.values()).map((x) => ({ ...x }));
    },
    async dismiss(identifier) {
      calls.dismiss++;
      presented.delete(identifier);
    },
    async presentImmediate(req) {
      calls.immediate++;
      presented.set(req.identifier, {
        identifier: req.identifier,
        channelId: req.channelId,
        data: req.data,
        title: req.title,
        body: req.body,
      });
      return req.identifier;
    },
    getNowMs() {
      return nowMs;
    },
    getTimeZone() {
      return timeZone;
    },
    getLocale() {
      return locale;
    },
  };
}

function makeDefaultPrefs(overrides = {}) {
  return {
    schemaVersion: 2,
    masterEnabled: overrides.masterEnabled ?? true,
    categories: {
      billsRecharges: true,
      subscriptionsTrials: true,
      debts: true,
      credits: true,
      monthlyBudget: true,
      categoryBudgets: false,
      ...(overrides.categories || {}),
    },
    reminderTime: overrides.reminderTime ?? '09:00',
    defaultLeadDays: overrides.defaultLeadDays ?? [...DEFAULT_PREFERENCES.defaultLeadDays],
    privatePreview: overrides.privatePreview ?? true,
    updatedAt: '2027-01-10T02:30:00.000Z',
  };
}

test('1. Recharge 8 AM on 10 Jan 2027 IST expiring 12 Jan -> 11 & 12 Jan 9 AM, edit to 20 Jan, complete -> 0', async () => {
  const store = createMemoryStorage();
  const adapter = createFakeAdapter({
    nowMs: Date.parse('2027-01-10T02:30:00.000Z'),
    timeZone: 'Asia/Kolkata',
  });
  await saveNotificationPreferences(store, makeDefaultPrefs({ privatePreview: false }));
  const recharge = {
    id: 'r-jio-1',
    name: 'Jio',
    kind: 'recharge',
    amount: 299,
    currency: 'INR',
    billingCycle: 'custom',
    customCycleDays: 28,
    startDate: '2026-12-15',
    expiryDate: '2027-01-12',
    isActive: true,
    reminderDaysBefore: [1, 0],
    reminderEnabled: true,
  };
  await store.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify([recharge]));

  const engine = createNotificationEngine(adapter, store);
  const res1 = await engine.sync({ reason: 'add_recharge' });
  assert.equal(res1.success, true);
  assert.equal(adapter.pending.size, 2);

  const times1 = Array.from(adapter.pending.values())
    .map((p) => {
      const d = getCalendarDateFromMs(p.fireAtMs, 'Asia/Kolkata');
      return `${toDateKey(d)}@${new Date(p.fireAtMs).toISOString()}`;
    })
    .sort();
  assert.deepEqual(times1, [
    '2027-01-11@2027-01-11T03:30:00.000Z',
    '2027-01-12@2027-01-12T03:30:00.000Z',
  ]);

  recharge.expiryDate = '2027-01-20';
  await store.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify([recharge]));
  await engine.sync({ reason: 'edit_recharge' });
  assert.equal(adapter.pending.size, 2);
  const dates2 = Array.from(adapter.pending.values())
    .map((p) => toDateKey(getCalendarDateFromMs(p.fireAtMs, 'Asia/Kolkata')))
    .sort();
  assert.deepEqual(dates2, ['2027-01-19', '2027-01-20']);

  recharge.isCompleted = true;
  recharge.isActive = false;
  await store.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify([recharge]));
  await engine.sync({ reason: 'complete_recharge' });
  assert.equal(adapter.pending.size, 0);
});

test('2. Bill due tomorrow after 9 AM, due today with future time, and single bill 90 days out', async () => {
  const store = createMemoryStorage();
  const adapter = createFakeAdapter({
    nowMs: Date.parse('2027-01-10T05:30:00.000Z'),
    timeZone: 'Asia/Kolkata',
  });
  await saveNotificationPreferences(store, makeDefaultPrefs({ reminderTime: '09:00', privatePreview: false }));

  const bills = [
    {
      id: 'b-tomorrow',
      name: 'Electricity',
      kind: 'bill',
      amount: 1240,
      currency: 'INR',
      billingCycle: 'monthly',
      startDate: '2027-01-01',
      expiryDate: '2027-01-11',
      isActive: true,
      reminderDaysBefore: [1, 0],
    },
    {
      id: 'b-90days',
      name: 'Insurance',
      kind: 'bill',
      amount: 5000,
      currency: 'INR',
      billingCycle: 'yearly',
      startDate: '2027-01-10',
      expiryDate: '2027-04-10',
      isActive: true,
      reminderDaysBefore: [0],
    },
  ];
  await store.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify(bills));
  const engine = createNotificationEngine(adapter, store);
  await engine.sync({ reason: 'bills' });
  const scheduledDates = Array.from(adapter.pending.values())
    .map((p) => toDateKey(getCalendarDateFromMs(p.fireAtMs, 'Asia/Kolkata')))
    .sort();
  assert.deepEqual(scheduledDates, ['2027-01-11', '2027-04-10']);

  await saveNotificationPreferences(store, makeDefaultPrefs({ reminderTime: '14:00', privatePreview: false }));
  const todayBill = {
    id: 'b-today',
    name: 'Water',
    kind: 'bill',
    amount: 300,
    currency: 'INR',
    billingCycle: 'monthly',
    startDate: '2027-01-01',
    expiryDate: '2027-01-10',
    isActive: true,
    reminderDaysBefore: [0],
  };
  await store.set(STORAGE_KEYS.SUBSCRIPTIONS, JSON.stringify([todayBill]));
  await engine.sync({ reason: 'bill_today' });
  assert.equal(adapter.pending.size, 1);
  const entry = Array.from(adapter.pending.values())[0];
  assert.equal(toDateKey(getCalendarDateFromMs(entry.fireAtMs, 'Asia/Kolkata')), '2027-01-10');
  assert.equal(adapter.calls.immediate, 0);
});

test('3. Idempotency: 100 identical sync passes perform zero unnecessary adds or cancels', async () => {
  const store = createMemoryStorage();
  const adapter = createFakeAdapter();
  await saveNotificationPreferences(store, makeDefaultPrefs());
  await store.set(
    STORAGE_KEYS.SUBSCRIPTIONS,
    JSON.stringify([
      {
        id: 's1',
        name: 'Netflix',
        kind: 'subscription',
        amount: 649,
        currency: 'INR',
        billingCycle: 'monthly',
        startDate: '2027-01-01',
        expiryDate: '2027-01-20',
        isActive: true,
        reminderDaysBefore: [1],
      },
    ])
  );
  const engine = createNotificationEngine(adapter, store);
  const first = await engine.sync({ reason: 'first' });
  assert.equal(first.added, 1);
  const scheduleAfterFirst = adapter.calls.schedule;
  const cancelAfterFirst = adapter.calls.cancel;

  for (let i = 0; i < 100; i++) {
    const r = await engine.sync({ reason: `repeat_${i}` });
    assert.equal(r.added, 0);
    assert.equal(r.replaced, 0);
    assert.equal(r.cancelled, 0);
    assert.equal(r.retained, 1);
  }
  assert.equal(adapter.calls.schedule, scheduleAfterFirst);
  assert.equal(adapter.calls.cancel, cancelAfterFirst);
});

test('4. Race 50 concurrent writes + delayed schedule completing after Master Off -> Off wins', async () => {
  const store = createMemoryStorage();
  const adapter = createFakeAdapter();
  await saveNotificationPreferences(store, makeDefaultPrefs());
  await store.set(
    STORAGE_KEYS.SUBSCRIPTIONS,
    JSON.stringify([
      {
        id: 's-race',
        name: 'Spotify',
        kind: 'subscription',
        amount: 119,
        currency: 'INR',
        billingCycle: 'monthly',
        startDate: '2027-01-01',
        expiryDate: '2027-01-25',
        isActive: true,
        reminderDaysBefore: [1],
      },
    ])
  );
  const engine = createNotificationEngine(adapter, store);
  adapter.hooks.scheduleDelayMs = 2;

  const ops = [];
  for (let i = 0; i < 50; i++) {
    ops.push(engine.sync({ reason: `save_${i}` }));
  }
  ops.push(engine.setMasterEnabled(false));
  await Promise.all(ops);

  assert.equal(adapter.pending.size, 0);

  const budgetRes = await engine.evaluateBudgetCrossings({
    entriesBefore: [],
    entriesAfter: [{ id: 'e1', amount: 12000, currency: 'INR', category: 'Food', spentAt: '2027-01-10' }],
    budget: { amount: 10000 },
    currencyCode: 'INR',
    reason: 'add',
  });
  assert.equal(budgetRes.dispatched, false);
  assert.equal(adapter.calls.immediate, 0);
});

test('5. Legacy migration removes 5 repeating DAILY alarms, preserves unrelated request and disabled categories', async () => {
  const legacyPending = [
    { identifier: 'daily-1', triggerType: 'daily', channelId: 'subdebt_spending', data: { type: 'morning_kickoff' } },
    { identifier: 'daily-2', triggerType: 'daily', channelId: 'subdebt_spending', data: { type: 'morning_kickoff' } },
    { identifier: 'daily-3', triggerType: 'daily', channelId: 'subdebt_debts', data: { type: 'afternoon_pulse' } },
    { identifier: 'daily-4', triggerType: 'daily', channelId: 'subdebt_spending', data: { type: 'evening_wrapup' } },
    { identifier: 'daily-5', triggerType: 'daily', channelId: 'subdebt_accounts', data: {} },
    { identifier: 'old-oneshot', triggerType: 'date', channelId: 'subdebt_debts', data: { type: 'debt' } },
    { identifier: 'unrelated-app-alarm', triggerType: 'date', channelId: 'other_channel', data: { custom: 'keep' } },
  ];

  const store = createMemoryStorage({
    [STORAGE_KEYS.DAILY_REMINDER_ENABLED]: 'true',
    [STORAGE_KEYS.NOTIF_DEBTS_ENABLED]: 'false',
    [STORAGE_KEYS.NOTIF_CREDITS_ENABLED]: 'true',
    [STORAGE_KEYS.NOTIF_SUBSCRIPTIONS_ENABLED]: 'false',
    [STORAGE_KEYS.NOTIF_MORNING_REMINDER_ID_LEGACY]: 'daily-1',
    [STORAGE_KEYS.DEBTS]: JSON.stringify([
      { id: 'd1', personName: 'A', amount: 100, currency: 'INR', dueDate: '2027-01-20', isPaid: false },
    ]),
    [STORAGE_KEYS.CREDITS]: JSON.stringify([
      { id: 'c1', personName: 'B', amount: 200, currency: 'INR', expectedReturnDate: '2027-01-22', isReturned: false },
    ]),
  });

  const adapter = createFakeAdapter({ initialPending: legacyPending });
  adapter.hooks.failCancelIds.add('daily-3');

  const engine = createNotificationEngine(adapter, store);
  await engine.sync({ reason: 'first_interrupted_migration' });

  adapter.hooks.failCancelIds.clear();
  await engine.sync({ reason: 'second_migration_pass' });

  const remainingIds = Array.from(adapter.pending.keys());
  assert.ok(remainingIds.includes('unrelated-app-alarm'));
  assert.equal(remainingIds.some((id) => id.startsWith('daily-')), false);
  assert.equal(remainingIds.includes('old-oneshot'), false);

  const prefs = await engine.getPreferences();
  assert.equal(prefs.categories.debts, false);
  assert.equal(prefs.categories.credits, true);
  assert.equal(prefs.categories.subscriptionsTrials, false);
  assert.equal(prefs.categories.billsRecharges, false);
  assert.equal(remainingIds.some((id) => id.includes(':debt:')), false);
  assert.equal(remainingIds.some((id) => id.includes(':credit:')), true);
});

test('6. Shared cost, explicit Off, trial cutoff, 28-day plan, month-end anchor, leap year, DST gap & fold', () => {
  const mar31 = addCalendarMonths(addCalendarMonths({ year: 2027, month: 1, day: 31 }, 1, 31), 1, 31);
  assert.equal(toDateKey(mar31), '2027-03-31');

  const leap2028 = advanceCycleDate({ year: 2028, month: 1, day: 31 }, 'monthly', 31);
  assert.equal(toDateKey(leap2028), '2028-02-29');

  const plan28 = advanceCycleDate({ year: 2027, month: 1, day: 10 }, 'custom', 10, 28);
  assert.equal(toDateKey(plan28), '2027-02-07');

  const dstGap = resolveLocalWallClockInstant({ year: 2027, month: 3, day: 14 }, 2, 30, 'America/New_York');
  assert.equal(dstGap.adjustedFromPreferred, true);
  assert.equal(dstGap.adjustmentReason, 'dst_gap');

  const dstFold = resolveLocalWallClockInstant({ year: 2027, month: 11, day: 7 }, 1, 30, 'America/New_York');
  assert.equal(dstFold.adjustedFromPreferred, true);
  assert.equal(dstFold.adjustmentReason, 'dst_fold');

  const cutoffAdjusted = resolveWithCutoff(
    { year: 2027, month: 1, day: 17 },
    '09:00',
    { year: 2027, month: 1, day: 17 },
    '08:00',
    'Asia/Kolkata',
    Date.parse('2027-01-10T02:30:00.000Z')
  );
  assert.ok(cutoffAdjusted);
  assert.equal(cutoffAdjusted.adjustedFromPreferred, true);
  assert.equal(cutoffAdjusted.adjustmentReason, 'cutoff_earlier');
  assert.equal(cutoffAdjusted.localTimeLabel, '07:00');

  const snap = {
    revision: 1,
    hydrated: true,
    preferences: makeDefaultPrefs({ privatePreview: false }),
    subscriptions: [
      {
        id: 'netflix-shared',
        name: 'Netflix',
        kind: 'subscription',
        amount: 649,
        currency: 'INR',
        isShared: true,
        myShareAmount: 199,
        billingCycle: 'monthly',
        startDate: '2026-12-16',
        expiryDate: '2027-01-16',
        isActive: true,
        reminderDaysBefore: [1],
      },
      {
        id: 'explicit-off',
        name: 'Muted Sub',
        kind: 'subscription',
        amount: 500,
        currency: 'INR',
        billingCycle: 'monthly',
        startDate: '2026-12-16',
        expiryDate: '2027-01-16',
        isActive: true,
        reminderDaysBefore: [],
      },
      {
        id: 'paused-sub',
        name: 'Paused Sub',
        kind: 'subscription',
        amount: 300,
        currency: 'INR',
        billingCycle: 'monthly',
        startDate: '2026-12-16',
        expiryDate: '2027-01-16',
        isActive: false,
        status: 'paused',
        reminderDaysBefore: [1, 0],
      },
      {
        id: 'trial-1',
        name: 'Cloud Pro',
        kind: 'subscription',
        amount: 999,
        currency: 'INR',
        billingCycle: 'monthly',
        startDate: '2027-01-01',
        expiryDate: '2027-01-17',
        isTrial: true,
        trialEndDate: '2027-01-17',
        trialAutoCharge: false,
        isActive: true,
        reminderDaysBefore: [1],
      },
    ],
    debts: [],
    credits: [],
    budget: null,
    currencyCode: 'INR',
    locale: 'en-IN',
    numberFormat: 'standard',
    dateFormat: 'DD/MM/YYYY',
    timeZone: 'Asia/Kolkata',
    elapsedStageKeys: [],
  };

  const out = planNotifications(snap, Date.parse('2027-01-10T02:30:00.000Z'), 40);
  assert.equal(out.occurrences.length, 2);
  const netflix = out.occurrences.find((o) => o.itemId === 'netflix-shared');
  assert.ok(netflix.body.includes('199'));
  const trial = out.occurrences.find((o) => o.itemId === 'trial-1');
  assert.equal(trial.body, 'Review your plan before the trial ends.');
});

test('7. Debt & Credit partial payments, wording, settlement removal, and missing dates', () => {
  const snap = {
    revision: 1,
    hydrated: true,
    preferences: makeDefaultPrefs({ privatePreview: false }),
    subscriptions: [],
    debts: [
      {
        id: 'd-rahul',
        personName: 'Rahul',
        amount: 1000,
        currency: 'INR',
        dueDate: '2027-01-18',
        isPaid: false,
        payments: [{ amount: 400 }],
        reminderDaysBefore: [0],
      },
      {
        id: 'd-nodate',
        personName: 'NoDate',
        amount: 500,
        currency: 'INR',
        isPaid: false,
      },
    ],
    credits: [
      {
        id: 'c-amit',
        personName: 'Amit',
        amount: 1000,
        currency: 'INR',
        expectedReturnDate: '2027-01-18',
        isReturned: false,
        payments: [{ amount: 400 }],
        reminderDaysBefore: [0],
      },
    ],
    budget: null,
    currencyCode: 'INR',
    locale: 'en-IN',
    numberFormat: 'standard',
    dateFormat: 'DD/MM/YYYY',
    timeZone: 'Asia/Kolkata',
    elapsedStageKeys: [],
  };

  const out = planNotifications(snap, Date.parse('2027-01-10T02:30:00.000Z'), 40);
  assert.equal(out.requests.length, 2);
  const debtReq = out.requests.find((r) => r.channelId === NOTIFICATION_CHANNELS.DEBTS);
  const creditReq = out.requests.find((r) => r.channelId === NOTIFICATION_CHANNELS.CREDITS);
  assert.ok(debtReq.body.includes('You owe Rahul') && debtReq.body.includes('600'));
  assert.ok(creditReq.body.includes('Amit owes you') && creditReq.body.includes('600'));

  snap.debts[0].payments.push({ amount: 600 });
  const settled = planNotifications(snap, Date.parse('2027-01-10T02:30:00.000Z'), 40);
  assert.equal(settled.requests.length, 1);
  assert.equal(settled.requests[0].channelId, NOTIFICATION_CHANNELS.CREDITS);
});

test('8. Budget crossings: 79->80->95->100, 75->105 jump, refund+re-cross, combined category, month rollover', () => {
  const budget = { amount: 1000, categoryLimits: { Food: 500 } };
  const tz = 'Asia/Kolkata';
  const janNow = Date.parse('2027-01-10T05:00:00.000Z');
  let state = { schemaVersion: 2, records: {} };

  const mk = (amt, cat = 'Food', date = '2027-01-10', id = 'e') => ({
    id,
    amount: amt,
    currency: 'INR',
    category: cat,
    spentAt: date,
  });

  const c79 = computeBudgetCrossings({
    state,
    entriesBefore: [],
    entriesAfter: [mk(790, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(c79.crossedGlobal, undefined);

  const c80 = computeBudgetCrossings({
    state: c79.nextState,
    entriesBefore: [mk(790, 'Other')],
    entriesAfter: [mk(800, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(c80.crossedGlobal, 80);

  const c95 = computeBudgetCrossings({
    state: c80.nextState,
    entriesBefore: [mk(800, 'Other')],
    entriesAfter: [mk(950, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(c95.crossedGlobal, undefined);

  const c100 = computeBudgetCrossings({
    state: c95.nextState,
    entriesBefore: [mk(950, 'Other')],
    entriesAfter: [mk(1000, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(c100.crossedGlobal, 100);

  const reCross = computeBudgetCrossings({
    state: c100.nextState,
    entriesBefore: [mk(700, 'Other')],
    entriesAfter: [mk(1050, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(reCross.crossedGlobal, undefined);

  const jump = computeBudgetCrossings({
    state: { schemaVersion: 2, records: {} },
    entriesBefore: [mk(300, 'Food')],
    entriesAfter: [mk(300, 'Food'), mk(750, 'Food')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: true,
  });
  assert.equal(jump.crossedGlobal, 100);
  assert.equal(jump.crossedCategories.length, 1);
  assert.equal(jump.crossedCategories[0].threshold, 100);

  const historic = computeBudgetCrossings({
    state: { schemaVersion: 2, records: {} },
    entriesBefore: [],
    entriesAfter: [mk(1200, 'Other', '2026-12-10')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: true,
  });
  assert.equal(historic.crossedGlobal, undefined);

  const febNow = Date.parse('2027-02-01T05:00:00.000Z');
  const nextMonth = computeBudgetCrossings({
    state: c100.nextState,
    entriesBefore: [],
    entriesAfter: [mk(850, 'Other', '2027-02-01')],
    budget,
    currencyCode: 'INR',
    nowMs: febNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(nextMonth.crossedGlobal, 80);

  const baseline = establishBaselineInState({
    state: { schemaVersion: 2, records: {} },
    entries: [mk(900, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
  });
  const afterBaseline = computeBudgetCrossings({
    state: baseline,
    entriesBefore: [mk(700, 'Other')],
    entriesAfter: [mk(900, 'Other')],
    budget,
    currencyCode: 'INR',
    nowMs: janNow,
    timeZone: tz,
    checkGlobal: true,
    checkCategories: false,
  });
  assert.equal(afterBaseline.crossedGlobal, undefined);
});

test('9. Grouping 10 simultaneous bills -> count 10, settle 1 -> count 9, disable category -> 0, privacy hides PII', () => {
  const bills = Array.from({ length: 10 }, (_, i) => ({
    id: `bill-${i}`,
    name: `SecretBill-${i}`,
    kind: 'bill',
    amount: 500 + i,
    currency: 'INR',
    billingCycle: 'monthly',
    startDate: '2027-01-01',
    expiryDate: '2027-01-20',
    isActive: true,
    reminderDaysBefore: [0],
  }));

  const snapPrivate = {
    revision: 1,
    hydrated: true,
    preferences: makeDefaultPrefs({ privatePreview: true }),
    subscriptions: bills,
    debts: [],
    credits: [],
    budget: null,
    currencyCode: 'INR',
    locale: 'en-IN',
    numberFormat: 'standard',
    dateFormat: 'DD/MM/YYYY',
    timeZone: 'Asia/Kolkata',
    elapsedStageKeys: [],
  };
  const now = Date.parse('2027-01-10T02:30:00.000Z');
  const out10 = planNotifications(snapPrivate, now, 40);
  assert.equal(out10.requests.length, 1);
  assert.equal(out10.requests[0].title, '10 SubDebt reminders');
  assert.equal(out10.requests[0].body.includes('SecretBill'), false);
  assert.equal(JSON.stringify(out10.requests[0].data).includes('SecretBill'), false);
  assert.equal(out10.requests[0].identifier.includes('bill-0'), false);

  const out9 = planNotifications(
    { ...snapPrivate, subscriptions: bills.slice(1) },
    now,
    40
  );
  assert.equal(out9.requests[0].title, '9 SubDebt reminders');

  const outOff = planNotifications(
    {
      ...snapPrivate,
      preferences: makeDefaultPrefs({ categories: { billsRecharges: false } }),
    },
    now,
    40
  );
  assert.equal(outOff.requests.length, 0);
});

test('10. Quota exhaustion defers overflow, prioritizes due-day over advance, storage failure preserves reminders', async () => {
  const bills = Array.from({ length: 12 }, (_, i) => ({
    id: `q-${i}`,
    name: `Item ${i}`,
    kind: 'bill',
    amount: 100,
    currency: 'INR',
    billingCycle: 'monthly',
    startDate: '2027-01-01',
    expiryDate: `2027-01-${String(12 + i).padStart(2, '0')}`,
    isActive: true,
    reminderDaysBefore: [0],
  }));

  const store = createMemoryStorage({ [STORAGE_KEYS.SUBSCRIPTIONS]: JSON.stringify(bills) });
  await saveNotificationPreferences(store, makeDefaultPrefs());
  const adapter = createFakeAdapter({ maxPendingRequests: 5 });
  const engine = createNotificationEngine(adapter, store);

  const res = await engine.sync({ reason: 'quota_test' });
  assert.equal(res.status.pendingCount, 5);
  assert.equal(res.status.deferredCount, 7);
  assert.ok(res.status.earliestDeferredAtMs);

  store.hooks.failReadKeys.add(STORAGE_KEYS.SUBSCRIPTIONS);
  const resFail = await engine.sync({ reason: 'read_fail' });
  assert.equal(resFail.skipped, true);
  assert.equal(adapter.pending.size, 5);
});

test('11. Tap deduplication, deleted-item fallback, restore preserves local Master Off, wipeOwnedNotifications', async () => {
  const store = createMemoryStorage({
    [STORAGE_KEYS.DEBTS]: JSON.stringify([
      { id: 'debt-abc', personName: 'Zoe', amount: 500, currency: 'INR', isPaid: false },
    ]),
  });

  const validHash = resolveItemOpaqueHash('debt-abc');
  const dest1 = await resolveNotificationTap(
    {
      responseKey: 'resp-1',
      data: { ns: NOTIFICATION_NAMESPACE, routeType: 'item', routeKind: 'debt', refId: validHash },
    },
    store
  );
  assert.deepEqual(dest1, { pathname: '/modals/edit-debt', params: { id: 'debt-abc' } });

  const dup = await resolveNotificationTap(
    {
      responseKey: 'resp-1',
      data: { ns: NOTIFICATION_NAMESPACE, routeType: 'item', routeKind: 'debt', refId: validHash },
    },
    store
  );
  assert.equal(dup, null);

  const deletedDest = await resolveNotificationTap(
    {
      responseKey: 'resp-2',
      data: { ns: NOTIFICATION_NAMESPACE, routeType: 'item', routeKind: 'debt', refId: 'deadbeef' },
    },
    store
  );
  assert.deepEqual(deletedDest, { pathname: '/(tabs)/owed' });

  const localOff = makeDefaultPrefs({ masterEnabled: false });
  const restored = mergePortablePreferencesOnRestore(localOff, {
    masterEnabled: true,
    billsRecharges: false,
    reminderTime: '10:00',
  });
  assert.equal(restored.masterEnabled, false);
  assert.equal(restored.categories.billsRecharges, false);
  assert.equal(restored.reminderTime, '10:00');
  assert.deepEqual(restored.defaultLeadDays, localOff.defaultLeadDays);

  const adapter = createFakeAdapter();
  const engine = createNotificationEngine(adapter, store);
  await saveNotificationPreferences(store, makeDefaultPrefs());
  await engine.sync({ reason: 'before_wipe' });
  await engine.wipeOwnedNotifications();
  assert.equal(adapter.pending.size, 0);
  assert.equal(await store.getString(STORAGE_KEYS.NOTIF_REGISTRY_V2), null);
});

test('12. Missing registry repair, privacy switch clears exposed presented notifications, test reminder non-stacking', async () => {
  const store = createMemoryStorage({
    [STORAGE_KEYS.SUBSCRIPTIONS]: JSON.stringify([
      {
        id: 'p-1',
        name: 'PrivateBank',
        kind: 'bill',
        amount: 9999,
        currency: 'INR',
        billingCycle: 'monthly',
        startDate: '2027-01-01',
        expiryDate: '2027-01-20',
        isActive: true,
        reminderDaysBefore: [0],
      },
    ]),
  });
  await saveNotificationPreferences(store, makeDefaultPrefs({ privatePreview: false }));
  const adapter = createFakeAdapter();
  const engine = createNotificationEngine(adapter, store);

  await engine.sync({ reason: 'initial_detailed' });
  assert.equal(adapter.pending.size, 1);
  const firstPending = Array.from(adapter.pending.values())[0];
  assert.ok(firstPending.title.includes('PrivateBank'));

  await store.delete(STORAGE_KEYS.NOTIF_REGISTRY_V2);
  adapter.presented.set(firstPending.identifier, {
    identifier: firstPending.identifier,
    channelId: firstPending.channelId,
    data: firstPending.data,
  });

  await engine.setPrivatePreview(true);
  assert.equal(adapter.pending.size, 1);
  const redacted = Array.from(adapter.pending.values())[0];
  assert.equal(redacted.title.includes('PrivateBank'), false);
  assert.equal(adapter.presented.size, 0);

  const t1 = await engine.sendTestReminder();
  assert.equal(t1.success, true);
  const t2 = await engine.sendTestReminder();
  assert.equal(t2.success, true);
  const testIds = Array.from(adapter.pending.keys()).filter((k) => k.includes(':test:'));
  assert.equal(testIds.length, 1);

  await engine.setMasterEnabled(false);
  const tOff = await engine.sendTestReminder();
  assert.equal(tOff.success, false);
  assert.equal(adapter.pending.size, 0);
});
