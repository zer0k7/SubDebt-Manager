import { getCategoryColor } from '../../constants/categories';
import { formatCurrency } from '../dateHelpers';
import { PDFExportData } from './types';

const escapeHtml = (value: unknown): string =>
  String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');

const formatShortDateStr = (iso?: string): string => {
  if (!iso) return '—';
  const d = new Date(iso);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  });
};

interface KPICard {
  title: string;
  value: string;
  sub: string;
  tone?: 'default' | 'green' | 'debt' | 'accent';
}

export const renderSummaryKpis = (data: PDFExportData): string => {
  const { sections, currencyCode, spending, banking, debtsCredits, subscriptions } = data;
  const cards: KPICard[] = [];

  if (sections.includes('spending')) {
    cards.push({
      title: 'Total Spending',
      value: formatCurrency(spending.totalAmount, currencyCode),
      sub: `${spending.entries.length} logged items`,
    });
  }

  if (sections.includes('banking')) {
    cards.push({
      title: 'Liquid Bank Balance',
      value: formatCurrency(banking.totalLiquidBalance, currencyCode),
      sub: `${banking.accounts.length} active accounts`,
      tone: 'accent',
    });
  }

  if (sections.includes('debtsCredits')) {
    cards.push({
      title: 'Pending Debts',
      value: formatCurrency(debtsCredits.totalOpenDebts, currencyCode),
      sub: `${debtsCredits.debts.filter((d) => !d.isPaid).length} open liabilities`,
      tone: 'debt',
    });
    cards.push({
      title: 'Receivables (Lent)',
      value: formatCurrency(debtsCredits.totalOpenCredits, currencyCode),
      sub: `${debtsCredits.credits.filter((c) => !c.isReturned).length} pending returns`,
      tone: 'green',
    });
  }

  if (sections.includes('subscriptions') && cards.length < 4) {
    cards.push({
      title: 'Monthly Subscriptions',
      value: formatCurrency(subscriptions.monthlyRunRate, currencyCode),
      sub: `${subscriptions.activeCount} active plans`,
    });
  }

  if (sections.length === 1 && sections[0] === 'spending') {
    cards.push({
      title: 'Daily Average',
      value: formatCurrency(spending.dailyAvg, currencyCode),
      sub: 'Across active days',
    });
    cards.push({
      title: 'Categories',
      value: String(spending.categoryTotals.length),
      sub: 'Distinct expense groups',
    });
    cards.push({
      title: 'Peak Single Day',
      value: formatCurrency(spending.highestDay.total || 0, currencyCode),
      sub: spending.highestDay.date ? formatShortDateStr(spending.highestDay.date) : 'No peak day',
    });
  } else if (sections.length === 1 && sections[0] === 'banking') {
    cards.push({
      title: 'Total Deposits',
      value: formatCurrency(banking.totalDeposits, currencyCode),
      sub: 'Inflow in period',
      tone: 'green',
    });
    cards.push({
      title: 'Total Withdrawals',
      value: formatCurrency(banking.totalWithdrawals, currencyCode),
      sub: 'Outflow in period',
      tone: 'debt',
    });
    cards.push({
      title: 'Passbook Entries',
      value: String(banking.transactions.length),
      sub: 'Filtered transactions',
    });
  } else if (sections.length === 1 && sections[0] === 'debtsCredits') {
    const netPosition = debtsCredits.totalOpenCredits - debtsCredits.totalOpenDebts;
    cards.push({
      title: 'Net Credit Position',
      value: formatCurrency(netPosition, currencyCode),
      sub: netPosition >= 0 ? 'Net receivable' : 'Net payable',
      tone: netPosition >= 0 ? 'green' : 'debt',
    });
    cards.push({
      title: 'Total Entries',
      value: String(debtsCredits.debts.length + debtsCredits.credits.length),
      sub: 'Debts and lent records',
    });
  } else if (sections.length === 1 && sections[0] === 'subscriptions') {
    cards.push({
      title: 'Annual Run Rate',
      value: formatCurrency(subscriptions.yearlyRunRate, currencyCode),
      sub: 'Projected 12 month spend',
    });
    cards.push({
      title: 'Total Tracked',
      value: String(subscriptions.items.length),
      sub: `${subscriptions.items.filter((s) => !s.isActive).length} paused or inactive`,
    });
    cards.push({
      title: 'Average Plan Cost',
      value: formatCurrency(
        subscriptions.activeCount > 0
          ? subscriptions.monthlyRunRate / subscriptions.activeCount
          : 0,
        currencyCode
      ),
      sub: 'Per active plan monthly',
    });
  }

  const visibleCards = cards.slice(0, 4);
  if (visibleCards.length === 0) return '';

  const colorStyle = (tone?: KPICard['tone']): string => {
    if (tone === 'green') return 'color: var(--accent-green);';
    if (tone === 'debt') return 'color: var(--accent-debt);';
    if (tone === 'accent') return 'color: var(--accent-primary);';
    return '';
  };

  return `
    <div class="stats-grid" style="grid-template-columns: repeat(${visibleCards.length}, minmax(0, 1fr));">
      ${visibleCards
        .map(
          (card) => `
        <div class="stat-card">
          <div class="stat-title">${escapeHtml(card.title)}</div>
          <div class="stat-value" style="${colorStyle(card.tone)}">${escapeHtml(card.value)}</div>
          <div class="stat-sub">${escapeHtml(card.sub)}</div>
        </div>
      `
        )
        .join('')}
    </div>
  `;
};

export const renderSpendingSection = (data: PDFExportData): string => {
  const { spending, currencyCode } = data;
  const maxCategoryTotal = spending.categoryTotals.length > 0 ? spending.categoryTotals[0].total : 1;

  const categoryRowsHTML = spending.categoryTotals
    .map((cat) => {
      const percentage =
        spending.totalAmount > 0 ? Math.round((cat.total / spending.totalAmount) * 100) : 0;
      const barWidth = Math.max(4, Math.min(100, Math.round((cat.total / maxCategoryTotal) * 100)));
      const color = getCategoryColor(cat.category);

      return `
        <div class="category-row">
          <div class="category-info">
            <div class="category-name-wrap">
              <span class="category-dot" style="background-color: ${color};"></span>
              <span class="category-name">${escapeHtml(cat.category)}</span>
            </div>
            <div class="category-value-wrap">
              <span class="category-amount">${escapeHtml(formatCurrency(cat.total, currencyCode))}</span>
              <span class="category-percent">${percentage}%</span>
            </div>
          </div>
          <div class="progress-bar-bg">
            <div class="progress-bar-fill" style="width: ${barWidth}%; background-color: ${color};"></div>
          </div>
        </div>
      `;
    })
    .join('');

  const entryRowsHTML = spending.entries
    .map((entry) => {
      const catColor = getCategoryColor(entry.category);
      return `
        <tr>
          <td><div class="entry-date">${escapeHtml(formatShortDateStr(entry.spentAt))}</div></td>
          <td>
            <div class="entry-title">${escapeHtml(entry.title)}</div>
            ${entry.notes ? `<div class="entry-notes">${escapeHtml(entry.notes)}</div>` : ''}
          </td>
          <td>
            <span class="pill-badge">
              <span class="category-dot" style="background-color: ${catColor};"></span>
              ${escapeHtml(entry.category)}
            </span>
          </td>
          <td class="text-right font-semibold">
            ${escapeHtml(formatCurrency(entry.amount, entry.currency || currencyCode))}
          </td>
        </tr>
      `;
    })
    .join('');

  return `
    <section class="report-section">
      <div class="section-banner">
        <div class="section-banner-title">Spending & Expenses</div>
        <span class="section-banner-tag">${spending.entries.length} entries</span>
      </div>

      <div class="insights-row">
        <div class="insight-box">
          <div class="insight-title">Top Category</div>
          <div class="insight-body">
            ${
              spending.categoryTotals.length > 0
                ? `<strong>${escapeHtml(spending.categoryTotals[0].category)}</strong> accounts for <strong>${escapeHtml(
                    formatCurrency(spending.categoryTotals[0].total, currencyCode)
                  )}</strong> (${Math.round(
                    (spending.categoryTotals[0].total / (spending.totalAmount || 1)) * 100
                  )}% of outflow).`
                : 'No spending recorded in this range.'
            }
          </div>
        </div>
        <div class="insight-box">
          <div class="insight-title">Highest Spend Day</div>
          <div class="insight-body">
            ${
              spending.highestDay.date
                ? `Peak outflow on <strong>${escapeHtml(
                    formatShortDateStr(spending.highestDay.date)
                  )}</strong> totaling <strong>${escapeHtml(
                    formatCurrency(spending.highestDay.total, currencyCode)
                  )}</strong>.`
                : 'No single peak day identified.'
            }
          </div>
        </div>
        <div class="insight-box">
          <div class="insight-title">Average Transaction</div>
          <div class="insight-body">
            <strong>${escapeHtml(
              formatCurrency(
                spending.entries.length > 0 ? spending.totalAmount / spending.entries.length : 0,
                currencyCode
              )
            )}</strong> avg across ${spending.entries.length} entries.
          </div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-header">
          <div class="panel-title">Spending by Category</div>
          <span class="panel-count">${spending.categoryTotals.length} categories</span>
        </div>
        ${
          categoryRowsHTML
            ? `<div class="category-grid">${categoryRowsHTML}</div>`
            : '<p class="empty-msg">No spending records in this period.</p>'
        }
      </div>

      <div class="ledger-table-panel">
        <div class="panel-header">
          <div class="panel-title">Expense Ledger</div>
          <span class="panel-count">${spending.entries.length} entries</span>
        </div>
        <table class="ledger-table">
          <thead>
            <tr>
              <th style="width: 15%;">Date</th>
              <th style="width: 43%;">Description</th>
              <th style="width: 22%;">Category</th>
              <th style="width: 20%;" class="text-right">Amount</th>
            </tr>
          </thead>
          <tbody>
            ${
              entryRowsHTML ||
              '<tr><td colspan="4" class="empty-msg">No expenses recorded in this date range.</td></tr>'
            }
          </tbody>
        </table>
      </div>
    </section>
  `;
};

export const renderBankingSection = (data: PDFExportData): string => {
  const { banking } = data;
  const accountNameById = new Map(banking.accounts.map((acc) => [acc.id, acc]));

  const accountRowsHTML = banking.accounts
    .map((acc) => {
      const txCount = banking.transactions.filter(
        (tx) => tx.accountId === acc.id || tx.toAccountId === acc.id
      ).length;
      return `
        <tr>
          <td>
            <div class="entry-title">${escapeHtml(acc.name)}</div>
            ${
              acc.accountNumberMasked
                ? `<div class="entry-notes">${escapeHtml(acc.accountNumberMasked)}</div>`
                : ''
            }
          </td>
          <td><span class="pill-badge">${escapeHtml(acc.accountType.toUpperCase())}</span></td>
          <td><div class="entry-date">${txCount} entries</div></td>
          <td class="text-right font-semibold">
            ${escapeHtml(formatCurrency(acc.currentBalance, acc.currency))}
          </td>
        </tr>
      `;
    })
    .join('');

  const txRowsHTML = banking.transactions
    .map((tx) => {
      const sourceAccount = accountNameById.get(tx.accountId);
      const targetAccount = tx.toAccountId ? accountNameById.get(tx.toAccountId) : undefined;
      const currency = sourceAccount?.currency || data.currencyCode;

      const isDeposit = tx.type === 'deposit';
      const isTransfer = tx.type === 'transfer';
      const typeLabel = isDeposit ? 'DEPOSIT' : isTransfer ? 'TRANSFER' : 'WITHDRAWAL';
      const badgeClass = isDeposit ? 'badge-credit' : isTransfer ? 'badge-neutral' : 'badge-debit';
      const amountClass = isDeposit ? 'amount-credit' : isTransfer ? 'font-semibold' : 'amount-debit';
      const accountSummary = isTransfer && targetAccount
        ? `${sourceAccount?.name || 'Account'} -> ${targetAccount.name}`
        : sourceAccount?.name || 'Account';

      return `
        <tr>
          <td><div class="entry-date">${escapeHtml(formatShortDateStr(tx.date))}</div></td>
          <td>
            <div class="entry-title">${escapeHtml(tx.category)}</div>
            <div class="entry-notes">${escapeHtml(accountSummary)}${
        tx.reasonNotes ? ` · ${escapeHtml(tx.reasonNotes)}` : ''
      }</div>
          </td>
          <td><span class="${badgeClass}">${typeLabel}</span></td>
          <td class="text-right ${amountClass}">
            ${escapeHtml(formatCurrency(tx.amount, currency))}
          </td>
          <td class="text-right font-semibold">
            ${escapeHtml(formatCurrency(tx.balanceAfter, currency))}
          </td>
        </tr>
      `;
    })
    .join('');

  return `
    <section class="report-section">
      <div class="section-banner">
        <div class="section-banner-title">Banking & Passbook</div>
        <span class="section-banner-tag">${banking.accounts.length} accounts · ${banking.transactions.length} entries</span>
      </div>

      <div class="ledger-table-panel">
        <div class="panel-header">
          <div class="panel-title">Bank & Reserve Accounts</div>
          <span class="panel-count">${banking.accounts.length} accounts</span>
        </div>
        <table class="ledger-table">
          <thead>
            <tr>
              <th style="width: 42%;">Account</th>
              <th style="width: 18%;">Type</th>
              <th style="width: 18%;">Period Activity</th>
              <th style="width: 22%;" class="text-right">Current Balance</th>
            </tr>
          </thead>
          <tbody>
            ${
              accountRowsHTML ||
              '<tr><td colspan="4" class="empty-msg">No active bank or reserve accounts found.</td></tr>'
            }
          </tbody>
        </table>
      </div>

      <div class="ledger-table-panel">
        <div class="panel-header">
          <div class="panel-title">Passbook Transactions</div>
          <span class="panel-count">${banking.transactions.length} transactions</span>
        </div>
        <table class="ledger-table">
          <thead>
            <tr>
              <th style="width: 14%;">Date</th>
              <th style="width: 36%;">Details & Account</th>
              <th style="width: 16%;">Type</th>
              <th style="width: 17%;" class="text-right">Amount</th>
              <th style="width: 17%;" class="text-right">Balance</th>
            </tr>
          </thead>
          <tbody>
            ${
              txRowsHTML ||
              '<tr><td colspan="5" class="empty-msg">No passbook transactions found in this period.</td></tr>'
            }
          </tbody>
        </table>
      </div>
    </section>
  `;
};

export const renderDebtsCreditsSection = (data: PDFExportData): string => {
  const { debtsCredits, currencyCode } = data;

  const debtsRowsHTML = debtsCredits.debts
    .map((debt) => {
      const statusBadge = debt.isPaid
        ? '<span class="badge-credit">SETTLED</span>'
        : debt.paidAmount > 0
        ? '<span class="badge-amber">PARTIAL</span>'
        : '<span class="badge-debit">PENDING</span>';
      const cur = debt.currency || currencyCode;

      return `
        <tr>
          <td>
            <div class="entry-title">${escapeHtml(debt.personName)}</div>
            ${debt.purpose ? `<div class="entry-notes">${escapeHtml(debt.purpose)}</div>` : ''}
          </td>
          <td>${statusBadge}</td>
          <td><div class="entry-date">${escapeHtml(formatShortDateStr(debt.dueDate))}</div></td>
          <td class="text-right">${escapeHtml(formatCurrency(debt.amount, cur))}</td>
          <td class="text-right ${debt.isPaid ? 'amount-credit' : 'amount-debit'}">
            ${escapeHtml(formatCurrency(debt.remainingAmount, cur))}
          </td>
        </tr>
      `;
    })
    .join('');

  const creditsRowsHTML = debtsCredits.credits
    .map((credit) => {
      const statusBadge = credit.isReturned
        ? '<span class="badge-credit">RETURNED</span>'
        : credit.returnedAmount > 0
        ? '<span class="badge-amber">PARTIAL</span>'
        : '<span class="badge-neutral">PENDING</span>';
      const cur = credit.currency || currencyCode;

      return `
        <tr>
          <td>
            <div class="entry-title">${escapeHtml(credit.personName)}</div>
            ${credit.purpose ? `<div class="entry-notes">${escapeHtml(credit.purpose)}</div>` : ''}
          </td>
          <td>${statusBadge}</td>
          <td><div class="entry-date">${escapeHtml(formatShortDateStr(credit.expectedReturnDate))}</div></td>
          <td class="text-right">${escapeHtml(formatCurrency(credit.amount, cur))}</td>
          <td class="text-right ${credit.isReturned ? 'font-semibold' : 'amount-credit'}">
            ${escapeHtml(formatCurrency(credit.remainingAmount, cur))}
          </td>
        </tr>
      `;
    })
    .join('');

  return `
    <section class="report-section">
      <div class="section-banner">
        <div class="section-banner-title">Debts & Credits Ledger</div>
        <span class="section-banner-tag">${debtsCredits.debts.length + debtsCredits.credits.length} records</span>
      </div>

      <div class="ledger-table-panel">
        <div class="panel-header">
          <div class="panel-title">Debts Ledger (Owed to Others)</div>
          <span class="panel-count">${debtsCredits.debts.length} records</span>
        </div>
        <table class="ledger-table">
          <thead>
            <tr>
              <th style="width: 34%;">Counterparty</th>
              <th style="width: 16%;">Status</th>
              <th style="width: 16%;">Due Date</th>
              <th style="width: 17%;" class="text-right">Total</th>
              <th style="width: 17%;" class="text-right">Remaining</th>
            </tr>
          </thead>
          <tbody>
            ${
              debtsRowsHTML ||
              '<tr><td colspan="5" class="empty-msg">No debt records found.</td></tr>'
            }
          </tbody>
        </table>
      </div>

      <div class="ledger-table-panel">
        <div class="panel-header">
          <div class="panel-title">Credits Ledger (Owed to You)</div>
          <span class="panel-count">${debtsCredits.credits.length} records</span>
        </div>
        <table class="ledger-table">
          <thead>
            <tr>
              <th style="width: 34%;">Counterparty</th>
              <th style="width: 16%;">Status</th>
              <th style="width: 16%;">Return Date</th>
              <th style="width: 17%;" class="text-right">Total</th>
              <th style="width: 17%;" class="text-right">Remaining</th>
            </tr>
          </thead>
          <tbody>
            ${
              creditsRowsHTML ||
              '<tr><td colspan="5" class="empty-msg">No credit records found.</td></tr>'
            }
          </tbody>
        </table>
      </div>
    </section>
  `;
};

export const renderSubscriptionsSection = (data: PDFExportData): string => {
  const { subscriptions, currencyCode } = data;

  const subsRowsHTML = subscriptions.items
    .map((sub) => {
      const statusBadge = sub.isActive
        ? '<span class="badge-credit">ACTIVE</span>'
        : '<span class="badge-amber">PAUSED</span>';
      return `
        <tr>
          <td><div class="entry-title">${escapeHtml(sub.name)}</div></td>
          <td><span class="badge-neutral">${escapeHtml(sub.billingCycle.toUpperCase())}</span></td>
          <td>${statusBadge}</td>
          <td><div class="entry-date">${escapeHtml(formatShortDateStr(sub.nextRenewalDate))}</div></td>
          <td class="text-right font-semibold">
            ${escapeHtml(formatCurrency(sub.amount, sub.currency || currencyCode))}
          </td>
        </tr>
      `;
    })
    .join('');

  return `
    <section class="report-section">
      <div class="section-banner">
        <div class="section-banner-title">Recurring Subscriptions</div>
        <span class="section-banner-tag">${subscriptions.activeCount} active</span>
      </div>

      <div class="ledger-table-panel">
        <div class="panel-header">
          <div class="panel-title">Subscriptions Schedule</div>
          <span class="panel-count">${subscriptions.activeCount} active · ${escapeHtml(
    formatCurrency(subscriptions.monthlyRunRate, currencyCode)
  )}/mo</span>
        </div>
        <table class="ledger-table">
          <thead>
            <tr>
              <th style="width: 34%;">Service</th>
              <th style="width: 16%;">Cycle</th>
              <th style="width: 15%;">Status</th>
              <th style="width: 17%;">Next Renewal</th>
              <th style="width: 18%;" class="text-right">Amount</th>
            </tr>
          </thead>
          <tbody>
            ${
              subsRowsHTML ||
              '<tr><td colspan="5" class="empty-msg">No recurring subscriptions recorded.</td></tr>'
            }
          </tbody>
        </table>
      </div>
    </section>
  `;
};
