export type WalletCategory =
  | 'debit_card'
  | 'credit_card'
  | 'prepaid_forex'
  | 'id_doc'
  | 'membership'
  | 'custom';

export type CardNetwork =
  | 'visa'
  | 'mastercard'
  | 'rupay'
  | 'amex'
  | 'discover'
  | 'diners'
  | 'unionpay'
  | 'other';

export interface WalletCustomField {
  id: string;
  label: string;
  value: string;
  sensitive?: boolean;
}

export interface WalletItem {
  id: string;
  category: WalletCategory;
  label: string;
  issuerName: string;
  holderName?: string;
  network?: CardNetwork;
  cardNumber?: string;
  expiryDate?: string;
  cvv?: string;
  atmPin?: string;
  secondarySecretLabel?: string;
  secondarySecret?: string;
  creditLimit?: string;
  statementDay?: string;
  frontImageUri?: string;
  backImageUri?: string;
  customFields?: WalletCustomField[];
  notes?: string;
  cardThemeColor?: string;
  createdAt: string;
  updatedAt: string;
}

export interface WalletCategoryMeta {
  id: WalletCategory;
  label: string;
  shortLabel: string;
  icon: string;
  accent: string;
  isPaymentCard: boolean;
  numberLabel: string;
  numberPlaceholder: string;
  issuerLabel: string;
  issuerPlaceholder: string;
}

export const WALLET_CATEGORIES: WalletCategoryMeta[] = [
  {
    id: 'debit_card',
    label: 'Debit Card',
    shortLabel: 'Debit',
    icon: 'card-outline',
    accent: '#0EA5E9',
    isPaymentCard: true,
    numberLabel: 'Card Number',
    numberPlaceholder: '16-digit card number',
    issuerLabel: 'Bank Name',
    issuerPlaceholder: 'e.g. HDFC Bank, SBI, ICICI',
  },
  {
    id: 'credit_card',
    label: 'Credit Card',
    shortLabel: 'Credit',
    icon: 'diamond-outline',
    accent: '#8B5CF6',
    isPaymentCard: true,
    numberLabel: 'Card Number',
    numberPlaceholder: '15 or 16-digit card number',
    issuerLabel: 'Bank / Card Issuer',
    issuerPlaceholder: 'e.g. Axis Bank, Amex, HDFC',
  },
  {
    id: 'prepaid_forex',
    label: 'Forex / Transit',
    shortLabel: 'Prepaid',
    icon: 'globe-outline',
    accent: '#14B8A6',
    isPaymentCard: true,
    numberLabel: 'Card / Pass Number',
    numberPlaceholder: 'Card or transit pass number',
    issuerLabel: 'Provider / Network',
    issuerPlaceholder: 'e.g. Niyo Global, DMRC Metro',
  },
  {
    id: 'id_doc',
    label: 'ID & Document',
    shortLabel: 'IDs',
    icon: 'id-card-outline',
    accent: '#F59E0B',
    isPaymentCard: false,
    numberLabel: 'Document / ID Number',
    numberPlaceholder: 'ID or document number',
    issuerLabel: 'Issuing Authority',
    issuerPlaceholder: 'e.g. Govt of India, UIDAI, RTO',
  },
  {
    id: 'membership',
    label: 'Pass & Membership',
    shortLabel: 'Passes',
    icon: 'ribbon-outline',
    accent: '#10B981',
    isPaymentCard: false,
    numberLabel: 'Membership ID',
    numberPlaceholder: 'Member or policy number',
    issuerLabel: 'Organization',
    issuerPlaceholder: 'e.g. LoungeKey, Insurance, Club',
  },
  {
    id: 'custom',
    label: 'Custom Vault',
    shortLabel: 'Custom',
    icon: 'folder-open-outline',
    accent: '#EC4899',
    isPaymentCard: false,
    numberLabel: 'Reference / Account ID',
    numberPlaceholder: 'Customer ID, Folio, or Key',
    issuerLabel: 'Provider / Label',
    issuerPlaceholder: 'e.g. Locker, Demat, NetBanking',
  },
];

export const WALLET_CARD_THEMES: { id: string; name: string; primary: string; secondary: string }[] = [
  { id: 'auto', name: 'Bank Match', primary: '#1E293B', secondary: '#090D16' },
  { id: 'obsidian', name: 'Obsidian', primary: '#1E293B', secondary: '#090D16' },
  { id: 'pearl', name: 'Pearl White', primary: '#E2E8F0', secondary: '#CBD5E1' },
  { id: 'ocean', name: 'Sapphire', primary: '#0369A1', secondary: '#0C4A6E' },
  { id: 'emerald', name: 'Emerald', primary: '#0F766E', secondary: '#064E3B' },
  { id: 'royal', name: 'Royal', primary: '#6D28D9', secondary: '#3B0764' },
  { id: 'crimson', name: 'Crimson', primary: '#BE123C', secondary: '#4C0519' },
  { id: 'amber', name: 'Gold', primary: '#B45309', secondary: '#451A03' },
  { id: 'indigo', name: 'Midnight', primary: '#3730A3', secondary: '#1E1B4B' },
  { id: 'graphite', name: 'Graphite', primary: '#374151', secondary: '#111827' },
];

export const ID_DOCUMENT_PRESETS: { label: string; issuerName: string; numberLabel: string }[] = [
  { label: 'Aadhaar Card', issuerName: 'UIDAI', numberLabel: 'Aadhaar Number' },
  { label: 'PAN Card', issuerName: 'Income Tax Dept', numberLabel: 'PAN Number' },
  { label: 'Passport', issuerName: 'Ministry of External Affairs', numberLabel: 'Passport Number' },
  { label: 'Driving License', issuerName: 'RTO / Parivahan', numberLabel: 'DL Number' },
  { label: 'Voter ID (EPIC)', issuerName: 'Election Commission', numberLabel: 'EPIC Number' },
  { label: 'Vehicle RC', issuerName: 'Transport Dept', numberLabel: 'Registration No.' },
];

export const CARD_NETWORK_LABELS: Record<CardNetwork, string> = {
  visa: 'VISA',
  mastercard: 'Mastercard',
  rupay: 'RuPay',
  amex: 'AMEX',
  discover: 'Discover',
  diners: 'Diners',
  unionpay: 'UnionPay',
  other: 'CARD',
};

export const getWalletCategoryMeta = (category: WalletCategory): WalletCategoryMeta => {
  return WALLET_CATEGORIES.find((c) => c.id === category) || WALLET_CATEGORIES[0];
};
