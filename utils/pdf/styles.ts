import { PDFTheme } from './types';

export const getPdfThemeCss = (pdfTheme: PDFTheme): string => {
  if (pdfTheme === 'dark') {
    return `
      :root {
        --bg-primary: #090D16;
        --bg-panel: #111827;
        --bg-stat: #182234;
        --text-primary: #F8FAFC;
        --text-secondary: #CBD5E1;
        --text-muted: #94A3B8;
        --border-color: #263244;
        --accent-primary: #38BDF8;
        --accent-primary-light: rgba(56, 189, 248, 0.14);
        --accent-green: #34D399;
        --accent-green-bg: rgba(52, 211, 153, 0.14);
        --accent-debt: #F87171;
        --accent-debt-bg: rgba(248, 113, 113, 0.14);
        --accent-amber: #FBBF24;
        --accent-amber-bg: rgba(251, 191, 36, 0.14);
        --table-row-alt: #0E1523;
        --table-row-border: #1E293B;
      }
    `;
  }

  if (pdfTheme === 'emerald') {
    return `
      :root {
        --bg-primary: #031510;
        --bg-panel: #07241C;
        --bg-stat: #0C3227;
        --text-primary: #ECFDF5;
        --text-secondary: #A7F3D0;
        --text-muted: #6EE7B7;
        --border-color: #134E3A;
        --accent-primary: #10B981;
        --accent-primary-light: rgba(16, 185, 129, 0.16);
        --accent-green: #34D399;
        --accent-green-bg: rgba(52, 211, 153, 0.15);
        --accent-debt: #FB7185;
        --accent-debt-bg: rgba(251, 113, 133, 0.15);
        --accent-amber: #FCD34D;
        --accent-amber-bg: rgba(252, 211, 77, 0.15);
        --table-row-alt: #051B15;
        --table-row-border: #0E3A2D;
      }
    `;
  }

  return `
    :root {
      --bg-primary: #F8FAFC;
      --bg-panel: #FFFFFF;
      --bg-stat: #F1F5F9;
      --text-primary: #0F172A;
      --text-secondary: #334155;
      --text-muted: #64748B;
      --border-color: #CBD5E1;
      --accent-primary: #0F766E;
      --accent-primary-light: rgba(15, 118, 110, 0.1);
      --accent-green: #059669;
      --accent-green-bg: rgba(5, 150, 105, 0.1);
      --accent-debt: #DC2626;
      --accent-debt-bg: rgba(220, 38, 38, 0.1);
      --accent-amber: #D97706;
      --accent-amber-bg: rgba(217, 119, 6, 0.1);
      --table-row-alt: #F8FAFC;
      --table-row-border: #E2E8F0;
    }
  `;
};

export const getPdfDocumentStyles = (pdfTheme: PDFTheme): string => {
  const isDarkSurface = pdfTheme === 'dark' || pdfTheme === 'emerald';
  const pageRule = isDarkSurface
    ? `@page { size: A4 portrait; margin: 0; }`
    : `@page { size: A4 portrait; margin: 12mm; }`;
  const bodyPadding = isDarkSurface ? '14mm 12mm' : '0';

  return `
    ${getPdfThemeCss(pdfTheme)}
    ${pageRule}

    * {
      box-sizing: border-box;
      margin: 0;
      padding: 0;
      -webkit-print-color-adjust: exact;
      print-color-adjust: exact;
    }

    html, body {
      background-color: var(--bg-primary);
      color: var(--text-primary);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
      font-size: 10pt;
      line-height: 1.45;
      font-variant-numeric: tabular-nums;
    }

    body {
      padding: ${bodyPadding};
    }

    .header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 16px 20px;
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 14px;
      margin-bottom: 14px;
      break-inside: avoid;
    }

    .brand-section {
      display: flex;
      align-items: center;
      gap: 14px;
    }

    .app-logo {
      width: 44px;
      height: 44px;
      border-radius: 11px;
    }

    .brand-text h1 {
      font-size: 17pt;
      font-weight: 800;
      color: var(--text-primary);
      letter-spacing: -0.4px;
      line-height: 1.1;
    }

    .brand-text p {
      font-size: 9pt;
      color: var(--text-secondary);
      font-weight: 600;
      margin-top: 3px;
    }

    .report-meta {
      text-align: right;
    }

    .meta-badge {
      display: inline-block;
      background: var(--accent-primary-light);
      color: var(--accent-primary);
      padding: 4px 10px;
      border-radius: 7px;
      font-size: 8pt;
      font-weight: 800;
      letter-spacing: 0.5px;
      margin-bottom: 4px;
      border: 1px solid var(--accent-primary);
    }

    .meta-time {
      font-size: 8pt;
      color: var(--text-muted);
      font-weight: 600;
    }

    .stats-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 10px;
      margin-bottom: 14px;
    }

    .stat-card {
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 12px;
      padding: 12px 14px;
      break-inside: avoid;
    }

    .stat-title {
      font-size: 7.5pt;
      font-weight: 700;
      color: var(--text-muted);
      text-transform: uppercase;
      letter-spacing: 0.6px;
      margin-bottom: 4px;
    }

    .stat-value {
      font-size: 14pt;
      font-weight: 800;
      color: var(--text-primary);
      line-height: 1.2;
    }

    .stat-sub {
      font-size: 7.5pt;
      color: var(--text-secondary);
      margin-top: 3px;
    }

    .section-grid {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 12px;
      margin-bottom: 14px;
    }

    .panel, .ledger-table-panel {
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 14px;
      padding: 14px 16px;
      margin-bottom: 14px;
    }

    .panel {
      margin-bottom: 0;
      break-inside: avoid;
    }

    .panel-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 12px;
      padding-bottom: 8px;
      border-bottom: 1px solid var(--table-row-border);
    }

    .panel-title {
      font-size: 10.5pt;
      font-weight: 800;
      color: var(--text-primary);
      letter-spacing: -0.2px;
    }

    .panel-count {
      font-size: 8pt;
      font-weight: 700;
      color: var(--text-muted);
      background-color: var(--bg-stat);
      padding: 2px 8px;
      border-radius: 6px;
    }

    .category-row {
      margin-bottom: 9px;
    }

    .category-info {
      display: flex;
      justify-content: space-between;
      align-items: center;
      font-size: 8.5pt;
      margin-bottom: 4px;
    }

    .category-name-wrap {
      display: flex;
      align-items: center;
      gap: 6px;
    }

    .category-dot {
      width: 8px;
      height: 8px;
      border-radius: 4px;
      display: inline-block;
      flex-shrink: 0;
    }

    .category-name {
      font-weight: 600;
      color: var(--text-primary);
    }

    .category-value-wrap {
      display: flex;
      gap: 8px;
      align-items: center;
    }

    .category-amount {
      font-weight: 700;
      color: var(--text-primary);
    }

    .category-percent {
      color: var(--text-muted);
      font-size: 8pt;
      width: 32px;
      text-align: right;
    }

    .progress-bar-bg {
      height: 5px;
      background: var(--bg-stat);
      border-radius: 4px;
      overflow: hidden;
    }

    .progress-bar-fill {
      height: 100%;
      border-radius: 4px;
    }

    .insight-box {
      background: var(--bg-stat);
      border: 1px solid var(--border-color);
      border-radius: 8px;
      padding: 9px 12px;
      margin-bottom: 8px;
    }

    .insight-box:last-child {
      margin-bottom: 0;
    }

    .insight-title {
      font-size: 7.5pt;
      font-weight: 700;
      color: var(--text-muted);
      text-transform: uppercase;
      letter-spacing: 0.5px;
      margin-bottom: 2px;
    }

    .insight-body {
      font-size: 8.5pt;
      color: var(--text-secondary);
      line-height: 1.4;
    }

    .insight-body strong {
      color: var(--text-primary);
    }

    .ledger-table {
      width: 100%;
      border-collapse: collapse;
      font-size: 8.5pt;
    }

    .ledger-table thead {
      display: table-header-group;
    }

    .ledger-table th {
      text-align: left;
      font-size: 7.5pt;
      font-weight: 700;
      color: var(--text-muted);
      text-transform: uppercase;
      letter-spacing: 0.5px;
      padding: 7px 10px;
      border-bottom: 1px solid var(--border-color);
      background-color: var(--bg-stat);
    }

    .ledger-table td {
      padding: 8px 10px;
      border-bottom: 1px solid var(--table-row-border);
      vertical-align: middle;
      color: var(--text-primary);
    }

    .ledger-table tbody tr:nth-child(even) {
      background-color: var(--table-row-alt);
    }

    .ledger-table tbody tr {
      page-break-inside: avoid;
      break-inside: avoid;
    }

    .entry-date {
      font-weight: 600;
      color: var(--text-secondary);
      font-size: 8pt;
      white-space: nowrap;
    }

    .entry-title {
      font-weight: 700;
      color: var(--text-primary);
    }

    .entry-notes {
      font-size: 7.5pt;
      color: var(--text-muted);
      margin-top: 2px;
    }

    .pill-badge {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      padding: 2px 8px;
      border-radius: 6px;
      font-size: 7.5pt;
      font-weight: 700;
      background-color: var(--bg-stat);
      color: var(--text-primary);
      border: 1px solid var(--border-color);
      white-space: nowrap;
    }

    .badge-credit {
      display: inline-block;
      padding: 2px 7px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-green-bg);
      color: var(--accent-green);
      white-space: nowrap;
    }

    .badge-debit {
      display: inline-block;
      padding: 2px 7px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-debt-bg);
      color: var(--accent-debt);
      white-space: nowrap;
    }

    .badge-neutral {
      display: inline-block;
      padding: 2px 7px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-primary-light);
      color: var(--accent-primary);
      white-space: nowrap;
    }

    .badge-amber {
      display: inline-block;
      padding: 2px 7px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-amber-bg);
      color: var(--accent-amber);
      white-space: nowrap;
    }

    .text-right {
      text-align: right;
    }

    .font-semibold {
      font-weight: 700;
    }

    .amount-credit {
      color: var(--accent-green);
      font-weight: 700;
    }

    .amount-debit {
      color: var(--accent-debt);
      font-weight: 700;
    }

    .empty-msg {
      color: var(--text-muted);
      text-align: center;
      padding: 18px 0;
      font-size: 8.5pt;
    }

    .footer-watermark {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 11px 16px;
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 12px;
      font-size: 8pt;
      color: var(--text-muted);
      margin-top: 6px;
      break-inside: avoid;
    }
  `;
};
