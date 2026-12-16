import { SpendingEntry } from '../../hooks/useDailySpending';
import { BankAccount, AccountTransaction } from '../../hooks/useAccounts';

export type ReportSectionKey = 'spending' | 'banking' | 'debtsCredits' | 'subscriptions';
export type PDFTheme = 'light' | 'dark' | 'emerald';

export interface PDFSubscriptionItem {
  name: string;
  amount: number;
  currency: string;
  billingCycle: string;
  nextRenewalDate?: string;
  isActive: boolean;
}

export interface PDFDebtItem {
  personName: string;
  amount: number;
  currency: string;
  dueDate?: string;
  isPaid: boolean;
  paidAmount: number;
  remainingAmount: number;
  purpose?: string;
}

export interface PDFCreditItem {
  personName: string;
  amount: number;
  currency: string;
  expectedReturnDate?: string;
  isReturned: boolean;
  returnedAmount: number;
  remainingAmount: number;
  purpose?: string;
}

export interface PDFExportData {
  sections: ReportSectionKey[];
  timeRangeLabel: string;
  currencyCode: string;
  pdfTheme: PDFTheme;
  spending: {
    entries: SpendingEntry[];
    totalAmount: number;
    dailyAvg: number;
    categoryTotals: { category: string; total: number }[];
    highestDay: { date: string; total: number };
  };
  banking: {
    accounts: BankAccount[];
    transactions: AccountTransaction[];
    totalLiquidBalance: number;
    totalDeposits: number;
    totalWithdrawals: number;
  };
  debtsCredits: {
    debts: PDFDebtItem[];
    credits: PDFCreditItem[];
    totalOpenDebts: number;
    totalOpenCredits: number;
  };
  subscriptions: {
    items: PDFSubscriptionItem[];
    activeCount: number;
    monthlyRunRate: number;
    yearlyRunRate: number;
  };
}

export interface PDFExportResult {
  success: boolean;
  filePath: string;
  fileName: string;
}
