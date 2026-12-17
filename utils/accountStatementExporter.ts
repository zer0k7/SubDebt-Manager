import * as Print from 'expo-print';
import * as Sharing from 'expo-sharing';
import * as FileSystem from 'expo-file-system/legacy';
import { BankAccount, AccountTransaction } from '../hooks/useAccounts';
import { formatCurrency } from './dateHelpers';

export interface AccountStatementExportData {
  account: BankAccount;
  transactions: AccountTransaction[];
  pdfTheme?: 'light' | 'dark';
  startDate?: string;
  endDate?: string;
}

const escapeHtml = (value: unknown): string =>
  String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');

export const exportAccountStatementToPDF = async (
  data: AccountStatementExportData
): Promise<string | null> => {
  const { account, transactions, pdfTheme = 'dark', startDate, endDate } = data;

  const now = new Date();
  const generatedAt = now.toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });

  const periodLabel =
    startDate && endDate
      ? `${startDate} to ${endDate}`
      : `Complete Statement (${transactions.length} entries)`;

  const totalDeposits = transactions
    .filter((t) => t.type === 'deposit' || (t.type === 'transfer' && t.toAccountId === account.id))
    .reduce((sum, t) => sum + t.amount, 0);

  const totalWithdrawals = transactions
    .filter((t) => t.type === 'withdrawal' || (t.type === 'transfer' && t.accountId === account.id))
    .reduce((sum, t) => sum + t.amount, 0);

  const isDarkTheme = pdfTheme === 'dark';

  const rowsHtml = transactions
    .map((t) => {
      const isCredit = t.type === 'deposit';
      const isDebit = t.type === 'withdrawal' || (t.type === 'transfer' && t.accountId === account.id);
      const isTransferIn = t.type === 'transfer' && t.toAccountId === account.id;

      const dateStr = new Date(t.date).toLocaleDateString('en-IN', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
      });

      const typeLabel = isCredit
        ? 'CREDIT'
        : isTransferIn
        ? 'TRANSFER IN'
        : t.type === 'transfer'
        ? 'TRANSFER OUT'
        : 'DEBIT';

      const typeClass = isCredit || isTransferIn ? 'badge-credit' : 'badge-debit';

      const rowBalance = isTransferIn
        ? (t.toAccountBalanceAfter ?? t.balanceAfter)
        : t.balanceAfter;

      return `
        <tr>
          <td><div class="date-text">${escapeHtml(dateStr)}</div></td>
          <td>
            <div class="category-name">${escapeHtml(t.category)}</div>
            ${t.reasonNotes ? `<div class="reason-notes">${escapeHtml(t.reasonNotes)}</div>` : ''}
          </td>
          <td><span class="${typeClass}">${typeLabel}</span></td>
          <td class="num-col debit-text">${isDebit ? escapeHtml(formatCurrency(t.amount, account.currency)) : '-'}</td>
          <td class="num-col credit-text">${isCredit || isTransferIn ? escapeHtml(formatCurrency(t.amount, account.currency)) : '-'}</td>
          <td class="num-col balance-text">${escapeHtml(formatCurrency(rowBalance, account.currency))}</td>
        </tr>
      `;
    })
    .join('');

  const html = `
    <!DOCTYPE html>
    <html>
      <head>
        <meta charset="utf-8" />
        <title>Account Passbook Statement</title>
        <style>
          @page {
            size: A4 portrait;
            margin: 11mm 10mm;
            background-color: ${isDarkTheme ? '#0B1120' : '#FFFFFF'};
          }
          * {
            box-sizing: border-box;
            margin: 0;
            padding: 0;
            -webkit-print-color-adjust: exact;
            print-color-adjust: exact;
          }
          html {
            width: 100%;
            background-color: ${isDarkTheme ? '#0B1120' : '#FFFFFF'};
          }
          body {
            width: 100%;
            max-width: 100%;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
            background-color: ${isDarkTheme ? '#0B1120' : '#FFFFFF'};
            color: ${isDarkTheme ? '#F8FAFC' : '#0F172A'};
            margin: 0;
            padding: 0;
            font-size: 9.5pt;
            line-height: 1.4;
            overflow-x: hidden;
          }
          .header-box {
            border-bottom: 2px solid ${isDarkTheme ? '#334155' : '#E2E8F0'};
            padding-bottom: 12px;
            margin-bottom: 14px;
            display: flex;
            justify-content: space-between;
            align-items: flex-start;
            gap: 12px;
            break-inside: avoid;
            page-break-inside: avoid;
          }
          .title-area {
            flex: 1;
            min-width: 0;
          }
          .title-area h1 {
            margin: 0;
            font-size: 16pt;
            font-weight: 800;
            letter-spacing: -0.4px;
          }
          .title-area p {
            margin: 4px 0 0 0;
            color: ${isDarkTheme ? '#94A3B8' : '#475569'};
            font-size: 8.5pt;
            font-weight: 500;
            overflow-wrap: anywhere;
          }
          .meta-info {
            text-align: right;
            font-size: 8pt;
            color: ${isDarkTheme ? '#94A3B8' : '#475569'};
            flex-shrink: 0;
          }
          .stats-grid {
            display: grid;
            grid-template-columns: repeat(4, minmax(0, 1fr));
            gap: 10px;
            width: 100%;
            margin-bottom: 16px;
          }
          .stat-card {
            min-width: 0;
            background-color: ${isDarkTheme ? '#111827' : '#F8FAFC'};
            border: 1px solid ${isDarkTheme ? '#334155' : '#CBD5E1'};
            border-radius: 10px;
            padding: 10px;
            break-inside: avoid;
            page-break-inside: avoid;
          }
          .stat-label {
            font-size: 7pt;
            font-weight: 700;
            letter-spacing: 0.5px;
            color: ${isDarkTheme ? '#94A3B8' : '#475569'};
            text-transform: uppercase;
            margin-bottom: 4px;
          }
          .stat-val {
            font-size: 12pt;
            font-weight: 800;
            overflow-wrap: break-word;
          }
          table {
            width: 100%;
            max-width: 100%;
            table-layout: fixed;
            border-collapse: collapse;
            font-size: 8.5pt;
          }
          thead {
            display: table-header-group;
          }
          tr {
            break-inside: avoid;
            page-break-inside: avoid;
          }
          th {
            background-color: ${isDarkTheme ? '#1E293B' : '#F1F5F9'};
            color: ${isDarkTheme ? '#CBD5E1' : '#334155'};
            text-align: left;
            padding: 7px 8px;
            font-size: 7.5pt;
            text-transform: uppercase;
            letter-spacing: 0.4px;
            font-weight: 700;
            border-bottom: 1.5px solid ${isDarkTheme ? '#334155' : '#CBD5E1'};
          }
          td {
            padding: 7px 8px;
            border-bottom: 1px solid ${isDarkTheme ? '#1E293B' : '#E2E8F0'};
            vertical-align: top;
            overflow-wrap: anywhere;
            word-break: break-word;
          }
          .date-text {
            font-weight: 600;
            color: ${isDarkTheme ? '#CBD5E1' : '#334155'};
          }
          .category-name {
            font-weight: 700;
            color: ${isDarkTheme ? '#FFFFFF' : '#0F172A'};
          }
          .reason-notes {
            font-size: 9.5px;
            color: ${isDarkTheme ? '#94A3B8' : '#64748B'};
            margin-top: 2px;
          }
          .num-col {
            text-align: right;
            font-variant-numeric: tabular-nums;
          }
          .debit-text {
            color: #F87171;
            font-weight: 700;
          }
          .credit-text {
            color: #34D399;
            font-weight: 700;
          }
          .balance-text {
            font-weight: 800;
            color: ${isDarkTheme ? '#FFFFFF' : '#0F172A'};
          }
          .badge-credit {
            display: inline-block;
            padding: 2px 6px;
            border-radius: 4px;
            font-size: 8.5px;
            font-weight: 800;
            background-color: rgba(52, 211, 153, 0.15);
            color: #34D399;
          }
          .badge-debit {
            display: inline-block;
            padding: 2px 6px;
            border-radius: 4px;
            font-size: 8.5px;
            font-weight: 800;
            background-color: rgba(248, 113, 113, 0.15);
            color: #F87171;
          }
          .footer-note {
            margin-top: 30px;
            text-align: center;
            font-size: 9px;
            color: ${isDarkTheme ? '#64748B' : '#94A3B8'};
            border-top: 1px solid ${isDarkTheme ? '#1E1E24' : '#E2E8F0'};
            padding-top: 12px;
          }
        </style>
      </head>
      <body>
        <div class="header-box">
          <div class="title-area">
            <h1>ACCOUNT PASSBOOK STATEMENT</h1>
            <p>${escapeHtml(account.name)} ${account.accountNumberMasked ? `· ${escapeHtml(account.accountNumberMasked)}` : ''} · ${escapeHtml(account.accountType.toUpperCase())}</p>
          </div>
          <div class="meta-info">
            <div><strong>Generated:</strong> ${escapeHtml(generatedAt)}</div>
            <div><strong>Scope:</strong> ${escapeHtml(periodLabel)}</div>
          </div>
        </div>

        <div class="stats-grid">
          <div class="stat-card">
            <div class="stat-label">Opening Balance</div>
            <div class="stat-val">${formatCurrency(account.initialBalance, account.currency)}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">Total Deposits In</div>
            <div class="stat-val credit-text">+${formatCurrency(totalDeposits, account.currency)}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">Total Withdrawals</div>
            <div class="stat-val debit-text">-${formatCurrency(totalWithdrawals, account.currency)}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">Current Net Balance</div>
            <div class="stat-val balance-text">${formatCurrency(account.currentBalance, account.currency)}</div>
          </div>
        </div>

        <table>
          <thead>
            <tr>
              <th style="width: 16%;">Date</th>
              <th style="width: 32%;">Description / Reason</th>
              <th style="width: 14%;">Type</th>
              <th style="width: 12%; text-align: right;">Withdrawal</th>
              <th style="width: 12%; text-align: right;">Deposit</th>
              <th style="width: 14%; text-align: right;">Balance</th>
            </tr>
          </thead>
          <tbody>
            ${rowsHtml || '<tr><td colspan="6" style="text-align:center; padding: 24px; color: #94A3B8;">No transactions found for this account</td></tr>'}
          </tbody>
        </table>

        <div class="footer-note">
          Official Ledger Statement · SubDebt Manager Vault · Retain for financial verification records
        </div>
      </body>
    </html>
  `;

  try {
    const { uri } = await Print.printToFileAsync({
      html,
      width: 595,
      height: 842,
      base64: false,
    });

    const safeName = account.name.replace(/[^a-zA-Z0-9]/g, '_');
    const customFileName = `Statement_${safeName}_${now.getTime()}.pdf`;
    const targetPath = `${FileSystem.cacheDirectory}${customFileName}`;

    await FileSystem.copyAsync({
      from: uri,
      to: targetPath,
    });

    if (await Sharing.isAvailableAsync()) {
      await Sharing.shareAsync(targetPath, {
        mimeType: 'application/pdf',
        dialogTitle: `${account.name} Passbook Statement`,
        UTI: 'com.adobe.pdf',
      });
    }

    try {
      await FileSystem.deleteAsync(uri, { idempotent: true });
    } catch {}

    return targetPath;
  } catch (err) {
    console.error('Error generating account statement PDF:', err);
    return null;
  }
};
