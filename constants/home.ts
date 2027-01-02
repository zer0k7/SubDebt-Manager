import { Ionicons } from '@expo/vector-icons';

export type HomeToolId =
  | 'cloud-backup'
  | 'snapshot'
  | 'fin-calendar'
  | 'emi-calc'
  | 'sub-forecast'
  | 'import-csv'
  | 'health-audit'
  | 'reminder-gen'
  | 'debt-payoff'
  | 'currency-converter'
  | 'export-statement'
  | 'security-vault';

export interface HomeToolItem {
  id: HomeToolId;
  title: string;
  subtitle: string;
  icon: keyof typeof Ionicons.glyphMap;
  route: string;
}

export type HomeQuickActionId = 'spend' | 'income' | 'ledger' | 'sub' | 'receipts';

export interface HomeQuickActionItem {
  id: HomeQuickActionId;
  label: string;
  icon: keyof typeof Ionicons.glyphMap;
  isPrimary?: boolean;
}

export const HOME_QUICK_ACTIONS: readonly HomeQuickActionItem[] = [
  { id: 'spend', label: 'Spend', icon: 'bag-add-outline', isPrimary: true },
  { id: 'income', label: 'Income', icon: 'add-circle-outline' },
  { id: 'ledger', label: 'Ledger', icon: 'people-outline' },
  { id: 'sub', label: 'Sub', icon: 'repeat-outline' },
  { id: 'receipts', label: 'Receipts', icon: 'receipt-outline' },
];

export const HOME_UTILITY_TOOLS: readonly HomeToolItem[] = [
  {
    id: 'cloud-backup',
    title: 'Cloud Sync',
    subtitle: 'Drive & WebDAV',
    icon: 'cloud-done-outline',
    route: '/modals/cloud-backup',
  },
  {
    id: 'snapshot',
    title: 'Snapshot',
    subtitle: 'Share stats',
    icon: 'images-outline',
    route: '/modals/financial-snapshot',
  },
  {
    id: 'fin-calendar',
    title: 'Calendar',
    subtitle: 'Event matrix',
    icon: 'calendar-number-outline',
    route: '/modals/tool-financial-calendar',
  },
  {
    id: 'emi-calc',
    title: 'EMI Calc',
    subtitle: 'Loan plans',
    icon: 'calculator-outline',
    route: '/modals/tool-emi-calculator',
  },
  {
    id: 'sub-forecast',
    title: 'Sub Forecast',
    subtitle: '12-mo outflow',
    icon: 'calendar-outline',
    route: '/modals/tool-subscription-forecast',
  },
  {
    id: 'import-csv',
    title: 'CSV Import',
    subtitle: 'Excel & Sheets',
    icon: 'cloud-upload-outline',
    route: '/modals/import-csv',
  },
  {
    id: 'health-audit',
    title: 'Health Audit',
    subtitle: 'Score & tips',
    icon: 'pulse-outline',
    route: '/modals/tool-health-audit',
  },
  {
    id: 'reminder-gen',
    title: 'Reminders',
    subtitle: 'WhatsApp / SMS',
    icon: 'paper-plane-outline',
    route: '/modals/tool-reminder-generator',
  },
  {
    id: 'debt-payoff',
    title: 'Payoff Plan',
    subtitle: 'Snowball',
    icon: 'trending-up-outline',
    route: '/modals/tool-debt-payoff',
  },
  {
    id: 'currency-converter',
    title: 'FX Convert',
    subtitle: 'Offline rates',
    icon: 'swap-horizontal-outline',
    route: '/modals/tool-currency-converter',
  },
  {
    id: 'export-statement',
    title: 'PDF Export',
    subtitle: 'Statements',
    icon: 'document-text-outline',
    route: '/modals/export-pdf',
  },
  {
    id: 'security-vault',
    title: 'Data Vault',
    subtitle: 'Backup & lock',
    icon: 'shield-checkmark-outline',
    route: '/modals/tool-data-vault',
  },
];

export const HOME_LAYOUT_BREAKPOINTS = {
  compactPhoneMax: 379,
  phoneLandscapeMin: 560,
  tabletPortraitMin: 700,
  tabletLandscapeMin: 860,
  tabletWideMax: 1200,
  tabletPortraitMax: 880,
  phoneLandscapeMax: 780,
} as const;
