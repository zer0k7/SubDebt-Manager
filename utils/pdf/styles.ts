import { PDFTheme } from './types';

export const getPdfThemeCss = (pdfTheme: PDFTheme): string => {
  if (pdfTheme === 'dark') {
    return `
      :root {
        --bg-primary: #0B1120;
        --bg-panel: #111827;
        --bg-stat: #1E293B;
        --text-primary: #F8FAFC;
        --text-secondary: #E2E8F0;
        --text-muted: #94A3B8;
        --border-color: #334155;
        --accent-primary: #38BDF8;
        --accent-primary-light: rgba(56, 189, 248, 0.16);
        --accent-green: #34D399;
        --accent-green-bg: rgba(52, 211, 153, 0.16);
        --accent-debt: #F87171;
        --accent-debt-bg: rgba(248, 113, 113, 0.16);
        --accent-amber: #FBBF24;
        --accent-amber-bg: rgba(251, 191, 36, 0.16);
        --table-row-alt: #162033;
        --table-row-border: #253247;
      }
    `;
  }

  if (pdfTheme === 'emerald') {
    return `
      :root {
        --bg-primary: #041914;
        --bg-panel: #082920;
        --bg-stat: #0D382C;
        --text-primary: #F0FDF9;
        --text-secondary: #CCFBF1;
        --text-muted: #99F6E4;
        --border-color: #155E4B;
        --accent-primary: #2DD4BF;
        --accent-primary-light: rgba(45, 212, 191, 0.16);
        --accent-green: #4ADE80;
        --accent-green-bg: rgba(74, 222, 128, 0.16);
        --accent-debt: #FDA4AF;
        --accent-debt-bg: rgba(253, 164, 175, 0.16);
        --accent-amber: #FCD34D;
        --accent-amber-bg: rgba(252, 211, 77, 0.16);
        --table-row-alt: #06211A;
        --table-row-border: #114739;
      }
    `;
  }

  return `
    :root {
      --bg-primary: #FFFFFF;
      --bg-panel: #FFFFFF;
      --bg-stat: #F1F5F9;
      --text-primary: #0F172A;
      --text-secondary: #334155;
      --text-muted: #475569;
      --border-color: #CBD5E1;
      --accent-primary: #0F766E;
      --accent-primary-light: rgba(15, 118, 110, 0.1);
      --accent-green: #059669;
      --accent-green-bg: rgba(5, 150, 105, 0.12);
      --accent-debt: #DC2626;
      --accent-debt-bg: rgba(220, 38, 38, 0.12);
      --accent-amber: #B45309;
      --accent-amber-bg: rgba(217, 119, 6, 0.12);
      --table-row-alt: #F8FAFC;
      --table-row-border: #E2E8F0;
    }
  `;
};

export const getPdfDocumentStyles = (pdfTheme: PDFTheme): string => {
  return `
    ${getPdfThemeCss(pdfTheme)}

    @page {
      size: A4 portrait;
      margin: 11mm 10mm;
      background-color: var(--bg-primary);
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
      background-color: var(--bg-primary);
    }

    body {
      width: 100%;
      max-width: 100%;
      margin: 0;
      padding: 0;
      background-color: var(--bg-primary);
      color: var(--text-primary);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
      font-size: 9.5pt;
      line-height: 1.4;
      font-variant-numeric: tabular-nums;
      overflow-x: hidden;
    }

    .header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 12px;
      width: 100%;
      padding: 14px 16px;
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 12px;
      margin-bottom: 12px;
      break-inside: avoid;
      page-break-inside: avoid;
    }

    .brand-section {
      display: flex;
      align-items: center;
      gap: 12px;
      min-width: 0;
      flex: 1;
    }

    .app-logo {
      width: 40px;
      height: 40px;
      border-radius: 10px;
      flex-shrink: 0;
    }

    .brand-text {
      min-width: 0;
    }

    .brand-text h1 {
      font-size: 16pt;
      font-weight: 800;
      color: var(--text-primary);
      letter-spacing: -0.3px;
      line-height: 1.15;
    }

    .brand-text p {
      font-size: 8.5pt;
      color: var(--text-secondary);
      font-weight: 600;
      margin-top: 2px;
    }

    .report-meta {
      text-align: right;
      flex-shrink: 0;
    }

    .meta-badge {
      display: inline-block;
      background: var(--accent-primary-light);
      color: var(--accent-primary);
      padding: 3px 9px;
      border-radius: 6px;
      font-size: 7.5pt;
      font-weight: 800;
      letter-spacing: 0.4px;
      margin-bottom: 4px;
      border: 1px solid var(--accent-primary);
    }

    .meta-time {
      font-size: 7.5pt;
      color: var(--text-muted);
      font-weight: 600;
    }

    .stats-grid {
      display: grid;
      grid-template-columns: repeat(4, minmax(0, 1fr));
      gap: 9px;
      width: 100%;
      margin-bottom: 14px;
    }

    .stat-card {
      min-width: 0;
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 10px;
      padding: 10px 12px;
      break-inside: avoid;
      page-break-inside: avoid;
      overflow: hidden;
    }

    .stat-title {
      font-size: 7pt;
      font-weight: 700;
      color: var(--text-muted);
      text-transform: uppercase;
      letter-spacing: 0.5px;
      margin-bottom: 3px;
    }

    .stat-value {
      font-size: 12.5pt;
      font-weight: 800;
      color: var(--text-primary);
      line-height: 1.2;
      overflow-wrap: break-word;
    }

    .stat-sub {
      font-size: 7.5pt;
      color: var(--text-secondary);
      margin-top: 2px;
      overflow-wrap: break-word;
    }

    .report-section {
      width: 100%;
      margin: 0;
      padding: 0;
    }

    .report-section + .report-section {
      break-before: page;
      page-break-before: always;
    }

    .section-banner {
      display: flex;
      justify-content: space-between;
      align-items: center;
      width: 100%;
      padding: 9px 14px;
      margin-bottom: 11px;
      background-color: var(--bg-stat);
      border: 1px solid var(--border-color);
      border-left: 4px solid var(--accent-primary);
      border-radius: 8px;
      break-inside: avoid;
      page-break-inside: avoid;
      break-after: avoid;
      page-break-after: avoid;
    }

    .section-banner-title {
      font-size: 10.5pt;
      font-weight: 800;
      color: var(--text-primary);
      letter-spacing: 0.2px;
      text-transform: uppercase;
    }

    .section-banner-tag {
      font-size: 7.5pt;
      font-weight: 700;
      color: var(--accent-primary);
      background-color: var(--accent-primary-light);
      padding: 2px 8px;
      border-radius: 6px;
    }

    .insights-row {
      display: grid;
      grid-template-columns: repeat(3, minmax(0, 1fr));
      gap: 9px;
      width: 100%;
      margin-bottom: 11px;
    }

    .insight-box {
      min-width: 0;
      background: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 10px;
      padding: 9px 11px;
      break-inside: avoid;
      page-break-inside: avoid;
    }

    .insight-title {
      font-size: 7pt;
      font-weight: 700;
      color: var(--text-muted);
      text-transform: uppercase;
      letter-spacing: 0.5px;
      margin-bottom: 3px;
    }

    .insight-body {
      font-size: 8pt;
      color: var(--text-secondary);
      line-height: 1.35;
      overflow-wrap: break-word;
    }

    .insight-body strong {
      color: var(--text-primary);
    }

    .panel, .ledger-table-panel {
      width: 100%;
      background-color: var(--bg-panel);
      border: 1px solid var(--border-color);
      border-radius: 12px;
      padding: 12px 14px;
      margin-bottom: 11px;
    }

    .report-section:last-of-type > .ledger-table-panel:last-child,
    .report-section:last-of-type > .panel:last-child {
      margin-bottom: 8px;
    }

    .panel-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 8px;
      margin-bottom: 9px;
      padding-bottom: 7px;
      border-bottom: 1px solid var(--table-row-border);
      break-inside: avoid;
      page-break-inside: avoid;
      break-after: avoid;
      page-break-after: avoid;
    }

    .panel-title {
      font-size: 10pt;
      font-weight: 800;
      color: var(--text-primary);
      letter-spacing: -0.1px;
    }

    .panel-count {
      font-size: 7.5pt;
      font-weight: 700;
      color: var(--text-muted);
      background-color: var(--bg-stat);
      padding: 2px 8px;
      border-radius: 6px;
      flex-shrink: 0;
    }

    .category-grid {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: 9px 16px;
      width: 100%;
    }

    .category-row {
      min-width: 0;
      break-inside: avoid;
      page-break-inside: avoid;
    }

    .category-info {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 6px;
      font-size: 8.5pt;
      margin-bottom: 4px;
    }

    .category-name-wrap {
      display: flex;
      align-items: center;
      gap: 6px;
      min-width: 0;
      flex: 1;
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
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    .category-value-wrap {
      display: flex;
      gap: 6px;
      align-items: center;
      flex-shrink: 0;
    }

    .category-amount {
      font-weight: 700;
      color: var(--text-primary);
    }

    .category-percent {
      color: var(--text-muted);
      font-size: 7.5pt;
      min-width: 28px;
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

    .ledger-table {
      width: 100%;
      max-width: 100%;
      table-layout: fixed;
      border-collapse: collapse;
      font-size: 8.5pt;
    }

    .ledger-table thead {
      display: table-header-group;
    }

    .ledger-table tr {
      break-inside: avoid;
      page-break-inside: avoid;
    }

    .ledger-table th {
      text-align: left;
      font-size: 7.5pt;
      font-weight: 700;
      color: var(--text-muted);
      text-transform: uppercase;
      letter-spacing: 0.4px;
      padding: 6px 8px;
      border-bottom: 1px solid var(--border-color);
      background-color: var(--bg-stat);
      overflow-wrap: break-word;
    }

    .ledger-table td {
      padding: 7px 8px;
      border-bottom: 1px solid var(--table-row-border);
      vertical-align: middle;
      color: var(--text-primary);
      overflow-wrap: break-word;
      word-wrap: break-word;
    }

    .ledger-table tbody tr:nth-child(even) {
      background-color: var(--table-row-alt);
    }

    .ledger-table tbody tr:last-child td {
      border-bottom: none;
    }

    .entry-date {
      font-weight: 600;
      color: var(--text-secondary);
      font-size: 8pt;
    }

    .entry-title {
      font-weight: 700;
      color: var(--text-primary);
      overflow-wrap: anywhere;
    }

    .entry-notes {
      font-size: 7.5pt;
      color: var(--text-muted);
      margin-top: 2px;
      overflow-wrap: anywhere;
    }

    .pill-badge {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      max-width: 100%;
      padding: 2px 7px;
      border-radius: 5px;
      font-size: 7.5pt;
      font-weight: 700;
      background-color: var(--bg-stat);
      color: var(--text-primary);
      border: 1px solid var(--border-color);
      overflow-wrap: anywhere;
    }

    .badge-credit {
      display: inline-block;
      padding: 2px 6px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-green-bg);
      color: var(--accent-green);
    }

    .badge-debit {
      display: inline-block;
      padding: 2px 6px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-debt-bg);
      color: var(--accent-debt);
    }

    .badge-neutral {
      display: inline-block;
      padding: 2px 6px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-primary-light);
      color: var(--accent-primary);
    }

    .badge-amber {
      display: inline-block;
      padding: 2px 6px;
      border-radius: 5px;
      font-size: 7pt;
      font-weight: 800;
      background-color: var(--accent-amber-bg);
      color: var(--accent-amber);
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
      padding: 16px 0;
      font-size: 8.5pt;
    }

    .footer-watermark {
      display: flex;
      justify-content: space-between;
      align-items: center;
      width: 100%;
      padding: 8px 2px 0 2px;
      border-top: 1px solid var(--border-color);
      font-size: 7.5pt;
      color: var(--text-muted);
      margin: 4px 0 0 0;
      break-inside: avoid;
      page-break-inside: avoid;
    }
  `;
};
