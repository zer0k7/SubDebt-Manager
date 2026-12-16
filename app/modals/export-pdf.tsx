import { useTheme } from '../../hooks/useTheme';
import React, { useState, useMemo, useEffect, useCallback } from 'react';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TouchableOpacity,
  ActivityIndicator,
  Platform,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useRouter } from 'expo-router';
import { AppDatePicker } from '../../components/AppDatePicker';
import * as Haptics from 'expo-haptics';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AmbientBackground } from '../../components/AmbientBackground';
import { GlassButton } from '../../components/GlassButton';
import { AppPopup } from '../../components/AppPopup';
import { useDailySpending, SpendingEntry, TimeRange } from '../../hooks/useDailySpending';
import { useSubscriptions } from '../../hooks/useSubscriptions';
import { useDebts } from '../../hooks/useDebts';
import { useCredits } from '../../hooks/useCredits';
import { useAccounts } from '../../hooks/useAccounts';
import { useCurrency } from '../../hooks/useCurrency';
import { formatCurrency } from '../../utils/dateHelpers';
import {
  exportSpendingToPDF,
  savePDFToPhoneFolder,
  sharePDFFile,
  PDFExportData,
  PDFTheme,
  ReportSectionKey,
} from '../../utils/pdfExporter';
import {
  getPublicBackupFolderInfo,
  pickPublicBackupFolder,
} from '../../utils/vaultSnapshots';

type ExportRange = TimeRange | 'custom';

const SECTION_OPTIONS: {
  key: ReportSectionKey;
  label: string;
  desc: string;
  icon: keyof typeof Ionicons.glyphMap;
  color: string;
}[] = [
  {
    key: 'spending',
    label: 'Spending',
    desc: 'Expenses & categories',
    icon: 'receipt-outline',
    color: '#EC4899',
  },
  {
    key: 'banking',
    label: 'Banking',
    desc: 'Accounts & passbook',
    icon: 'business-outline',
    color: '#0EA5E9',
  },
  {
    key: 'debtsCredits',
    label: 'Debts & Lent',
    desc: 'Payables & receivables',
    icon: 'swap-horizontal-outline',
    color: '#F59E0B',
  },
  {
    key: 'subscriptions',
    label: 'Subscriptions',
    desc: 'Recurring & run rate',
    icon: 'repeat-outline',
    color: '#8B5CF6',
  },
];

const ALL_SECTIONS: ReportSectionKey[] = ['spending', 'banking', 'debtsCredits', 'subscriptions'];

const RANGE_OPTIONS: { key: ExportRange; label: string; icon: keyof typeof Ionicons.glyphMap }[] = [
  { key: '7d', label: 'Last 7 Days', icon: 'today-outline' },
  { key: '30d', label: 'Last 30 Days', icon: 'calendar-outline' },
  { key: '90d', label: 'Last 3 Months', icon: 'calendar-number-outline' },
  { key: '1y', label: 'This Year', icon: 'stats-chart-outline' },
  { key: 'all', label: 'All Time', icon: 'infinite-outline' },
  { key: 'custom', label: 'Custom Range', icon: 'options-outline' },
];

const THEME_OPTIONS: {
  key: PDFTheme;
  label: string;
  swatch: string;
  activeColor: string;
}[] = [
  { key: 'light', label: 'Classic Light', swatch: '#F8FAFC', activeColor: '#0F766E' },
  { key: 'dark', label: 'Slate Dark', swatch: '#090D16', activeColor: '#38BDF8' },
  { key: 'emerald', label: 'Forest Emerald', swatch: '#031510', activeColor: '#10B981' },
];

const getRangeBounds = (
  selectedRange: ExportRange,
  startDate: Date,
  endDate: Date
): { startMs: number | null; endMs: number | null; label: string } => {
  const now = new Date();
  if (selectedRange === 'custom') {
    const startMs = new Date(startDate.getFullYear(), startDate.getMonth(), startDate.getDate()).getTime();
    const endMs = new Date(endDate.getFullYear(), endDate.getMonth(), endDate.getDate(), 23, 59, 59, 999).getTime();
    const startStr = startDate.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
    const endStr = endDate.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
    return { startMs, endMs, label: `${startStr} - ${endStr}` };
  }

  const opt = RANGE_OPTIONS.find((o) => o.key === selectedRange);
  const label = opt ? opt.label : 'All Time';
  if (selectedRange === 'all') {
    return { startMs: null, endMs: null, label };
  }

  const daysMap: Record<Exclude<TimeRange, 'all'>, number> = {
    '7d': 7,
    '30d': 30,
    '90d': 90,
    '1y': 365,
  };
  const days = daysMap[selectedRange] || 30;
  const start = new Date(now);
  start.setDate(start.getDate() - days);
  start.setHours(0, 0, 0, 0);
  return { startMs: start.getTime(), endMs: now.getTime(), label };
};

export default function ExportPDFModal() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();

  const { entries, getEntriesForRange } = useDailySpending();
  const { subscriptions } = useSubscriptions();
  const { debts } = useDebts();
  const { credits } = useCredits();
  const { accounts, transactions: accountTransactions } = useAccounts();
  const { currencyCode, convertAmount } = useCurrency();

  const [selectedSections, setSelectedSections] = useState<ReportSectionKey[]>([
    'spending',
    'banking',
    'debtsCredits',
    'subscriptions',
  ]);
  const [selectedRange, setSelectedRange] = useState<ExportRange>('30d');
  const [pdfTheme, setPdfTheme] = useState<PDFTheme>('light');
  const [publicFolder, setPublicFolder] = useState<{ uri: string | null; name: string | null }>({
    uri: null,
    name: null,
  });

  const [startDate, setStartDate] = useState<Date>(() => {
    const d = new Date();
    d.setDate(d.getDate() - 30);
    return d;
  });
  const [endDate, setEndDate] = useState<Date>(() => new Date());

  const [showStartDatePicker, setShowStartDatePicker] = useState(false);
  const [showEndDatePicker, setShowEndDatePicker] = useState(false);
  const [exportingAction, setExportingAction] = useState<'save' | 'share' | null>(null);

  const [popupConfig, setPopupConfig] = useState<any>(null);
  const showPopup = (config: any) => setPopupConfig(config);
  const closePopup = () => setPopupConfig(null);

  const loadFolder = useCallback(async () => {
    const info = await getPublicBackupFolderInfo();
    setPublicFolder(info);
  }, []);

  useEffect(() => {
    loadFolder();
  }, [loadFolder]);

  const toggleSection = (key: ReportSectionKey) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setSelectedSections((prev) => {
      if (prev.includes(key)) {
        if (prev.length === 1) return prev;
        return prev.filter((item) => item !== key);
      }
      return [...prev, key];
    });
  };

  const toggleSelectAll = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    if (selectedSections.length === ALL_SECTIONS.length) {
      setSelectedSections(['spending']);
    } else {
      setSelectedSections([...ALL_SECTIONS]);
    }
  };

  const handlePickFolder = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    if (Platform.OS !== 'android') {
      showPopup({
        title: 'Device Storage',
        message: 'On iOS, files can be saved directly via the Share Sheet into the Files app.',
        confirmText: 'OK',
        onConfirm: closePopup,
      });
      return;
    }

    const result = await pickPublicBackupFolder();
    if (result.granted && result.folderName) {
      await loadFolder();
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Storage Folder Linked',
        message: `Linked folder: "${result.folderName}". Generated PDF statements will save directly into this folder.`,
        confirmText: 'Done',
        onConfirm: closePopup,
      });
    }
  };

  const reportStats = useMemo(() => {
    const { startMs, endMs, label } = getRangeBounds(selectedRange, startDate, endDate);

    let filteredSpending: SpendingEntry[] = [];
    if (selectedRange === 'custom' && startMs !== null && endMs !== null) {
      filteredSpending = entries.filter((e) => {
        const t = new Date(e.spentAt).getTime();
        return t >= startMs && t <= endMs;
      });
    } else {
      filteredSpending = getEntriesForRange(selectedRange as TimeRange);
    }
    filteredSpending = [...filteredSpending].sort(
      (a, b) => new Date(b.spentAt).getTime() - new Date(a.spentAt).getTime()
    );

    const totalSpending = filteredSpending.reduce((sum, e) => sum + convertAmount(e.amount, e.currency), 0);

    let dailyAvg = 0;
    if (filteredSpending.length > 0) {
      const dayKeys = new Set(
        filteredSpending.map((e) => {
          const d = new Date(e.spentAt);
          return `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`;
        })
      );
      dailyAvg = dayKeys.size > 0 ? Math.round((totalSpending / dayKeys.size) * 100) / 100 : 0;
    }

    const totalsMap = new Map<string, number>();
    filteredSpending.forEach((entry) => {
      const amt = convertAmount(entry.amount, entry.currency);
      totalsMap.set(entry.category, (totalsMap.get(entry.category) || 0) + amt);
    });
    const categoryTotals = Array.from(totalsMap.entries())
      .map(([category, total]) => ({ category, total }))
      .sort((a, b) => b.total - a.total);

    const dayMap = new Map<string, number>();
    filteredSpending.forEach((entry) => {
      const d = new Date(entry.spentAt);
      const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(
        d.getDate()
      ).padStart(2, '0')}`;
      const amt = convertAmount(entry.amount, entry.currency);
      dayMap.set(key, (dayMap.get(key) || 0) + amt);
    });
    let maxKey = '';
    let maxTotal = 0;
    dayMap.forEach((total, key) => {
      if (total > maxTotal) {
        maxTotal = total;
        maxKey = key;
      }
    });

    const activeAccounts = accounts.filter((a) => !a.isArchived);
    const totalLiquidBalance = activeAccounts.reduce(
      (sum, acc) => sum + convertAmount(acc.currentBalance, acc.currency),
      0
    );

    const filteredBankTxs = [...accountTransactions]
      .filter((tx) => {
        if (startMs === null || endMs === null) return true;
        const t = new Date(tx.date).getTime();
        return t >= startMs && t <= endMs;
      })
      .sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime());

    const accountCurrencyMap = new Map(accounts.map((a) => [a.id, a.currency]));
    const totalDeposits = filteredBankTxs
      .filter((t) => t.type === 'deposit')
      .reduce((sum, t) => sum + convertAmount(t.amount, accountCurrencyMap.get(t.accountId) || currencyCode), 0);
    const totalWithdrawals = filteredBankTxs
      .filter((t) => t.type === 'withdrawal')
      .reduce((sum, t) => sum + convertAmount(t.amount, accountCurrencyMap.get(t.accountId) || currencyCode), 0);

    const mappedDebts = debts.map((d) => {
      const paidAmount = Array.isArray(d.payments)
        ? d.payments.reduce((sum, p) => sum + (p.amount || 0), 0)
        : 0;
      const remainingAmount = d.isPaid ? 0 : Math.max(0, d.amount - paidAmount);
      return {
        personName: d.personName,
        amount: d.amount,
        currency: d.currency,
        dueDate: d.dueDate,
        isPaid: d.isPaid,
        paidAmount,
        remainingAmount,
        purpose: d.purpose,
      };
    });

    const mappedCredits = credits.map((c) => {
      const returnedAmount = Array.isArray(c.payments)
        ? c.payments.reduce((sum, p) => sum + (p.amount || 0), 0)
        : 0;
      const remainingAmount = c.isReturned ? 0 : Math.max(0, c.amount - returnedAmount);
      return {
        personName: c.personName,
        amount: c.amount,
        currency: c.currency,
        expectedReturnDate: c.expectedReturnDate,
        isReturned: c.isReturned,
        returnedAmount,
        remainingAmount,
        purpose: c.purpose,
      };
    });

    const totalOpenDebts = mappedDebts
      .filter((d) => !d.isPaid)
      .reduce((sum, d) => sum + convertAmount(d.remainingAmount, d.currency), 0);

    const totalOpenCredits = mappedCredits
      .filter((c) => !c.isReturned)
      .reduce((sum, c) => sum + convertAmount(c.remainingAmount, c.currency), 0);

    const mappedSubs = subscriptions.map((s) => ({
      name: s.name,
      amount: s.amount,
      currency: s.currency,
      billingCycle: s.billingCycle,
      nextRenewalDate: s.expiryDate,
      isActive: s.isActive,
    }));

    const activeSubs = mappedSubs.filter((s) => s.isActive);
    const monthlyRunRate = activeSubs.reduce((sum, s) => {
      const baseAmt = convertAmount(s.amount, s.currency);
      if (s.billingCycle === 'yearly') return sum + baseAmt / 12;
      if (s.billingCycle === 'weekly') return sum + baseAmt * 4.33;
      return sum + baseAmt;
    }, 0);

    const hasSpendingData = filteredSpending.length > 0;
    const hasBankingData = activeAccounts.length > 0 || filteredBankTxs.length > 0;
    const hasDebtsCreditsData = mappedDebts.length > 0 || mappedCredits.length > 0;
    const hasSubscriptionsData = mappedSubs.length > 0;

    const hasAnySelectedData =
      (selectedSections.includes('spending') && hasSpendingData) ||
      (selectedSections.includes('banking') && hasBankingData) ||
      (selectedSections.includes('debtsCredits') && hasDebtsCreditsData) ||
      (selectedSections.includes('subscriptions') && hasSubscriptionsData);

    return {
      label,
      hasAnySelectedData,
      spending: {
        entries: filteredSpending,
        totalAmount: totalSpending,
        dailyAvg,
        categoryTotals,
        highestDay: { date: maxKey, total: maxTotal },
      },
      banking: {
        accounts: activeAccounts,
        transactions: filteredBankTxs,
        totalLiquidBalance,
        totalDeposits,
        totalWithdrawals,
      },
      debtsCredits: {
        debts: mappedDebts,
        credits: mappedCredits,
        totalOpenDebts,
        totalOpenCredits,
      },
      subscriptions: {
        items: mappedSubs,
        activeCount: activeSubs.length,
        monthlyRunRate,
        yearlyRunRate: monthlyRunRate * 12,
      },
    };
  }, [
    entries,
    accounts,
    accountTransactions,
    debts,
    credits,
    subscriptions,
    selectedSections,
    selectedRange,
    startDate,
    endDate,
    getEntriesForRange,
    convertAmount,
    currencyCode,
  ]);

  const preparePDFData = (): PDFExportData => ({
    sections: selectedSections,
    timeRangeLabel: reportStats.label,
    currencyCode,
    pdfTheme,
    spending: reportStats.spending,
    banking: reportStats.banking,
    debtsCredits: reportStats.debtsCredits,
    subscriptions: reportStats.subscriptions,
  });

  const handleSaveToDevice = async () => {
    if (!reportStats.hasAnySelectedData) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      return;
    }

    setExportingAction('save');
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);

    const result = await exportSpendingToPDF(preparePDFData());
    if (!result || !result.filePath) {
      setExportingAction(null);
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Export Failed',
        message: 'Could not generate PDF statement.',
        confirmText: 'OK',
        onConfirm: closePopup,
      });
      return;
    }

    const saveResult = await savePDFToPhoneFolder(result.filePath, result.fileName);
    setExportingAction(null);

    if (saveResult.success) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      showPopup({
        title: 'Report Saved',
        message: `Folder: "${saveResult.folderName}"\nFile: ${result.fileName}`,
        confirmText: 'Open PDF',
        cancelText: 'Done',
        onCancel: () => {
          closePopup();
          router.back();
        },
        onConfirm: async () => {
          closePopup();
          await sharePDFFile(result.filePath, result.fileName);
          router.back();
        },
      });
    } else if (saveResult.error && saveResult.error !== 'No folder selected.') {
      showPopup({
        title: 'Save Failed',
        message: saveResult.error,
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const handleShareViaApps = async () => {
    if (!reportStats.hasAnySelectedData) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      return;
    }

    setExportingAction('share');
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);

    const result = await exportSpendingToPDF(preparePDFData());
    setExportingAction(null);

    if (result && result.filePath) {
      await sharePDFFile(result.filePath, result.fileName);
    } else {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      showPopup({
        title: 'Export Failed',
        message: 'Could not generate PDF statement.',
        confirmText: 'OK',
        onConfirm: closePopup,
      });
    }
  };

  const allSelected = selectedSections.length === ALL_SECTIONS.length;

  return (
    <SafeAreaView style={styles.container}>
      <AmbientBackground />

      <View style={styles.header}>
        <TouchableOpacity onPress={() => router.back()} style={styles.closeBtn}>
          <Ionicons name="close" size={24} color={colors.text.secondary} />
        </TouchableOpacity>
        <Text style={styles.title}>Export PDF Report</Text>
        <View style={{ width: 36 }} />
      </View>

      <ScrollView style={{ flex: 1 }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <View style={styles.sectionHeaderRow}>
          <Text style={styles.sectionLabel}>1. REPORT SECTIONS</Text>
          <TouchableOpacity style={styles.selectAllPill} onPress={toggleSelectAll} activeOpacity={0.75}>
            <Ionicons
              name={allSelected ? 'checkmark-done' : 'layers-outline'}
              size={13}
              color={colors.accent.blue}
            />
            <Text style={styles.selectAllText}>{allSelected ? 'All Selected' : 'Select All'}</Text>
          </TouchableOpacity>
        </View>

        <View style={styles.rangeGrid}>
          {SECTION_OPTIONS.map((sec) => {
            const isSelected = selectedSections.includes(sec.key);
            return (
              <TouchableOpacity
                key={sec.key}
                style={[
                  styles.sectionCard,
                  isSelected && {
                    borderColor: sec.color,
                    backgroundColor: isDark ? `${sec.color}1A` : `${sec.color}10`,
                  },
                ]}
                onPress={() => toggleSection(sec.key)}
                activeOpacity={0.75}
              >
                <View style={styles.sectionCardTop}>
                  <View style={[styles.sectionIconBox, { backgroundColor: `${sec.color}1C` }]}>
                    <Ionicons name={sec.icon} size={17} color={sec.color} />
                  </View>
                  <Ionicons
                    name={isSelected ? 'checkbox' : 'square-outline'}
                    size={19}
                    color={isSelected ? sec.color : colors.text.muted}
                  />
                </View>
                <Text style={styles.sectionCardTitle}>{sec.label}</Text>
                <Text style={styles.sectionCardDesc} numberOfLines={1}>
                  {sec.desc}
                </Text>
              </TouchableOpacity>
            );
          })}
        </View>

        <Text style={styles.sectionLabel}>2. TIME RANGE</Text>
        <View style={styles.rangeGrid}>
          {RANGE_OPTIONS.map((option) => {
            const isActive = selectedRange === option.key;
            return (
              <TouchableOpacity
                key={option.key}
                style={[styles.rangeCard, isActive && styles.rangeCardActive]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setSelectedRange(option.key);
                }}
                activeOpacity={0.7}
              >
                <Ionicons
                  name={option.icon}
                  size={18}
                  color={isActive ? colors.accent.blue : colors.text.secondary}
                />
                <Text style={[styles.rangeLabel, isActive && styles.rangeLabelActive]}>
                  {option.label}
                </Text>
              </TouchableOpacity>
            );
          })}
        </View>

        {selectedRange === 'custom' && (
          <View style={styles.customDateContainer}>
            <TouchableOpacity
              style={styles.dateSelector}
              onPress={() => setShowStartDatePicker(true)}
              activeOpacity={0.7}
            >
              <View style={styles.dateSelectorIconWrap}>
                <Ionicons name="calendar-outline" size={16} color={colors.accent.blue} />
              </View>
              <View style={{ flex: 1 }}>
                <Text style={styles.dateSelectorLabel}>Start Date</Text>
                <Text style={styles.dateSelectorValue}>
                  {startDate.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })}
                </Text>
              </View>
            </TouchableOpacity>

            <TouchableOpacity
              style={styles.dateSelector}
              onPress={() => setShowEndDatePicker(true)}
              activeOpacity={0.7}
            >
              <View style={styles.dateSelectorIconWrap}>
                <Ionicons name="calendar-outline" size={16} color={colors.accent.blue} />
              </View>
              <View style={{ flex: 1 }}>
                <Text style={styles.dateSelectorLabel}>End Date</Text>
                <Text style={styles.dateSelectorValue}>
                  {endDate.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })}
                </Text>
              </View>
            </TouchableOpacity>
          </View>
        )}

        <Text style={styles.sectionLabel}>3. DOCUMENT THEME</Text>
        <View style={styles.themeRow}>
          {THEME_OPTIONS.map((option) => {
            const isActive = pdfTheme === option.key;
            return (
              <TouchableOpacity
                key={option.key}
                style={[
                  styles.themeCard,
                  isActive && { borderColor: option.activeColor, borderWidth: 1.5 },
                ]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setPdfTheme(option.key);
                }}
                activeOpacity={0.75}
              >
                <View style={[styles.themeSwatch, { backgroundColor: option.swatch }]}>
                  {isActive && <Ionicons name="checkmark" size={13} color={option.activeColor} />}
                </View>
                <Text
                  style={[
                    styles.themeLabel,
                    isActive && { color: option.activeColor, fontWeight: '700' },
                  ]}
                  numberOfLines={1}
                >
                  {option.label}
                </Text>
              </TouchableOpacity>
            );
          })}
        </View>

        <Text style={styles.sectionLabel}>4. STORAGE DESTINATION</Text>
        <View style={styles.folderCard}>
          <View style={styles.folderIconWrap}>
            <Ionicons name="folder-outline" size={19} color={colors.accent.green} />
          </View>
          <View style={{ flex: 1 }}>
            <Text style={styles.folderTitle}>Device Save Location</Text>
            <Text style={styles.folderSubtitle} numberOfLines={1}>
              {publicFolder.name ? `Linked: ${publicFolder.name}` : 'Select folder when saving'}
            </Text>
          </View>
          {Platform.OS === 'android' && (
            <TouchableOpacity onPress={handlePickFolder} style={styles.changeFolderBtn}>
              <Text style={styles.changeFolderText}>
                {publicFolder.name ? 'Change' : 'Select'}
              </Text>
            </TouchableOpacity>
          )}
        </View>

        <Text style={styles.sectionLabel}>5. REPORT SUMMARY PREVIEW</Text>
        <View style={styles.previewCard}>
          <View style={styles.previewHeader}>
            <Ionicons name="document-text-outline" size={19} color={colors.accent.blue} />
            <Text style={styles.previewTitle}>
              {allSelected ? 'Complete Financial Report' : `${selectedSections.length} Section Report`}
            </Text>
            <Text style={styles.previewRangeText}>{reportStats.label}</Text>
          </View>

          <View style={styles.previewDivider} />

          <View style={styles.previewMetricsList}>
            {selectedSections.includes('spending') && (
              <View style={styles.previewMetricRow}>
                <Text style={styles.previewMetricLabel}>
                  Spending ({reportStats.spending.entries.length} items)
                </Text>
                <Text style={styles.previewMetricVal}>
                  {formatCurrency(reportStats.spending.totalAmount, currencyCode)}
                </Text>
              </View>
            )}
            {selectedSections.includes('banking') && (
              <View style={styles.previewMetricRow}>
                <Text style={styles.previewMetricLabel}>
                  Banking ({reportStats.banking.accounts.length} accts · {reportStats.banking.transactions.length} txs)
                </Text>
                <Text style={[styles.previewMetricVal, { color: colors.accent.blue }]}>
                  {formatCurrency(reportStats.banking.totalLiquidBalance, currencyCode)}
                </Text>
              </View>
            )}
            {selectedSections.includes('debtsCredits') && (
              <View style={styles.previewMetricRow}>
                <Text style={styles.previewMetricLabel}>
                  Debts / Lent ({reportStats.debtsCredits.debts.length} / {reportStats.debtsCredits.credits.length})
                </Text>
                <Text style={[styles.previewMetricVal, { color: colors.accent.amber }]}>
                  {formatCurrency(reportStats.debtsCredits.totalOpenDebts, currencyCode)} /{' '}
                  {formatCurrency(reportStats.debtsCredits.totalOpenCredits, currencyCode)}
                </Text>
              </View>
            )}
            {selectedSections.includes('subscriptions') && (
              <View style={styles.previewMetricRow}>
                <Text style={styles.previewMetricLabel}>
                  Subscriptions ({reportStats.subscriptions.activeCount} active)
                </Text>
                <Text style={[styles.previewMetricVal, { color: colors.accent.purple }]}>
                  {formatCurrency(reportStats.subscriptions.monthlyRunRate, currencyCode)}/mo
                </Text>
              </View>
            )}
          </View>

          {!reportStats.hasAnySelectedData && (
            <View style={styles.emptyWarning}>
              <Ionicons name="alert-circle-outline" size={16} color={colors.accent.red} />
              <Text style={styles.emptyWarningText}>
                No records found in the selected sections and date range.
              </Text>
            </View>
          )}
        </View>

        <View style={styles.btnContainer}>
          <GlassButton
            title={exportingAction === 'save' ? '' : 'Save PDF to Phone'}
            onPress={handleSaveToDevice}
            size="large"
            disabled={!reportStats.hasAnySelectedData || exportingAction !== null}
          >
            {exportingAction === 'save' && <ActivityIndicator color="#FFF" size="small" />}
          </GlassButton>

          <GlassButton
            title={exportingAction === 'share' ? '' : 'Share PDF'}
            variant="secondary"
            onPress={handleShareViaApps}
            size="large"
            disabled={!reportStats.hasAnySelectedData || exportingAction !== null}
          >
            {exportingAction === 'share' && <ActivityIndicator color="#FFF" size="small" />}
          </GlassButton>

          <GlassButton
            title="Cancel"
            variant="ghost"
            onPress={() => router.back()}
            size="large"
            disabled={exportingAction !== null}
          />
        </View>
      </ScrollView>

      <AppDatePicker
        visible={showStartDatePicker}
        date={startDate}
        maximumDate={endDate}
        onConfirm={(d) => {
          setShowStartDatePicker(false);
          setStartDate(d);
        }}
        onCancel={() => setShowStartDatePicker(false)}
      />

      <AppDatePicker
        visible={showEndDatePicker}
        date={endDate}
        minimumDate={startDate}
        maximumDate={new Date()}
        onConfirm={(d) => {
          setShowEndDatePicker(false);
          setEndDate(d);
        }}
        onCancel={() => setShowEndDatePicker(false)}
      />

      <AppPopup
        visible={!!popupConfig}
        title={popupConfig?.title || ''}
        message={popupConfig?.message || ''}
        icon={popupConfig?.icon}
        iconColor={popupConfig?.iconColor}
        cancelText={popupConfig?.cancelText}
        confirmText={popupConfig?.confirmText || 'OK'}
        isDestructive={popupConfig?.isDestructive}
        onCancel={popupConfig?.onCancel}
        onConfirm={popupConfig?.onConfirm || closePopup}
      />
    </SafeAreaView>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: {
      flex: 1,
      backgroundColor: colors.background.primary,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingHorizontal: 16,
      paddingTop: 8,
      paddingBottom: 8,
    },
    closeBtn: {
      width: 36,
      height: 36,
      borderRadius: 18,
      backgroundColor: colors.glass.card,
      justifyContent: 'center',
      alignItems: 'center',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    title: {
      color: colors.text.primary,
      fontSize: 18,
      fontWeight: '800',
    },
    content: {
      paddingHorizontal: 16,
      paddingBottom: 42,
    },
    sectionHeaderRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginTop: 14,
      marginBottom: 10,
    },
    sectionLabel: {
      fontSize: 11,
      fontWeight: '800',
      color: colors.text.secondary,
      textTransform: 'uppercase',
      letterSpacing: 0.9,
      marginTop: 18,
      marginBottom: 10,
    },
    selectAllPill: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 4,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.12)' : 'rgba(2, 132, 199, 0.08)',
    },
    selectAllText: {
      color: colors.accent.blue,
      fontSize: 11,
      fontWeight: '700',
    },
    rangeGrid: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      gap: 8,
    },
    sectionCard: {
      flexBasis: '46%',
      flexGrow: 1,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderWidth: 1,
      borderRadius: 14,
      padding: 12,
    },
    sectionCardTop: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginBottom: 8,
    },
    sectionIconBox: {
      width: 32,
      height: 32,
      borderRadius: 9,
      justifyContent: 'center',
      alignItems: 'center',
    },
    sectionCardTitle: {
      color: colors.text.primary,
      fontSize: 14,
      fontWeight: '700',
    },
    sectionCardDesc: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '500',
      marginTop: 2,
    },
    rangeCard: {
      flexBasis: '46%',
      flexGrow: 1,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderWidth: 1,
      borderRadius: 12,
      padding: 12,
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    rangeCardActive: {
      borderColor: colors.accent.blue,
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.14)' : 'rgba(2, 132, 199, 0.08)',
    },
    rangeLabel: {
      fontSize: 13,
      fontWeight: '600',
      color: colors.text.secondary,
      flexShrink: 1,
    },
    rangeLabelActive: {
      color: colors.accent.blue,
      fontWeight: '700',
    },
    customDateContainer: {
      flexDirection: 'row',
      gap: 10,
      marginTop: 10,
    },
    dateSelector: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderWidth: 1,
      borderRadius: 12,
      padding: 10,
      gap: 8,
    },
    dateSelectorIconWrap: {
      width: 32,
      height: 32,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.14)' : 'rgba(2, 132, 199, 0.08)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    dateSelectorLabel: {
      fontSize: 10,
      fontWeight: '700',
      color: colors.text.muted,
      textTransform: 'uppercase',
    },
    dateSelectorValue: {
      fontSize: 12,
      fontWeight: '700',
      color: colors.text.primary,
      marginTop: 2,
    },
    themeRow: {
      flexDirection: 'row',
      gap: 8,
    },
    themeCard: {
      flex: 1,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderWidth: 1,
      borderRadius: 12,
      paddingVertical: 11,
      paddingHorizontal: 8,
      alignItems: 'center',
      gap: 7,
    },
    themeSwatch: {
      width: 26,
      height: 26,
      borderRadius: 13,
      borderWidth: 1,
      borderColor: '#64748B',
      justifyContent: 'center',
      alignItems: 'center',
    },
    themeLabel: {
      fontSize: 11,
      fontWeight: '600',
      color: colors.text.secondary,
    },
    folderCard: {
      flexDirection: 'row',
      alignItems: 'center',
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderWidth: 1,
      borderRadius: 12,
      padding: 12,
      gap: 12,
    },
    folderIconWrap: {
      width: 36,
      height: 36,
      borderRadius: 10,
      backgroundColor: 'rgba(16, 185, 129, 0.14)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    folderTitle: {
      fontSize: 13,
      fontWeight: '700',
      color: colors.text.primary,
    },
    folderSubtitle: {
      fontSize: 11,
      color: colors.text.muted,
      marginTop: 2,
    },
    changeFolderBtn: {
      paddingHorizontal: 10,
      paddingVertical: 6,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.08)' : '#F1F5F9',
    },
    changeFolderText: {
      fontSize: 11,
      fontWeight: '700',
      color: colors.accent.blue,
    },
    previewCard: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderWidth: 1,
      borderRadius: 14,
      padding: 14,
    },
    previewHeader: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    previewTitle: {
      fontSize: 14,
      fontWeight: '700',
      color: colors.text.primary,
      flex: 1,
    },
    previewRangeText: {
      fontSize: 11,
      fontWeight: '700',
      color: colors.text.muted,
    },
    previewDivider: {
      height: 1,
      backgroundColor: isDark ? 'rgba(255,255,255,0.08)' : '#E2E8F0',
      marginVertical: 11,
    },
    previewMetricsList: {
      gap: 8,
    },
    previewMetricRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 8,
    },
    previewMetricLabel: {
      fontSize: 12,
      fontWeight: '600',
      color: colors.text.secondary,
    },
    previewMetricVal: {
      fontSize: 13,
      fontWeight: '700',
      color: colors.text.primary,
    },
    emptyWarning: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      backgroundColor: isDark ? 'rgba(239, 68, 68, 0.12)' : 'rgba(239, 68, 68, 0.08)',
      borderRadius: 10,
      padding: 10,
      marginTop: 12,
    },
    emptyWarningText: {
      fontSize: 12,
      color: colors.accent.red,
      fontWeight: '600',
      flex: 1,
    },
    btnContainer: {
      marginTop: 22,
      gap: 10,
    },
  });
