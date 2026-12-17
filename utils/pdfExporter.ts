import * as Print from 'expo-print';
import * as Sharing from 'expo-sharing';
import * as FileSystem from 'expo-file-system/legacy';
import { Platform } from 'react-native';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { pickPublicBackupFolder } from './vaultSnapshots';
import { getPdfDocumentStyles } from './pdf/styles';
import {
  renderBankingSection,
  renderDebtsCreditsSection,
  renderSpendingSection,
  renderSubscriptionsSection,
  renderSummaryKpis,
} from './pdf/sections';
import { PDFExportData, PDFExportResult, ReportSectionKey } from './pdf/types';

export type {
  PDFCreditItem,
  PDFDebtItem,
  PDFExportData,
  PDFExportResult,
  PDFSubscriptionItem,
  PDFTheme,
  ReportSectionKey,
} from './pdf/types';

const OFFICIAL_APP_ICON_SVG = `
<svg class="app-logo" viewBox="0 0 512 512" width="44" height="44" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="bgGrad" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#044E43"/>
      <stop offset="50%" stop-color="#023028"/>
      <stop offset="100%" stop-color="#011814"/>
    </linearGradient>
    <linearGradient id="walletGrad" x1="20%" y1="0%" x2="80%" y2="100%">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="100%" stop-color="#E2E8F0"/>
    </linearGradient>
    <linearGradient id="strapGrad" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#0D9488"/>
      <stop offset="100%" stop-color="#115E59"/>
    </linearGradient>
  </defs>
  <rect width="512" height="512" rx="112" fill="url(#bgGrad)"/>
  <rect x="92" y="185" width="328" height="210" rx="38" fill="url(#walletGrad)"/>
  <path d="M 315,245 L 388,245 A 34,34 0 0,1 422,279 L 422,297 A 34,34 0 0,1 388,331 L 315,331 Z" fill="url(#strapGrad)"/>
  <circle cx="380" cy="288" r="11" fill="#FFFFFF"/>
</svg>
`;

const getReportSubtitle = (sections: ReportSectionKey[]): string => {
  if (sections.length === 4) return 'Complete Financial Statement';
  const labels: Record<ReportSectionKey, string> = {
    spending: 'Spending',
    banking: 'Banking & Passbook',
    debtsCredits: 'Debts & Credits',
    subscriptions: 'Subscriptions',
  };
  return `${sections.map((s) => labels[s]).join(' + ')} Report`;
};

const getFilePrefix = (sections: ReportSectionKey[]): string => {
  if (sections.length === 4) return 'Full_Report';
  if (sections.length === 1) {
    const names: Record<ReportSectionKey, string> = {
      spending: 'Spending',
      banking: 'Banking',
      debtsCredits: 'Debts_Credits',
      subscriptions: 'Subscriptions',
    };
    return `${names[sections[0]]}_Report`;
  }
  return 'Custom_Report';
};

export const exportSpendingToPDF = async (data: PDFExportData): Promise<PDFExportResult | null> => {
  const { sections, timeRangeLabel, pdfTheme = 'light' } = data;
  if (!sections || sections.length === 0) return null;

  const now = new Date();
  const formattedDate = now.toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });

  const reportId = `SBD-${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}-${Math.floor(1000 + Math.random() * 9000)}`;
  const reportSubtitle = getReportSubtitle(sections);
  const documentCss = getPdfDocumentStyles(pdfTheme);

  const htmlSections: string[] = [];
  if (sections.includes('spending')) htmlSections.push(renderSpendingSection(data));
  if (sections.includes('banking')) htmlSections.push(renderBankingSection(data));
  if (sections.includes('debtsCredits')) htmlSections.push(renderDebtsCreditsSection(data));
  if (sections.includes('subscriptions')) htmlSections.push(renderSubscriptionsSection(data));

  const htmlContent = `
    <!DOCTYPE html>
    <html lang="en">
    <head>
      <meta charset="UTF-8">
      <title>SubDebt Manager - ${reportSubtitle}</title>
      <style>${documentCss}</style>
    </head>
    <body>
      <div class="header">
        <div class="brand-section">
          ${OFFICIAL_APP_ICON_SVG}
          <div class="brand-text">
            <h1>SubDebt Manager</h1>
            <p>${reportSubtitle}</p>
          </div>
        </div>
        <div class="report-meta">
          <div class="meta-badge">${timeRangeLabel.toUpperCase()}</div>
          <div class="meta-time">ID: ${reportId}</div>
          <div class="meta-time">${formattedDate}</div>
        </div>
      </div>

      ${renderSummaryKpis(data)}
      ${htmlSections.join('\n')}

      <div class="footer-watermark">
        <span>SubDebt Financial Ledger · ${reportSubtitle}</span>
        <span>${reportId} · ${formattedDate}</span>
      </div>
    </body>
    </html>
  `;

  try {
    const { uri } = await Print.printToFileAsync({
      html: htmlContent,
      width: 595,
      height: 842,
      base64: false,
    });

    const dateStr = now.toISOString().split('T')[0];
    const timeStr = now.toTimeString().split(' ')[0].replace(/:/g, '');
    const safeRangeLabel = timeRangeLabel.replace(/[^a-zA-Z0-9]/g, '_').replace(/__+/g, '_');
    const customFileName = `SubDebt_${getFilePrefix(sections)}_${safeRangeLabel}_${dateStr}_${timeStr}.pdf`;
    const customFilePath = `${FileSystem.cacheDirectory}${customFileName}`;

    await FileSystem.copyAsync({
      from: uri,
      to: customFilePath,
    });

    try {
      await FileSystem.deleteAsync(uri, { idempotent: true });
    } catch {}

    return {
      success: true,
      filePath: customFilePath,
      fileName: customFileName,
    };
  } catch (error) {
    console.error('Error generating PDF:', error);
    return null;
  }
};

export const savePDFToPhoneFolder = async (
  filePath: string,
  fileName: string
): Promise<{ success: boolean; folderName?: string; targetUri?: string; error?: string }> => {
  try {
    if (Platform.OS === 'android') {
      let folderUri = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_URI);
      let folderName = await storage.getString(STORAGE_KEYS.CUSTOM_BACKUP_FOLDER_NAME);

      if (!folderUri) {
        const pickRes = await pickPublicBackupFolder();
        if (!pickRes.granted || !pickRes.folderUri) {
          return { success: false, error: 'No folder selected.' };
        }
        folderUri = pickRes.folderUri;
        folderName = pickRes.folderName || 'Selected Storage Folder';
      }

      const base64Data = await FileSystem.readAsStringAsync(filePath, {
        encoding: FileSystem.EncodingType.Base64,
      });

      const cleanFileName = fileName.replace(/\.pdf$/i, '');
      const createdFileUri = await FileSystem.StorageAccessFramework.createFileAsync(
        folderUri,
        cleanFileName,
        'application/pdf'
      );

      await FileSystem.writeAsStringAsync(createdFileUri, base64Data, {
        encoding: FileSystem.EncodingType.Base64,
      });

      return {
        success: true,
        folderName: folderName || 'Storage Folder',
        targetUri: createdFileUri,
      };
    } else {
      const isAvailable = await Sharing.isAvailableAsync();
      if (isAvailable) {
        await Sharing.shareAsync(filePath, {
          mimeType: 'application/pdf',
          dialogTitle: `Save Statement: ${fileName}`,
          UTI: 'com.adobe.pdf',
        });
        return { success: true, folderName: 'Files' };
      }
      return { success: false, error: 'Sharing not available on this device.' };
    }
  } catch (err) {
    console.error('Failed to save PDF to phone folder:', err);
    return {
      success: false,
      error: err instanceof Error ? err.message : 'Could not save file to device.',
    };
  }
};

export const sharePDFFile = async (filePath: string, fileName: string): Promise<boolean> => {
  try {
    const isAvailable = await Sharing.isAvailableAsync();
    if (isAvailable) {
      await Sharing.shareAsync(filePath, {
        mimeType: 'application/pdf',
        dialogTitle: `Share Statement: ${fileName}`,
        UTI: 'com.adobe.pdf',
      });
      return true;
    }
    return false;
  } catch (error) {
    console.error('Failed to share PDF:', error);
    return false;
  }
};
