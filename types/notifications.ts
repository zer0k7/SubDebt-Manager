export type NotificationChannelId =
  | 'default'
  | 'subdebt_debts'
  | 'subdebt_subscriptions'
  | 'subdebt_spending'
  | 'subdebt_bills'
  | 'subdebt_credits';

export type ReminderCategory =
  | 'bills_recharges'
  | 'subscriptions_trials'
  | 'debts'
  | 'credits'
  | 'budget';

export type SubscriptionKind = 'subscription' | 'bill' | 'recharge';

export type ReminderSourceKind =
  | 'bill'
  | 'recharge'
  | 'subscription'
  | 'trial'
  | 'debt'
  | 'credit'
  | 'budget'
  | 'test';

export type ReminderMode = 'off' | 'same_day' | 'advance' | 'both' | 'custom';

export type ReminderRouteTarget =
  | { type: 'item'; kind: 'subscription' | 'bill' | 'recharge' | 'trial'; id: string }
  | { type: 'item'; kind: 'debt'; id: string }
  | { type: 'item'; kind: 'credit'; id: string }
  | { type: 'group'; channelId: NotificationChannelId; category: ReminderCategory; fireDateKey: string; itemCount: number }
  | { type: 'budget'; monthKey: string; category?: string }
  | { type: 'settings' };

export interface NotificationCategoryPreferences {
  billsRecharges: boolean;
  subscriptionsTrials: boolean;
  debts: boolean;
  credits: boolean;
  monthlyBudget: boolean;
  categoryBudgets: boolean;
}

export interface NotificationPreferences {
  schemaVersion: 2;
  masterEnabled: boolean;
  categories: NotificationCategoryPreferences;
  reminderTime: string;
  defaultLeadDays: number[];
  privatePreview: boolean;
  updatedAt: string;
}

export interface PortableNotificationPreferences {
  masterEnabled?: boolean;
  billsRecharges?: boolean;
  subscriptionsTrials?: boolean;
  debts?: boolean;
  credits?: boolean;
  monthlyBudget?: boolean;
  categoryBudgets?: boolean;
  reminderTime?: string;
  defaultLeadDays?: number[];
  privatePreview?: boolean;
}

export interface LocalCalendarDate {
  year: number;
  month: number;
  day: number;
}

export interface ResolvedReminderTime {
  fireAtMs: number;
  localDateKey: string;
  localTimeLabel: string;
  adjustedFromPreferred: boolean;
  adjustmentReason?: 'cutoff_earlier' | 'dst_gap' | 'dst_fold';
}

export interface SubscriptionRecordLike {
  id: string;
  name: string;
  kind?: SubscriptionKind;
  amount: number;
  currency: string;
  billingCycle: 'monthly' | 'yearly' | 'weekly' | 'custom';
  customCycleDays?: number;
  startDate: string;
  expiryDate: string;
  anchorDay?: number;
  isOneOff?: boolean;
  isCompleted?: boolean;
  isActive: boolean;
  isTrial?: boolean;
  trialEndDate?: string;
  trialAutoCharge?: boolean;
  cutoffTime?: string;
  isShared?: boolean;
  myShareAmount?: number;
  reminderDaysBefore?: number[];
  reminderEnabled?: boolean;
  autoRenew?: boolean;
  status?: 'active' | 'paused' | 'trial' | 'expired';
  notificationId?: string;
}

export interface DebtRecordLike {
  id: string;
  personName: string;
  amount: number;
  currency: string;
  takenDate?: string;
  dueDate?: string;
  isPaid: boolean;
  payments?: Array<{ amount: number }>;
  reminderDaysBefore?: number[];
  reminderEnabled?: boolean;
  notificationId?: string;
}

export interface CreditRecordLike {
  id: string;
  personName: string;
  amount: number;
  currency: string;
  lentDate?: string;
  expectedReturnDate?: string;
  isReturned: boolean;
  payments?: Array<{ amount: number }>;
  reminderDaysBefore?: number[];
  reminderEnabled?: boolean;
  notificationId?: string;
}

export interface SpendingRecordLike {
  id: string;
  title?: string;
  amount: number;
  currency: string;
  category: string;
  spentAt: string;
  entryType?: string;
  isTransfer?: boolean;
}

export interface BudgetConfigLike {
  amount: number;
  categoryLimits?: Record<string, number>;
}

export interface NotificationSnapshot {
  revision: number;
  hydrated: boolean;
  preferences: NotificationPreferences;
  subscriptions: SubscriptionRecordLike[];
  debts: DebtRecordLike[];
  credits: CreditRecordLike[];
  budget: BudgetConfigLike | null;
  currencyCode: string;
  locale: string;
  numberFormat: 'standard' | 'european' | 'space';
  dateFormat: 'DD/MM/YYYY' | 'MM/DD/YYYY' | 'YYYY-MM-DD';
  timeZone: string;
  elapsedStageKeys: string[];
  dataLoadError?: string;
}

export interface ReminderOccurrence {
  logicalId: string;
  stageKey: string;
  sourceKind: ReminderSourceKind;
  category: ReminderCategory;
  channelId: NotificationChannelId;
  itemId: string;
  occurrenceDateKey: string;
  stageDaysBefore: number;
  fireAtMs: number;
  localDateKey: string;
  localTimeLabel: string;
  adjustedFromPreferred: boolean;
  adjustmentReason?: 'cutoff_earlier' | 'dst_gap' | 'dst_fold';
  title: string;
  body: string;
  privateTitle: string;
  privateBody: string;
  route: ReminderRouteTarget;
  priority: number;
  displayLabel: string;
  sourceLabel: string;
}

export interface PlannedNotificationRequest {
  identifier: string;
  isGroup: boolean;
  groupKey: string;
  channelId: NotificationChannelId;
  category: ReminderCategory;
  fireAtMs: number;
  localDateKey: string;
  localTimeLabel: string;
  title: string;
  body: string;
  fingerprint: string;
  data: {
    ns: string;
    v: number;
    kind: ReminderSourceKind | 'group';
    category: ReminderCategory;
    channelId: NotificationChannelId;
    routeType: 'item' | 'group' | 'budget' | 'settings';
    routeKind?: string;
    refId?: string;
    monthKey?: string;
    catKey?: string;
    fireDateKey?: string;
    count: number;
  };
  memberLogicalIds: string[];
  memberItemIds: string[];
  displayLabel: string;
  sourceLabel: string;
  adjustedFromPreferred: boolean;
  adjustmentReason?: 'cutoff_earlier' | 'dst_gap' | 'dst_fold';
}

export interface DeferredReminder {
  logicalId: string;
  itemId: string;
  sourceKind: ReminderSourceKind;
  category: ReminderCategory;
  fireAtMs: number;
  localDateKey: string;
  localTimeLabel: string;
  displayLabel: string;
  reason: 'quota_exhausted';
}

export interface PlannerOutput {
  requests: PlannedNotificationRequest[];
  occurrences: ReminderOccurrence[];
  deferred: DeferredReminder[];
  earliestDeferredAtMs: number | null;
  availableCapacity: number;
  usedCapacity: number;
}

export interface ItemReminderPreview {
  status: 'scheduled' | 'off' | 'category_off' | 'master_off' | 'no_date' | 'paused' | 'completed' | 'past_time' | 'expired';
  statusMessage: string;
  nextOccurrences: Array<{
    stageDaysBefore: number;
    fireAtMs: number;
    localDateKey: string;
    localTimeLabel: string;
    adjustedFromPreferred: boolean;
    adjustmentReason?: 'cutoff_earlier' | 'dst_gap' | 'dst_fold';
  }>;
}

export interface RegistryEntry {
  identifier: string;
  fingerprint: string;
  fireAtMs: number;
  channelId: NotificationChannelId;
  category: ReminderCategory;
  isGroup: boolean;
  memberLogicalIds: string[];
  memberItemIds: string[];
  displayLabel: string;
  sourceLabel: string;
  previewTitle?: string;
  previewBody?: string;
  localDateKey: string;
  localTimeLabel: string;
  adjustedFromPreferred: boolean;
  updatedAt: string;
}

export interface NotificationRegistry {
  schemaVersion: 2;
  entries: Record<string, RegistryEntry>;
}

export interface PendingOSNotification {
  identifier: string;
  title?: string | null;
  body?: string | null;
  channelId?: string | null;
  triggerType?: string | null;
  fireAtMs?: number | null;
  data?: Record<string, unknown> | null;
}

export interface PresentedOSNotification {
  identifier: string;
  channelId?: string | null;
  data?: Record<string, unknown> | null;
}

export type PermissionState = 'granted' | 'denied' | 'undetermined' | 'provisional' | 'limited' | 'unavailable';

export interface NotificationChannelState {
  id: NotificationChannelId;
  name: string;
  blocked: boolean;
  importance: number;
}

export interface OSNotificationCapabilities {
  platform: 'android' | 'ios' | 'web';
  permission: PermissionState;
  canAskAgain: boolean;
  channels: NotificationChannelState[];
  maxPendingRequests: number;
}

export interface NotificationSyncStatus {
  lastSyncedAt: string | null;
  lastAttemptAt: string | null;
  pendingCount: number;
  deferredCount: number;
  earliestDeferredAtMs: number | null;
  nextFireAtMs: number | null;
  nextLabel: string | null;
  lastError: string | null;
  unsynced: boolean;
  retryCount: number;
  pendingCleanupIds: string[];
  revision: number;
}

export interface NotificationSyncResult {
  success: boolean;
  skipped: boolean;
  superseded: boolean;
  added: number;
  replaced: number;
  retained: number;
  cancelled: number;
  deferred: number;
  errors: string[];
  status: NotificationSyncStatus;
}

export interface NotificationDiagnostics {
  masterEnabled: boolean;
  permission: PermissionState;
  canAskAgain: boolean;
  channels: NotificationChannelState[];
  platform: 'android' | 'ios' | 'web';
  status: NotificationSyncStatus;
  upcoming: Array<{
    identifier: string;
    displayLabel: string;
    sourceLabel: string;
    previewTitle?: string;
    previewBody?: string;
    category: ReminderCategory;
    channelId: NotificationChannelId;
    fireAtMs: number;
    localDateKey: string;
    localTimeLabel: string;
    isGroup: boolean;
    itemCount: number;
    itemId?: string;
    itemKind?: string;
    adjustedFromPreferred: boolean;
  }>;
  deferred: DeferredReminder[];
  testReminderScheduledAtMs: number | null;
  legacyCleanupNote: string | null;
}

export interface BudgetAlertState {
  schemaVersion: 2;
  records: Record<string, { thresholds: number[]; updatedAt: string }>;
}

export interface BudgetEvaluationResult {
  dispatched: boolean;
  suppressed: boolean;
  reason?: string;
  eventId?: string;
  crossedGlobal?: number;
  crossedCategories?: Array<{ category: string; threshold: number }>;
  title?: string;
  body?: string;
}

export interface MigrationState {
  schemaVersion: 2;
  legacyInventoryDone: boolean;
  legacyAlarmsCleaned: boolean;
  preferencesMigrated: boolean;
  budgetBaselineMigrated: boolean;
  completedAt: string | null;
  unobservableLegacyNote: string | null;
}

export interface NotificationAdapter {
  getPlatform(): 'android' | 'ios' | 'web';
  ensureChannels(): Promise<NotificationChannelState[]>;
  getCapabilities(): Promise<OSNotificationCapabilities>;
  requestPermission(): Promise<PermissionState>;
  getAllScheduled(): Promise<PendingOSNotification[]>;
  schedule(request: {
    identifier: string;
    title: string;
    body: string;
    channelId: NotificationChannelId;
    fireAtMs: number;
    data: Record<string, unknown>;
    sound: boolean;
    priority: 'default' | 'high';
  }): Promise<string>;
  cancel(identifier: string): Promise<void>;
  getPresented(): Promise<PresentedOSNotification[]>;
  dismiss(identifier: string): Promise<void>;
  presentImmediate(request: {
    identifier: string;
    title: string;
    body: string;
    channelId: NotificationChannelId;
    data: Record<string, unknown>;
    sound: boolean;
    priority: 'default' | 'high';
  }): Promise<string>;
  getNowMs(): number;
  getTimeZone(): string;
  getLocale(): string;
}

export interface NotificationStorageAdapter {
  getString(key: string): Promise<string | null>;
  set(key: string, value: string): Promise<void>;
  delete(key: string): Promise<void>;
}

export interface BudgetEvaluationInput {
  entriesBefore: SpendingRecordLike[];
  entriesAfter: SpendingRecordLike[];
  budget: BudgetConfigLike | null;
  currencyCode: string;
  convertAmount?: (amount: number, fromCurrency: string) => number;
  nowMs?: number;
  timeZone?: string;
  locale?: string;
  numberFormat?: 'standard' | 'european' | 'space';
  reason: 'add' | 'edit' | 'import';
}
