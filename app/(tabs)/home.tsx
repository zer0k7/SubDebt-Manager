import React, { useCallback, useMemo, useState } from 'react';
import {
  View,
  StyleSheet,
  ScrollView,
  RefreshControl,
  useWindowDimensions,
} from 'react-native';
import { useFocusEffect, useRouter } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';

import { TabScreenContainer } from '../../components/TabScreenContainer';
import { ReceiptGalleryModal } from '../../components/ReceiptGalleryModal';
import { WhatsNewModal } from '../../components/WhatsNewModal';
import { SettingsCoachMark } from '../../components/SettingsCoachMark';
import { HomeHeader } from '../../components/home/HomeHeader';
import { HomeHeroCard } from '../../components/home/HomeHeroCard';
import { HomeQuickActions } from '../../components/home/HomeQuickActions';
import { HomeSmartShortcuts } from '../../components/home/HomeSmartShortcuts';
import { HomeCashflowCard } from '../../components/home/HomeCashflowCard';
import { HomeOverviewGrid } from '../../components/home/HomeOverviewGrid';
import {
  HomeAttentionSection,
  HomeUpcomingAlert,
} from '../../components/home/HomeAttentionSection';
import {
  HomeCategoryLimitsCard,
  HomeCategoryProgressItem,
} from '../../components/home/HomeCategoryLimitsCard';
import { HomeToolsHub } from '../../components/home/HomeToolsHub';

import { useTheme } from '../../hooks/useTheme';
import { useDebts } from '../../hooks/useDebts';
import { useCredits } from '../../hooks/useCredits';
import { useSubscriptions } from '../../hooks/useSubscriptions';
import { useDailySpending } from '../../hooks/useDailySpending';
import { useIncome } from '../../hooks/useIncome';
import { useCurrency } from '../../hooks/useCurrency';
import { useBudget } from '../../hooks/useBudget';
import { useWallet } from '../../hooks/useWallet';
import { useSettings } from '../../context/SettingsContext';
import { useNavBarScroll } from '../../context/NavBarScrollContext';
import { getConnection, getProviderDisplayName } from '../../services/cloudBackup';
import { storage } from '../../storage/mmkv';
import { STORAGE_KEYS } from '../../storage/keys';
import { HomeQuickActionId } from '../../constants/home';
import { getHomeLayout } from '../../utils/homeLayout';
import { formatMonthSubtitle, getHomePalette } from '../../utils/homeFormat';
import {
  calculateCashflowForecast,
  detectSubscriptionPriceHikes,
} from '../../utils/cashflowForecast';

export default function DashboardScreen() {
  const { colors, isDark } = useTheme();
  const { onScroll: onNavScroll } = useNavBarScroll();
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: windowWidth, height: windowHeight } = useWindowDimensions();

  const layout = useMemo(
    () => getHomeLayout(windowWidth, windowHeight, insets),
    [windowWidth, windowHeight, insets]
  );
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const monthSubtitle = formatMonthSubtitle(new Date());

  const { currencyCode, convertAmount, refresh: refreshCurrency } = useCurrency();
  const { formatCurrency } = useSettings();

  const [refreshing, setRefreshing] = useState(false);
  const [privacyMode, setPrivacyMode] = useState(false);
  const [showReceiptGallery, setShowReceiptGallery] = useState(false);
  const [showWhatsNew, setShowWhatsNew] = useState(false);
  const [showCoachMark, setShowCoachMark] = useState(false);
  const [dismissedHikes, setDismissedHikes] = useState<string[]>([]);
  const [cloudLabel, setCloudLabel] = useState<string | undefined>(undefined);
  const [cloudAutoEnabled, setCloudAutoEnabled] = useState(true);
  const [localAutoEnabled, setLocalAutoEnabled] = useState(true);
  const [lastBackupIso, setLastBackupIso] = useState<string | undefined>(undefined);

  const { items: walletItems, refresh: refreshWallet } = useWallet();
  const { debts, getTotalPendingAmount: getDebtTotal, refresh: refreshDebts } = useDebts();
  const { credits, getTotalPendingAmount: getCreditTotal, refresh: refreshCredits } = useCredits();
  const { subscriptions, getTotalAmount: getSubTotal, refresh: refreshSubs } = useSubscriptions();
  const { getDailyAverage, getTotalForMonth, refresh: refreshSpending, entries } = useDailySpending();
  const { incomes, getTotalIncomeForMonth, refresh: refreshIncome } = useIncome();
  const { budget, refresh: refreshBudget } = useBudget();

  const loadData = useCallback(async (showSpinner = false) => {
    if (showSpinner) {
      setRefreshing(true);
    }
    try {
      const pMode = await storage.getString(STORAGE_KEYS.PRIVACY_MODE_ENABLED);
      setPrivacyMode(pMode === 'true');

      const seen = await storage.getString(STORAGE_KEYS.WHATS_NEW_SEEN);
      if (seen !== 'true') {
        setShowWhatsNew(true);
      }

      const [conn, cloudAutoRaw, localAutoRaw, lastCloudAt, lastLocalAt] = await Promise.all([
        getConnection(),
        storage.getString(STORAGE_KEYS.CLOUD_AUTO_BACKUP_ENABLED),
        storage.getString(STORAGE_KEYS.AUTO_SNAPSHOT_ENABLED),
        storage.getString(STORAGE_KEYS.CLOUD_BACKUP_LAST_BACKUP_AT),
        storage.getString(STORAGE_KEYS.LAST_BACKUP),
      ]);
      setCloudLabel(conn ? getProviderDisplayName(conn.providerId) : undefined);
      setCloudAutoEnabled(cloudAutoRaw === null ? true : cloudAutoRaw === 'true');
      setLocalAutoEnabled(localAutoRaw === null ? true : localAutoRaw === 'true');
      setLastBackupIso(lastCloudAt || lastLocalAt || undefined);

      const coachSeen = await storage.getString(STORAGE_KEYS.COACH_MARK_SETTINGS_SEEN);
      if (coachSeen !== 'true') {
        const lastTsStr = await storage.getString(STORAGE_KEYS.COACH_MARK_SETTINGS_LAST_TS);
        const lastTimestamp = lastTsStr ? parseInt(lastTsStr, 10) : 0;
        const now = Date.now();
        const oneDayMs = 24 * 60 * 60 * 1000;
        if (now - lastTimestamp >= oneDayMs && Math.random() < 0.45) {
          await storage.set(STORAGE_KEYS.COACH_MARK_SETTINGS_LAST_TS, String(now));
          setTimeout(() => {
            setShowCoachMark(true);
          }, 1200);
        }
      }
    } catch {}

    await Promise.all([
      refreshDebts(),
      refreshCredits(),
      refreshSubs(),
      refreshSpending(),
      refreshIncome(),
      refreshCurrency(),
      refreshBudget(),
      refreshWallet(),
    ]);
    setRefreshing(false);
  }, [
    refreshDebts,
    refreshCredits,
    refreshSubs,
    refreshSpending,
    refreshIncome,
    refreshCurrency,
    refreshBudget,
    refreshWallet,
  ]);

  useFocusEffect(
    useCallback(() => {
      loadData(false);
    }, [loadData])
  );

  const togglePrivacyMode = useCallback(async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const next = !privacyMode;
    setPrivacyMode(next);
    await storage.set(STORAGE_KEYS.PRIVACY_MODE_ENABLED, String(next));
  }, [privacyMode]);

  const dismissWhatsNew = useCallback(async () => {
    setShowWhatsNew(false);
    await storage.set(STORAGE_KEYS.WHATS_NEW_SEEN, 'true');
  }, []);

  const handleOpenSettings = useCallback(async () => {
    if (showCoachMark) {
      setShowCoachMark(false);
      try {
        await storage.set(STORAGE_KEYS.COACH_MARK_SETTINGS_SEEN, 'true');
      } catch {}
    }
    router.push('/modals/settings');
  }, [showCoachMark, router]);

  const handleQuickAction = useCallback(
    (id: HomeQuickActionId) => {
      switch (id) {
        case 'spend':
          router.push('/modals/add-spending');
          break;
        case 'income':
          router.push('/modals/add-income');
          break;
        case 'ledger':
          router.push({ pathname: '/(tabs)/owed', params: { mode: 'people', filter: 'all' } } as any);
          break;
        case 'sub':
          router.push('/modals/add-subscription');
          break;
        case 'receipts':
          setShowReceiptGallery(true);
          break;
      }
    },
    [router]
  );

  const handleOpenDebts = useCallback(() => {
    router.push({ pathname: '/(tabs)/owed', params: { mode: 'people', filter: 'give' } } as any);
  }, [router]);

  const handleOpenCredits = useCallback(() => {
    router.push({ pathname: '/(tabs)/owed', params: { mode: 'people', filter: 'get' } } as any);
  }, [router]);

  const handlePressUpcoming = useCallback(
    (item: HomeUpcomingAlert) => {
      if (item.type === 'debt') handleOpenDebts();
      else router.push('/(tabs)/subscriptions');
    },
    [handleOpenDebts, router]
  );

  const totalDebt = useMemo(() => getDebtTotal(), [getDebtTotal]);
  const totalCredit = useMemo(() => getCreditTotal(), [getCreditTotal]);
  const totalSubs = useMemo(() => getSubTotal(), [getSubTotal]);
  const monthlySpending = useMemo(() => getTotalForMonth(new Date()), [getTotalForMonth]);
  const monthlyIncome = useMemo(() => getTotalIncomeForMonth(new Date()), [getTotalIncomeForMonth]);
  const dailyAvg = useMemo(() => getDailyAverage(), [getDailyAverage]);

  const pendingDebtsCount = useMemo(() => debts.filter((d) => !d.isPaid).length, [debts]);
  const pendingCreditsCount = useMemo(() => credits.filter((c) => !c.isReturned).length, [credits]);
  const activeSubsCount = useMemo(() => subscriptions.filter((s) => s.isActive).length, [subscriptions]);

  const netPosition = totalCredit - totalDebt;
  const totalMonthlyOutflow = monthlySpending + totalSubs;
  const netMonthlySavings = monthlyIncome - totalMonthlyOutflow;
  const savingsRate =
    monthlyIncome > 0
      ? Math.max(0, Math.min(100, Math.round((netMonthlySavings / monthlyIncome) * 100)))
      : 0;

  const cashflowForecast = useMemo(
    () =>
      calculateCashflowForecast(entries, subscriptions, debts, incomes, totalCredit, (amt, curr) =>
        convertAmount(amt, curr)
      ),
    [entries, subscriptions, debts, incomes, totalCredit, convertAmount]
  );

  const priceHikeAlerts = useMemo(() => {
    const raw = detectSubscriptionPriceHikes(subscriptions, entries);
    return raw.filter((h) => !dismissedHikes.includes(h.subscriptionId));
  }, [subscriptions, entries, dismissedHikes]);

  const upcomingAlerts = useMemo<HomeUpcomingAlert[]>(() => {
    const now = new Date();
    const next7Days = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000);
    const alerts: HomeUpcomingAlert[] = [];

    subscriptions
      .filter((s) => s.isActive && s.expiryDate)
      .forEach((s) => {
        const d = new Date(s.expiryDate);
        if (d >= now && d <= next7Days) {
          const daysLeft = Math.ceil((d.getTime() - now.getTime()) / (1000 * 60 * 60 * 24));
          alerts.push({
            id: `sub-${s.id}`,
            title: s.name,
            subtitle: daysLeft === 0 ? 'Renews today' : `Renews in ${daysLeft} day${daysLeft > 1 ? 's' : ''}`,
            amount: convertAmount(s.amount, s.currency),
            type: 'sub',
          });
        }
      });

    debts
      .filter((d) => !d.isPaid && d.dueDate)
      .forEach((d) => {
        const due = new Date(d.dueDate!);
        if (due >= now && due <= next7Days) {
          const daysLeft = Math.ceil((due.getTime() - now.getTime()) / (1000 * 60 * 60 * 24));
          alerts.push({
            id: `debt-${d.id}`,
            title: d.personName,
            subtitle: daysLeft === 0 ? 'Due today' : `Due in ${daysLeft} day${daysLeft > 1 ? 's' : ''}`,
            amount: convertAmount(d.amount, d.currency),
            type: 'debt',
          });
        }
      });

    return alerts.slice(0, 3);
  }, [subscriptions, debts, convertAmount]);

  const categoryProgress = useMemo<HomeCategoryProgressItem[]>(() => {
    if (!budget.categoryLimits || Object.keys(budget.categoryLimits).length === 0) return [];
    const now = new Date();
    const currentMonthEntries = entries.filter((e) => {
      const d = new Date(e.spentAt);
      return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear();
    });

    return Object.entries(budget.categoryLimits)
      .map(([cat, limit]) => {
        if (!limit || limit <= 0) return null;
        const spending = currentMonthEntries
          .filter((e) => e.category?.toLowerCase() === cat.toLowerCase())
          .reduce((sum, e) => sum + convertAmount(e.amount, e.currency), 0);
        const pct = Math.min(100, Math.round((spending / limit) * 100));
        return { category: cat, limit, spending, pct };
      })
      .filter((item): item is HomeCategoryProgressItem => item !== null)
      .sort((a, b) => b.pct - a.pct);
  }, [budget.categoryLimits, entries, convertAmount]);

  const formatValue = useCallback(
    (val: number) => (privacyMode ? '••••••' : formatCurrency(val, currencyCode)),
    [privacyMode, formatCurrency, currencyCode]
  );

  const needsBackupDot = !(Boolean(cloudLabel && cloudAutoEnabled) || localAutoEnabled);
  const hasAttention = priceHikeAlerts.length > 0 || upcomingAlerts.length > 0;
  const hasCategoryLimits = categoryProgress.length > 0;

  const headerNode = (
    <HomeHeader
      subtitle={monthSubtitle}
      palette={palette}
      privacyMode={privacyMode}
      needsBackupDot={needsBackupDot}
      isCompact={layout.isCompactPhone}
      onTogglePrivacy={togglePrivacyMode}
      onOpenSettings={handleOpenSettings}
    />
  );

  const heroNode = (
    <HomeHeroCard
      palette={palette}
      netPosition={netPosition}
      totalCredit={totalCredit}
      totalDebt={totalDebt}
      monthlySpending={monthlySpending}
      budgetAmount={budget.amount}
      amountSize={layout.heroAmountSize}
      isCompact={layout.isCompactPhone}
      privacyMode={privacyMode}
      formatValue={formatValue}
      onPressCredits={handleOpenCredits}
      onPressDebts={handleOpenDebts}
      onPressBudget={() => router.push('/(tabs)/spending')}
    />
  );

  const quickActionsNode = (
    <HomeQuickActions
      palette={palette}
      isCompact={layout.isCompactPhone}
      horizontal={layout.quickActionHorizontal}
      gap={layout.gridGap}
      onAction={handleQuickAction}
    />
  );

  const shortcutsNode = (
    <HomeSmartShortcuts
      palette={palette}
      walletCount={walletItems.length}
      cloudProviderLabel={cloudLabel}
      cloudAutoEnabled={cloudAutoEnabled}
      localAutoEnabled={localAutoEnabled}
      lastBackupIso={lastBackupIso}
      isCompact={layout.isCompactPhone}
      gap={layout.gridGap}
      onOpenWallet={() => router.push('/modals/wallet')}
      onOpenSettings={handleOpenSettings}
    />
  );

  const cashflowNode = (
    <HomeCashflowCard
      palette={palette}
      monthlyIncome={monthlyIncome}
      totalMonthlyOutflow={totalMonthlyOutflow}
      netMonthlySavings={netMonthlySavings}
      savingsRate={savingsRate}
      dailyBurnRate={cashflowForecast.dailyBurnRate}
      projected30DayOutflow={cashflowForecast.projected30DayOutflow}
      daysRunway={cashflowForecast.daysRunway}
      isCompact={layout.isCompactPhone}
      formatValue={formatValue}
      onOpenSnapshot={() => router.push('/modals/financial-snapshot')}
      onAddIncome={() => router.push('/modals/add-income')}
    />
  );

  const overviewNode = (
    <HomeOverviewGrid
      palette={palette}
      totalDebt={totalDebt}
      pendingDebtsCount={pendingDebtsCount}
      totalCredit={totalCredit}
      pendingCreditsCount={pendingCreditsCount}
      totalSubs={totalSubs}
      activeSubsCount={activeSubsCount}
      monthlySpending={monthlySpending}
      dailyAvg={dailyAvg}
      privacyMode={privacyMode}
      isCompact={layout.isCompactPhone}
      gap={layout.gridGap}
      formatValue={formatValue}
      onPressDebts={handleOpenDebts}
      onPressCredits={handleOpenCredits}
      onPressSubs={() => router.push('/(tabs)/subscriptions')}
      onPressSpending={() => router.push('/(tabs)/spending')}
    />
  );

  const attentionNode = hasAttention ? (
    <HomeAttentionSection
      palette={palette}
      priceHikes={priceHikeAlerts}
      upcomingAlerts={upcomingAlerts}
      isCompact={layout.isCompactPhone}
      formatValue={formatValue}
      onDismissHikes={() =>
        setDismissedHikes((prev) =>
          Array.from(new Set([...prev, ...priceHikeAlerts.map((h) => h.subscriptionId)]))
        )
      }
      onPressAlert={handlePressUpcoming}
    />
  ) : null;

  const categoryNode = hasCategoryLimits ? (
    <HomeCategoryLimitsCard
      palette={palette}
      items={categoryProgress}
      isCompact={layout.isCompactPhone}
      formatValue={formatValue}
    />
  ) : null;

  const toolsNode = (
    <HomeToolsHub
      palette={palette}
      initialCardWidth={layout.toolCardWidth}
      initialColumns={layout.toolsColumns}
      gap={layout.gridGap}
      isCompact={layout.isCompactPhone}
      onPressTool={(tool) => router.push(tool.route as any)}
    />
  );

  const coachRightOffset =
    layout.rightSafePadding +
    Math.floor(
      Math.max(
        0,
        windowWidth - layout.leftSafePadding - layout.rightSafePadding - layout.effectiveWidth
      ) / 2
    );

  return (
    <TabScreenContainer style={[styles.container, { backgroundColor: palette.bg }]}>
      <SettingsCoachMark
        visible={showCoachMark}
        onDismiss={() => setShowCoachMark(false)}
        onPressSettings={handleOpenSettings}
        topOffset={insets.top + 58}
        rightOffset={coachRightOffset}
      />

      <ScrollView
        onScroll={onNavScroll}
        scrollEventThrottle={16}
        showsVerticalScrollIndicator={false}
        contentContainerStyle={{
          paddingLeft: layout.leftSafePadding,
          paddingRight: layout.rightSafePadding,
          paddingTop: 6,
          paddingBottom: layout.bottomScrollPadding,
          alignItems: 'center',
        }}
        refreshControl={
          <RefreshControl
            refreshing={refreshing}
            onRefresh={() => loadData(true)}
            tintColor={palette.accent}
            colors={[palette.accent]}
          />
        }
      >
        <View
          style={[
            styles.innerWrap,
            {
              gap: layout.sectionGap,
              maxWidth: layout.maxContentWidth,
            },
          ]}
        >
          {headerNode}

          {layout.isTabletLandscape ? (
            <View style={[styles.twoColRow, { gap: layout.sectionGap }]}>
              <View style={[styles.leftCol, { gap: layout.sectionGap }]}>
                {heroNode}
                {quickActionsNode}
                {shortcutsNode}
                {overviewNode}
              </View>
              <View style={[styles.rightCol, { gap: layout.sectionGap }]}>
                {cashflowNode}
                {attentionNode}
                {categoryNode}
                {toolsNode}
              </View>
            </View>
          ) : layout.isTabletPortrait || layout.isPhoneLandscape ? (
            <>
              {heroNode}
              {quickActionsNode}
              {shortcutsNode}
              <View style={[styles.twoColRow, { gap: layout.sectionGap }]}>
                <View style={styles.equalCol}>{cashflowNode}</View>
                <View style={styles.equalCol}>{overviewNode}</View>
              </View>
              {(hasAttention || hasCategoryLimits) && (
                <View style={[styles.twoColRow, { gap: layout.sectionGap }]}>
                  {hasAttention && <View style={styles.equalCol}>{attentionNode}</View>}
                  {hasCategoryLimits && <View style={styles.equalCol}>{categoryNode}</View>}
                </View>
              )}
              {toolsNode}
            </>
          ) : (
            <>
              {heroNode}
              {quickActionsNode}
              {shortcutsNode}
              {cashflowNode}
              {overviewNode}
              {attentionNode}
              {categoryNode}
              {toolsNode}
            </>
          )}
        </View>
      </ScrollView>

      <ReceiptGalleryModal
        visible={showReceiptGallery}
        onClose={() => setShowReceiptGallery(false)}
        entries={entries}
      />

      <WhatsNewModal
        visible={showWhatsNew}
        onDismiss={dismissWhatsNew}
      />
    </TabScreenContainer>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  innerWrap: {
    width: '100%',
  },
  twoColRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
  },
  leftCol: {
    flex: 5,
    minWidth: 0,
  },
  rightCol: {
    flex: 7,
    minWidth: 0,
  },
  equalCol: {
    flex: 1,
    minWidth: 0,
  },
});
