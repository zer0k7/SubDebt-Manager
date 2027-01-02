import { NotificationChannelId, NotificationPreferences, MigrationState } from '../types/notifications';

export const NOTIFICATION_NAMESPACE = 'subdebt.n2';
export const NOTIFICATION_SCHEMA_VERSION = 2;

export const NOTIFICATION_CHANNELS: Record<
  'DEFAULT' | 'BILLS' | 'SUBSCRIPTIONS' | 'DEBTS' | 'CREDITS' | 'SPENDING',
  NotificationChannelId
> = {
  DEFAULT: 'default',
  BILLS: 'subdebt_bills',
  SUBSCRIPTIONS: 'subdebt_subscriptions',
  DEBTS: 'subdebt_debts',
  CREDITS: 'subdebt_credits',
  SPENDING: 'subdebt_spending',
};

export interface ChannelDefinition {
  id: NotificationChannelId;
  name: string;
  description: string;
  lightColor: string;
  importanceLevel: 'default' | 'high';
}

export const CHANNEL_DEFINITIONS: ChannelDefinition[] = [
  {
    id: NOTIFICATION_CHANNELS.BILLS,
    name: 'Bills & Recharges',
    description: 'Due dates for bills and prepaid plan expiries',
    lightColor: '#0D9488',
    importanceLevel: 'high',
  },
  {
    id: NOTIFICATION_CHANNELS.SUBSCRIPTIONS,
    name: 'Subscriptions & Trials',
    description: 'Upcoming renewals and ending free trials',
    lightColor: '#7C3AED',
    importanceLevel: 'high',
  },
  {
    id: NOTIFICATION_CHANNELS.DEBTS,
    name: 'Money I Owe',
    description: 'Due dates for borrowed money repayments',
    lightColor: '#EF4444',
    importanceLevel: 'high',
  },
  {
    id: NOTIFICATION_CHANNELS.CREDITS,
    name: 'Money Owed to Me',
    description: 'Expected return dates for lent money',
    lightColor: '#16A34A',
    importanceLevel: 'default',
  },
  {
    id: NOTIFICATION_CHANNELS.SPENDING,
    name: 'Budget Alerts',
    description: 'Monthly and category budget threshold crossings',
    lightColor: '#D97706',
    importanceLevel: 'default',
  },
  {
    id: NOTIFICATION_CHANNELS.DEFAULT,
    name: 'General Reminders',
    description: 'Test and general SubDebt notifications',
    lightColor: '#0284C7',
    importanceLevel: 'default',
  },
];

export const RETIRED_LEGACY_CHANNEL_IDS = ['subdebt_accounts'] as const;

export const LEGACY_TRIGGER_TYPES = new Set(['daily', 'weekly', 'monthly', 'yearly']);

export const LEGACY_DATA_TYPES = new Set([
  'morning_kickoff',
  'afternoon_pulse',
  'evening_wrapup',
  'budget_alert',
  'category_budget_alert',
  'subscription',
  'debt',
]);

export const DEFAULT_REMINDER_TIME = '09:00';
export const DEFAULT_REMINDER_OFFSETS_BILL = [1, 0];
export const DEFAULT_REMINDER_OFFSETS_RECHARGE = [1, 0];
export const DEFAULT_REMINDER_OFFSETS_SUBSCRIPTION = [1, 0];
export const DEFAULT_REMINDER_OFFSETS_TRIAL = [1, 0];
export const DEFAULT_REMINDER_OFFSETS_DEBT = [1, 0];
export const DEFAULT_REMINDER_OFFSETS_CREDIT = [1, 0];

export const LEAD_DAY_PRESETS = [
  { value: 0, label: 'Same day' },
  { value: 1, label: '1 day' },
  { value: 3, label: '3 days' },
  { value: 7, label: '7 days' },
] as const;

export const DEFAULT_PREFERENCES: NotificationPreferences = {
  schemaVersion: 2,
  masterEnabled: true,
  categories: {
    billsRecharges: true,
    subscriptionsTrials: true,
    debts: true,
    credits: true,
    monthlyBudget: true,
    categoryBudgets: false,
  },
  reminderTime: DEFAULT_REMINDER_TIME,
  defaultLeadDays: [1, 0],
  privatePreview: false,
  updatedAt: '1970-01-01T00:00:00.000Z',
};

export const INITIAL_MIGRATION_STATE: MigrationState = {
  schemaVersion: 2,
  legacyInventoryDone: false,
  legacyAlarmsCleaned: false,
  preferencesMigrated: false,
  budgetBaselineMigrated: false,
  completedAt: null,
  unobservableLegacyNote: null,
};

export const PENDING_LIMIT_ANDROID = 48;
export const PENDING_LIMIT_IOS = 64;
export const PENDING_HEADROOM_ANDROID = 8;
export const PENDING_HEADROOM_IOS = 4;
export const MAX_AUTO_RECUR_OCCURRENCES = 2;
export const MAX_CUSTOM_LEAD_DAYS = 90;
export const MAX_SYNC_RETRIES = 3;
export const MAX_HANDLED_RESPONSE_IDS = 100;
export const MAX_ELAPSED_STAGE_KEYS = 400;
export const TEST_REMINDER_DELAY_SECONDS = 5;
export const BUDGET_THRESHOLDS = [80, 100] as const;

export const REMINDER_TIME_PRESETS = [
  { value: '07:00', label: '7:00 AM' },
  { value: '08:00', label: '8:00 AM' },
  { value: '09:00', label: '9:00 AM' },
  { value: '10:00', label: '10:00 AM' },
  { value: '12:00', label: '12:00 PM' },
  { value: '18:00', label: '6:00 PM' },
  { value: '20:00', label: '8:00 PM' },
] as const;

export const PRIVATE_COPY_TITLE = 'SubDebt reminder';
export const PRIVATE_COPY_BODY = 'Open SubDebt to review an upcoming payment.';
export const PRIVATE_BUDGET_TITLE = 'SubDebt budget update';
export const PRIVATE_BUDGET_BODY = 'Open SubDebt to review your monthly budget.';
export const TEST_NOTIFICATION_TITLE = 'SubDebt test reminder';
export const TEST_NOTIFICATION_BODY = 'Reminders are working on this device.';
