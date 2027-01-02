import {
  LocalCalendarDate,
  NotificationCategoryPreferences,
  ReminderCategory,
  ReminderOccurrence,
  ReminderSourceKind,
} from '../types/notifications';
import {
  PRIVATE_BUDGET_BODY,
  PRIVATE_BUDGET_TITLE,
  PRIVATE_COPY_BODY,
  PRIVATE_COPY_TITLE,
} from '../constants/notifications';
import { getCurrencyByCode } from '../constants/currencies';
import { formatMonthName, formatShortLocalDate } from './notificationDate';

export function formatMoneyForNotification(
  amount: number,
  currencyCode: string,
  numberFormat: 'standard' | 'european' | 'space' = 'standard'
): string {
  try {
    const currency = getCurrencyByCode(currencyCode);
    let locale = currency.locale;
    if (numberFormat === 'european') locale = 'de-DE';
    else if (numberFormat === 'space') locale = 'fr-FR';
    const rounded = Math.round(amount * 100) / 100;
    const formatted = rounded.toLocaleString(locale, {
      minimumFractionDigits: 0,
      maximumFractionDigits: 2,
    });
    return `${currency.symbol}${formatted}`;
  } catch {
    return `${currencyCode} ${Math.round(amount * 100) / 100}`;
  }
}

export function buildItemDetailedCopy(params: {
  kind: ReminderSourceKind;
  name: string;
  amount?: number;
  currency?: string;
  isShared?: boolean;
  myShareAmount?: number;
  trialAutoCharge?: boolean;
  occurrenceDate: LocalCalendarDate;
  locale: string;
  numberFormat: 'standard' | 'european' | 'space';
}): { title: string; body: string } {
  const dateText = formatShortLocalDate(params.occurrenceDate, params.locale);
  const safeName = params.name.trim();
  const hasAmount = typeof params.amount === 'number' && Number.isFinite(params.amount) && params.amount > 0;
  const effectiveAmount =
    params.isShared && typeof params.myShareAmount === 'number' && params.myShareAmount > 0
      ? params.myShareAmount
      : params.amount;
  const amountText =
    hasAmount && params.currency && typeof effectiveAmount === 'number' && effectiveAmount > 0
      ? formatMoneyForNotification(effectiveAmount, params.currency, params.numberFormat)
      : '';

  if (params.kind === 'bill') {
    return {
      title: safeName ? `${safeName} due ${dateText}` : `Bill due ${dateText}`,
      body: amountText
        ? `${amountText} due. Open the bill to review it.`
        : 'Open the bill to review it.',
    };
  }

  if (params.kind === 'recharge') {
    return {
      title: safeName ? `${safeName} expires ${dateText}` : `Plan expires ${dateText}`,
      body: safeName
        ? `Recharge your ${safeName} plan to keep service active.`
        : 'Recharge your plan to keep service active.',
    };
  }

  if (params.kind === 'trial') {
    return {
      title: safeName ? `${safeName} trial ends ${dateText}` : `Trial ends ${dateText}`,
      body: params.trialAutoCharge
        ? amountText
          ? `Review your plan before it renews for ${amountText}.`
          : 'Review your plan before the trial renews.'
        : 'Review your plan before the trial ends.',
    };
  }

  if (params.kind === 'subscription') {
    if (params.isShared && amountText) {
      return {
        title: safeName ? `${safeName} renews ${dateText}` : `Subscription renews ${dateText}`,
        body: `Your share is ${amountText}.`,
      };
    }
    return {
      title: safeName ? `${safeName} renews ${dateText}` : `Subscription renews ${dateText}`,
      body: amountText ? `${amountText} due on renewal.` : 'Open SubDebt to review this renewal.',
    };
  }

  if (params.kind === 'debt') {
    return {
      title: `Payment due ${dateText}`,
      body:
        safeName && amountText
          ? `You owe ${safeName} ${amountText}.`
          : safeName
          ? `Payment to ${safeName} is due.`
          : 'Open SubDebt to review a payment due.',
    };
  }

  if (params.kind === 'credit') {
    return {
      title: `Repayment expected ${dateText}`,
      body:
        safeName && amountText
          ? `${safeName} owes you ${amountText}.`
          : safeName
          ? `Repayment from ${safeName} is expected.`
          : 'Open SubDebt to review an expected repayment.',
    };
  }

  return {
    title: PRIVATE_COPY_TITLE,
    body: PRIVATE_COPY_BODY,
  };
}

export function buildGroupCopy(
  occurrences: ReminderOccurrence[],
  category: ReminderCategory,
  privatePreview: boolean
): { title: string; body: string } {
  const count = occurrences.length;

  if (privatePreview) {
    return {
      title: `${count} SubDebt reminders`,
      body: 'Open SubDebt to review upcoming payments.',
    };
  }

  const uniqueNames = Array.from(
    new Set(
      occurrences
        .map((occ) => occ.displayLabel.trim())
        .filter((name) => Boolean(name))
    )
  );
  const nameSummary =
    uniqueNames.length > 2
      ? `${uniqueNames[0]}, ${uniqueNames[1]} +${uniqueNames.length - 2} more`
      : uniqueNames.join(' & ');

  if (category === 'bills_recharges') {
    return {
      title: `${count} bills & recharges due`,
      body: nameSummary || 'Open SubDebt to review due bills and expiring plans.',
    };
  }

  if (category === 'subscriptions_trials') {
    return {
      title: `${count} subscriptions renewing`,
      body: nameSummary || 'Open SubDebt to review upcoming renewals and trials.',
    };
  }

  if (category === 'debts') {
    return {
      title: `${count} payments due`,
      body: nameSummary || 'Open SubDebt to review amounts you owe.',
    };
  }

  if (category === 'credits') {
    return {
      title: `${count} repayments expected`,
      body: nameSummary || 'Open SubDebt to review amounts owed to you.',
    };
  }

  return {
    title: `${count} SubDebt reminders`,
    body: nameSummary || 'Open SubDebt to review upcoming payments.',
  };
}

export function buildBudgetCopy(params: {
  crossedGlobal?: number;
  crossedCategories?: Array<{ category: string; threshold: number }>;
  budgetAmount: number;
  currencyCode: string;
  monthYear: { year: number; month: number };
  locale: string;
  numberFormat: 'standard' | 'european' | 'space';
  privatePreview: boolean;
}): { title: string; body: string } {
  if (params.privatePreview) {
    return {
      title: PRIVATE_BUDGET_TITLE,
      body: PRIVATE_BUDGET_BODY,
    };
  }

  const monthName = formatMonthName(params.monthYear.year, params.monthYear.month, params.locale);
  const cats = params.crossedCategories || [];

  if (params.crossedGlobal && cats.length === 0) {
    const formattedBudget = formatMoneyForNotification(
      params.budgetAmount,
      params.currencyCode,
      params.numberFormat
    );
    if (params.crossedGlobal >= 100) {
      return {
        title: 'Monthly budget reached',
        body: `You've used your ${formattedBudget} budget for ${monthName}.`,
      };
    }
    return {
      title: 'Monthly budget at 80%',
      body: `You've reached 80% of your ${formattedBudget} budget for ${monthName}.`,
    };
  }

  if (!params.crossedGlobal && cats.length === 1) {
    const single = cats[0];
    return {
      title:
        single.threshold >= 100
          ? `${single.category} budget reached`
          : `${single.category} budget at 80%`,
      body:
        single.threshold >= 100
          ? `You've used your ${single.category} limit for ${monthName}.`
          : `You've reached 80% of your ${single.category} limit for ${monthName}.`,
    };
  }

  const parts: string[] = [];
  if (params.crossedGlobal) {
    parts.push(`Monthly (${params.crossedGlobal}%)`);
  }
  for (const cat of cats) {
    parts.push(`${cat.category} (${cat.threshold}%)`);
  }
  const summary = parts.slice(0, 3).join(', ');
  const extra = parts.length > 3 ? ` +${parts.length - 3} more` : '';
  return {
    title: 'Budget thresholds reached',
    body: `${summary}${extra} for ${monthName}.`,
  };
}

export function getPrivateItemCopy(): { title: string; body: string } {
  return {
    title: PRIVATE_COPY_TITLE,
    body: PRIVATE_COPY_BODY,
  };
}

export function isCategoryEnabled(
  categories: NotificationCategoryPreferences,
  category: ReminderCategory
): boolean {
  if (category === 'bills_recharges') return categories.billsRecharges;
  if (category === 'subscriptions_trials') return categories.subscriptionsTrials;
  if (category === 'debts') return categories.debts;
  if (category === 'credits') return categories.credits;
  return categories.monthlyBudget;
}
