import { useTheme } from '../../hooks/useTheme';
import React, { useState, useMemo, useCallback } from 'react';
import { 
  View, Text, StyleSheet, FlatList, TouchableOpacity, RefreshControl, ScrollView, Animated
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useRouter, useFocusEffect } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { TabScreenContainer } from '../../components/TabScreenContainer';

import { DebtCard } from '../../components/DebtCard';
import { CreditCard } from '../../components/CreditCard';
import { EmptyState } from '../../components/EmptyState';
import { SwipeableRow } from '../../components/SwipeableRow';
import { AmbientBackground } from '../../components/AmbientBackground';
import { AppPopup } from '../../components/AppPopup';
import { SearchBar } from '../../components/SearchBar';
import { SkeletonLoader } from '../../components/SkeletonLoader';
import { Confetti } from '../../components/Confetti';
import { SortFilterSheet, SortOption } from '../../components/SortFilterSheet';
import { SettlementCardModal } from '../../components/SettlementCardModal';
import { PersonLedgerCard } from '../../components/owed/PersonLedgerCard';
import { useDebts, Debt } from '../../hooks/useDebts';
import { useCredits, Credit } from '../../hooks/useCredits';
import { useDailySpending } from '../../hooks/useDailySpending';
import { useCurrency } from '../../hooks/useCurrency';
import { formatCurrency } from '../../utils/dateHelpers';
import { buildPersonLedgers, PersonLedgerSummary } from '../../utils/personLedger';
import { FloatingTopHeader } from '../../components/FloatingTopHeader';

const entryFilterOptions = [
  { key: 'all', label: 'All' },
  { key: 'pending', label: 'Pending' },
  { key: 'paid', label: 'Paid' },
];

const peopleFilterOptions = [
  { key: 'all', label: 'All People' },
  { key: 'get', label: 'You Get' },
  { key: 'give', label: 'You Give' },
  { key: 'settled', label: 'Settled' },
];

const sortOptions: SortOption[] = [
  { id: 'date_desc', label: 'Newest First', icon: 'time-outline' },
  { id: 'date_asc', label: 'Oldest First', icon: 'time-outline' },
  { id: 'amount_desc', label: 'Amount: High to Low', icon: 'trending-down-outline' },
  { id: 'amount_asc', label: 'Amount: Low to High', icon: 'trending-up-outline' },
  { id: 'name_asc', label: 'Name: A to Z', icon: 'text-outline' },
];

export default function OwedScreen() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  
  const [viewMode, setViewMode] = useState<'people' | 'borrowed' | 'lent'>('people');

  const { debts, isLoaded: debtsLoaded, deleteDebt, markDebtAsPaid, getTotalPendingAmount: getDebtPending, getRemainingAmount: getDebtRemaining, refresh: refreshDebts } = useDebts();
  const { credits, isLoaded: creditsLoaded, deleteCredit, markCreditAsReturned, getTotalPendingAmount: getCreditPending, refresh: refreshCredits } = useCredits();
  const { addEntry: addSpendingEntry } = useDailySpending();
  const { currencyCode, convertAmount, refresh: refreshCurrency } = useCurrency();

  const isLoaded = debtsLoaded && creditsLoaded;
  const [filter, setFilter] = useState('all');
  const [peopleFilter, setPeopleFilter] = useState('all');
  const [refreshing, setRefreshing] = useState(false);
  const [deleteId, setDeleteId] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [showConfetti, setShowConfetti] = useState(false);
  const [showSortSheet, setShowSortSheet] = useState(false);
  const [sortBy, setSortBy] = useState('date_desc');
  const [shareItem, setShareItem] = useState<{ item: any; type: 'borrowed' | 'lent' } | null>(null);
  const [pendingSpendingDebt, setPendingSpendingDebt] = useState<Debt | null>(null);

  const data = viewMode === 'borrowed' ? debts : credits;
  const accentColor =
    viewMode === 'borrowed'
      ? isDark
        ? '#FB7185'
        : '#E11D48'
      : viewMode === 'lent'
      ? isDark
        ? colors.accent.blue
        : '#0284C7'
      : colors.accent.green;

  const personLedgers = useMemo(
    () => buildPersonLedgers(debts, credits, (amt, cur) => convertAmount(amt, cur)),
    [debts, credits, convertAmount]
  );

  const filteredPersonLedgers = useMemo(() => {
    let result = [...personLedgers];
    if (peopleFilter === 'get') {
      result = result.filter((p) => p.netBalance > 0);
    } else if (peopleFilter === 'give') {
      result = result.filter((p) => p.netBalance < 0);
    } else if (peopleFilter === 'settled') {
      result = result.filter((p) => p.netBalance === 0);
    }

    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      result = result.filter(
        (p) =>
          p.displayName.toLowerCase().includes(q) ||
          (p.phoneNumber && p.phoneNumber.includes(q))
      );
    }

    result.sort((a, b) => {
      switch (sortBy) {
        case 'amount_desc':
          return Math.abs(b.netBalance) - Math.abs(a.netBalance);
        case 'amount_asc':
          return Math.abs(a.netBalance) - Math.abs(b.netBalance);
        case 'name_asc':
          return a.displayName.localeCompare(b.displayName);
        case 'date_asc':
          return new Date(a.lastActivityAt).getTime() - new Date(b.lastActivityAt).getTime();
        case 'date_desc':
        default:
          return new Date(b.lastActivityAt).getTime() - new Date(a.lastActivityAt).getTime();
      }
    });

    return result;
  }, [personLedgers, peopleFilter, searchQuery, sortBy]);

  const peopleTotals = useMemo(() => {
    let totalGet = 0;
    let totalGive = 0;
    for (const p of personLedgers) {
      if (p.netBalance > 0) totalGet += p.netBalance;
      else if (p.netBalance < 0) totalGive += Math.abs(p.netBalance);
    }
    return {
      totalGet,
      totalGive,
      net: totalGet - totalGive,
    };
  }, [personLedgers]);

  const filteredData = useMemo(() => {
    let result = [...data];

    // Apply filter
    if (filter === 'pending') {
      result = result.filter((d: any) => viewMode === 'borrowed' ? !d.isPaid : !d.isReturned);
    } else if (filter === 'paid') {
      result = result.filter((d: any) => viewMode === 'borrowed' ? d.isPaid : d.isReturned);
    }

    // Apply search
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      result = result.filter((d: any) =>
        d.personName.toLowerCase().includes(q) ||
        (d.purpose && d.purpose.toLowerCase().includes(q)) ||
        (d.notes && d.notes.toLowerCase().includes(q)) ||
        (d.phoneNumber && d.phoneNumber.includes(q))
      );
    }

    // Apply Sort
    result.sort((a: any, b: any) => {
      switch (sortBy) {
        case 'amount_desc': return b.amount - a.amount;
        case 'amount_asc': return a.amount - b.amount;
        case 'name_asc': return a.personName.localeCompare(b.personName);
        case 'date_asc': {
            const dateA = new Date(a.takenDate || a.lentDate).getTime();
            const dateB = new Date(b.takenDate || b.lentDate).getTime();
            return dateA - dateB;
        }
        case 'date_desc':
        default: {
            const dateA = new Date(a.takenDate || a.lentDate).getTime();
            const dateB = new Date(b.takenDate || b.lentDate).getTime();
            return dateB - dateA;
        }
      }
    });

    return result;
  }, [data, filter, searchQuery, sortBy, viewMode]);

  const totalPending = viewMode === 'borrowed' 
    ? getDebtPending(convertAmount) 
    : getCreditPending(convertAmount);

  const onRefresh = useCallback(async () => {
    setRefreshing(true);
    await Promise.all([refreshDebts(), refreshCredits(), refreshCurrency()]);
    setRefreshing(false);
  }, [refreshDebts, refreshCredits, refreshCurrency]);

  useFocusEffect(
    useCallback(() => {
      refreshDebts();
      refreshCredits();
      refreshCurrency();
    }, [refreshDebts, refreshCredits, refreshCurrency])
  );

  const handleAddPress = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    router.push(viewMode === 'borrowed' ? '/modals/add-debt' : '/modals/add-credit');
  };

  const handleTogglePaid = (id: string) => {
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    if (viewMode === 'borrowed') {
      const itemToShare = debts.find(d => d.id === id);
      markDebtAsPaid(id);
      setShowConfetti(true);
      if (itemToShare) {
        const settledDebt: Debt = {
          ...itemToShare,
          isPaid: true,
          paidDate: new Date().toISOString(),
        };
        setPendingSpendingDebt(settledDebt);
      }
    } else {
      markCreditAsReturned(id);
      const itemToShare = credits.find(c => c.id === id);
      setShowConfetti(true);
      if (itemToShare) {
        setShareItem({
          item: {
            ...itemToShare,
            isReturned: true,
            returnedDate: new Date().toISOString(),
          },
          type: 'lent',
        });
      }
    }
  };

  const handleConfirmSpendingLog = () => {
    if (pendingSpendingDebt) {
      const remainingAmt = getDebtRemaining(pendingSpendingDebt);
      const logAmount = remainingAmt > 0 ? remainingAmt : pendingSpendingDebt.amount;
      addSpendingEntry({
        title: `Repaid debt: ${pendingSpendingDebt.personName}`,
        amount: logAmount,
        currency: pendingSpendingDebt.currency,
        category: 'Debt & EMI',
        spentAt: new Date().toISOString(),
        notes: pendingSpendingDebt.purpose ? `Purpose: ${pendingSpendingDebt.purpose}` : undefined,
      });
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      const itemToShare = pendingSpendingDebt;
      setPendingSpendingDebt(null);
      setShareItem({
        item: itemToShare,
        type: 'borrowed',
      });
    }
  };

  const handleSkipSpendingLog = () => {
    if (pendingSpendingDebt) {
      const itemToShare = pendingSpendingDebt;
      setPendingSpendingDebt(null);
      setShareItem({
        item: itemToShare,
        type: 'borrowed',
      });
    }
  };

  const handleEdit = (item: any) => {
    router.push({
      pathname: viewMode === 'borrowed' ? '/modals/edit-debt' : '/modals/edit-credit',
      params: { id: item.id },
    });
  };

  const handleDelete = (id: string) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    setDeleteId(id);
  };

  const confirmDelete = () => {
    if (deleteId) {
      if (viewMode === 'borrowed') deleteDebt(deleteId);
      else deleteCredit(deleteId);
      setDeleteId(null);
    }
  };

  const renderItem = ({ item }: { item: any }) => (
    <SwipeableRow
      onEdit={() => handleEdit(item)}
      onDelete={() => handleDelete(item.id)}
    >
      {viewMode === 'borrowed' ? (
        <DebtCard 
          debt={item} 
          onTogglePaid={handleTogglePaid}
          onPress={() => handleEdit(item)}
          onDelete={() => handleDelete(item.id)}
          onSharePress={(d) => setShareItem({ item: d, type: 'borrowed' })}
        />
      ) : (
        <CreditCard 
          credit={item} 
          onMarkReturned={handleTogglePaid}
          onPress={() => handleEdit(item)}
          onDelete={() => handleDelete(item.id)}
          onSharePress={(c) => setShareItem({ item: c, type: 'lent' })}
        />
      )}
    </SwipeableRow>
  );

  const renderHeader = () => {
    const activeFilterOpts = viewMode === 'people' ? peopleFilterOptions : entryFilterOptions;
    const activeFilterVal = viewMode === 'people' ? peopleFilter : filter;

    return (
      <>
        <View style={styles.segmentedWrapper}>
          <TouchableOpacity
            style={[styles.segment, viewMode === 'people' && styles.segmentActivePeople]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setViewMode('people');
            }}
          >
            <Ionicons name="people" size={16} color={viewMode === 'people' ? '#fff' : colors.text.tertiary} />
            <Text style={[styles.segmentText, viewMode === 'people' && styles.segmentTextActive]}>People</Text>
          </TouchableOpacity>
          <TouchableOpacity 
            style={[styles.segment, viewMode === 'borrowed' && styles.segmentActiveBorrowed]} 
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setViewMode('borrowed');
            }}
          >
            <Ionicons name="arrow-down-circle" size={16} color={viewMode === 'borrowed' ? '#fff' : colors.text.tertiary} />
            <Text style={[styles.segmentText, viewMode === 'borrowed' && styles.segmentTextActive]}>Borrowed</Text>
          </TouchableOpacity>
          <TouchableOpacity 
            style={[styles.segment, viewMode === 'lent' && styles.segmentActiveLent]} 
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setViewMode('lent');
            }}
          >
            <Ionicons name="arrow-up-circle" size={16} color={viewMode === 'lent' ? '#fff' : colors.text.tertiary} />
            <Text style={[styles.segmentText, viewMode === 'lent' && styles.segmentTextActive]}>Lent</Text>
          </TouchableOpacity>
        </View>

        {viewMode === 'people' ? (
          <View style={[styles.summaryCard, { borderColor: `${colors.accent.green}35` }]}>
            <View style={styles.summaryTop}>
              <Text style={styles.summaryLabel}>Net Party Position</Text>
              <View style={[styles.pendingBadge, { backgroundColor: `${colors.accent.green}18` }]}>
                <Text style={[styles.pendingBadgeText, { color: colors.accent.green }]}>
                  {personLedgers.length} contacts
                </Text>
              </View>
            </View>
            <Text
              style={[
                styles.summaryAmount,
                { color: peopleTotals.net >= 0 ? colors.accent.green : colors.accent.red },
              ]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.65}
            >
              {peopleTotals.net >= 0 ? '+' : '-'}
              {formatCurrency(Math.abs(peopleTotals.net), currencyCode)}
            </Text>
            <View style={styles.peopleSplitRow}>
              <View style={styles.peopleSplitCol}>
                <Text style={styles.peopleSplitLabel}>You'll Get</Text>
                <Text style={[styles.peopleSplitVal, { color: colors.accent.green }]} numberOfLines={1}>
                  {formatCurrency(peopleTotals.totalGet, currencyCode)}
                </Text>
              </View>
              <View style={styles.peopleSplitDivider} />
              <View style={styles.peopleSplitCol}>
                <Text style={styles.peopleSplitLabel}>You'll Give</Text>
                <Text style={[styles.peopleSplitVal, { color: colors.accent.red }]} numberOfLines={1}>
                  {formatCurrency(peopleTotals.totalGive, currencyCode)}
                </Text>
              </View>
            </View>
          </View>
        ) : (
          <View style={[
            styles.summaryCard, 
            { 
              borderColor: viewMode === 'borrowed' 
                ? (isDark ? 'rgba(251,113,133,0.35)' : 'rgba(225,29,72,0.25)') 
                : (isDark ? 'rgba(79,195,247,0.35)' : 'rgba(2,132,199,0.25)') 
            }
          ]}>
            <View style={styles.summaryTop}>
              <Text style={styles.summaryLabel}>{viewMode === 'borrowed' ? 'Total to Pay' : 'Total to Collect'}</Text>
              <View style={[
                styles.pendingBadge, 
                { 
                  backgroundColor: viewMode === 'borrowed' 
                    ? (isDark ? 'rgba(251,113,133,0.15)' : '#FFE4E6') 
                    : (isDark ? 'rgba(79,195,247,0.15)' : '#E0F2FE') 
                }
              ]}>
                <Text style={[styles.pendingBadgeText, { color: accentColor }]}>
                  {data.filter((d: any) => viewMode === 'borrowed' ? !d.isPaid : !d.isReturned).length} pending
                </Text>
              </View>
            </View>
            <Text style={[styles.summaryAmount, { color: accentColor }]}>
              {formatCurrency(totalPending, currencyCode)}
            </Text>
          </View>
        )}

        <SearchBar
          value={searchQuery}
          onChangeText={setSearchQuery}
          placeholder={viewMode === 'people' ? 'Search contact or phone...' : `Search ${viewMode}...`}
          accentColor={accentColor}
        />

        <View style={styles.filterRow}>
          <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.filterScroll}>
            {activeFilterOpts.map((opt) => (
              <TouchableOpacity
                key={opt.key}
                style={[styles.filterPill, activeFilterVal === opt.key && { backgroundColor: `${accentColor}15`, borderColor: `${accentColor}40` }]}
                onPress={() => {
                  if (viewMode === 'people') setPeopleFilter(opt.key);
                  else setFilter(opt.key);
                }}
              >
                <Text style={[styles.filterText, activeFilterVal === opt.key && { color: accentColor, fontWeight: '700' }]}>
                  {opt.label}
                </Text>
              </TouchableOpacity>
            ))}
          </ScrollView>
          <TouchableOpacity 
            style={styles.sortBtn} 
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowSortSheet(true);
            }}
          >
            <Ionicons name="swap-vertical" size={18} color={colors.text.secondary} />
            <Text style={styles.sortBtnText}>Sort</Text>
          </TouchableOpacity>
        </View>
      </>
    );
  };

  const renderPersonCard = ({ item }: { item: PersonLedgerSummary }) => (
    <PersonLedgerCard
      ledger={item}
      currencyCode={currencyCode}
      onPress={() => {
        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
        router.push({
          pathname: '/modals/person-ledger',
          params: { personKey: item.personKey, fallbackName: item.displayName },
        });
      }}
    />
  );

  const activeListData: any[] = viewMode === 'people' ? filteredPersonLedgers : filteredData;
  const isDefaultEmpty =
    viewMode === 'people'
      ? personLedgers.length === 0 && !searchQuery
      : filteredData.length === 0 && !searchQuery;

  return (
    <TabScreenContainer style={styles.container}>
      <AmbientBackground />
      <Confetti visible={showConfetti} onComplete={() => setShowConfetti(false)} />
      
      <FloatingTopHeader
        title="Ledger"
        subtitle={
          viewMode === 'people'
            ? 'People & Running Passbook'
            : viewMode === 'borrowed'
            ? 'Debts & Borrowed'
            : 'Credits & Owed'
        }
        rightActions={
          <TouchableOpacity style={styles.iconButton} onPress={() => router.push('/modals/settings')}>
            <Ionicons name="settings-outline" size={19} color={colors.text.tertiary} />
          </TouchableOpacity>
        }
      />

      {!isLoaded ? (
        <SkeletonLoader variant="debts" />
      ) : isDefaultEmpty ? (
        <>
          {renderHeader()}
          <EmptyState
            icon={viewMode === 'borrowed' ? 'wallet-outline' : viewMode === 'lent' ? 'cash-outline' : 'people-outline'}
            title={viewMode === 'people' ? 'No contact ledgers yet' : `No ${viewMode} recorded`}
            subtitle={
              viewMode === 'people'
                ? 'Add a Borrowed or Lent entry to build automatic person passbooks and balance graphs'
                : viewMode === 'borrowed'
                ? 'Track money you owe to people'
                : 'Track money people owe you'
            }
            actionLabel={viewMode === 'lent' ? 'Add Credit' : 'Add Debt'}
            onAction={handleAddPress}
            variant={viewMode === 'lent' ? 'credits' : 'debts'}
          />
        </>
      ) : (
        <FlatList
          data={activeListData}
          renderItem={viewMode === 'people' ? renderPersonCard : renderItem}
          keyExtractor={(item: any) => (viewMode === 'people' ? item.personKey : item.id)}
          ListHeaderComponent={renderHeader}
          contentContainerStyle={styles.listContent}
          refreshControl={
            <RefreshControl
              refreshing={refreshing}
              onRefresh={onRefresh}
              tintColor={accentColor}
            />
          }
          ListEmptyComponent={
            searchQuery ? (
              <View style={styles.noResultsWrap}>
                <Ionicons name="search-outline" size={36} color={colors.text.muted} />
                <Text style={styles.noResultsText}>No results for "{searchQuery}"</Text>
              </View>
            ) : null
          }
        />
      )}

      <AppPopup 
        visible={!!deleteId}
        title={`Delete ${viewMode === 'borrowed' ? 'Debt' : 'Credit'}`}
        message="Are you sure you want to permanently delete this? Action cannot be undone."
        icon="trash-outline"
        iconColor={colors.accent.red}
        cancelText="Cancel"
        confirmText="Delete"
        isDestructive={true}
        onCancel={() => setDeleteId(null)}
        onConfirm={confirmDelete}
      />

      <AppPopup
        visible={!!pendingSpendingDebt}
        title="Log in Daily Spending?"
        message={
          pendingSpendingDebt
            ? `Would you like to record this payment of ${formatCurrency(
                getDebtRemaining(pendingSpendingDebt) > 0
                  ? getDebtRemaining(pendingSpendingDebt)
                  : pendingSpendingDebt.amount,
                pendingSpendingDebt.currency
              )} to ${pendingSpendingDebt.personName} as an expense in Daily Spending?`
            : ''
        }
        icon="wallet-outline"
        iconColor={colors.accent.green}
        cancelText="Skip"
        confirmText="Log Expense"
        onCancel={handleSkipSpendingLog}
        onConfirm={handleConfirmSpendingLog}
      />

      <SortFilterSheet
        visible={showSortSheet}
        onClose={() => setShowSortSheet(false)}
        title="Sort Results"
        options={sortOptions}
        selectedOptionId={sortBy}
        onSelect={setSortBy}
      />

      <SettlementCardModal
        visible={!!shareItem}
        onClose={() => setShareItem(null)}
        item={shareItem?.item}
        type={shareItem?.type}
      />
    </TabScreenContainer>
  );
}

const getStyles = (colors: any, isDark: boolean) => StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.background.primary,
  },
  iconButton: {
    width: 38,
    height: 38,
    borderRadius: 19,
    backgroundColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.05)',
    borderWidth: 1,
    borderColor: isDark ? 'rgba(255, 255, 255, 0.12)' : 'rgba(0, 0, 0, 0.08)',
    justifyContent: 'center',
    alignItems: 'center',
  },
  segmentedWrapper: {
    flexDirection: 'row',
    backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
    padding: 4,
    borderRadius: 16,
    marginHorizontal: 16,
    marginTop: 8,
    marginBottom: 8,
    borderWidth: 1,
    borderColor: isDark ? colors.glass.cardBorder : 'rgba(0, 0, 0, 0.08)',
  },
  segment: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 10,
    borderRadius: 12,
  },
  segmentActivePeople: {
    backgroundColor: isDark ? '#059669' : '#10B981',
  },
  segmentActiveBorrowed: {
    backgroundColor: isDark ? '#F43F5E' : '#E11D48',
  },
  segmentActiveLent: {
    backgroundColor: isDark ? colors.accent.blue : '#0284C7',
  },
  peopleSplitRow: {
    flexDirection: 'row',
    alignItems: 'center',
    marginTop: 12,
    paddingTop: 10,
    borderTopWidth: 1,
    borderColor: isDark ? 'rgba(255,255,255,0.08)' : 'rgba(0,0,0,0.06)',
  },
  peopleSplitCol: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  peopleSplitLabel: {
    color: colors.text.muted,
    fontSize: 11,
    fontWeight: '600',
  },
  peopleSplitVal: {
    fontSize: 15,
    fontWeight: '800',
    fontVariant: ['tabular-nums'],
  },
  peopleSplitDivider: {
    width: 1,
    height: 26,
    backgroundColor: isDark ? 'rgba(255,255,255,0.08)' : 'rgba(0,0,0,0.08)',
    marginHorizontal: 14,
  },
  segmentText: {
    color: isDark ? colors.text.muted : '#64748B',
    fontSize: 14,
    fontWeight: '600',
  },
  segmentTextActive: {
    color: '#fff',
    fontWeight: '700',
  },
  summaryCard: {
    marginHorizontal: 16,
    marginBottom: 12,
    padding: 20,
    borderRadius: 20,
    backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
    borderWidth: 1,
    borderColor: isDark ? colors.glass.cardBorder : 'rgba(0, 0, 0, 0.08)',
    elevation: isDark ? 2 : 3,
    shadowColor: '#000',
    shadowOffset: { width: 0, height: 2 },
    shadowOpacity: isDark ? 0.3 : 0.06,
    shadowRadius: 8,
  },
  summaryTop: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: 8,
  },
  summaryLabel: {
    color: colors.text.tertiary,
    fontSize: 13,
    fontWeight: '500',
    textTransform: 'uppercase',
    letterSpacing: 0.5,
  },
  pendingBadge: {
    paddingHorizontal: 10,
    paddingVertical: 3,
    borderRadius: 12,
  },
  pendingBadgeText: {
    fontSize: 11,
    fontWeight: '600',
  },
  summaryAmount: {
    fontSize: 34,
    fontWeight: '700',
    letterSpacing: -1,
  },
  filterRow: {
    flexDirection: 'row',
    paddingHorizontal: 20,
    gap: 8,
    marginBottom: 12,
  },
  filterPill: {
    paddingHorizontal: 14,
    paddingVertical: 7,
    borderRadius: 20,
    backgroundColor: colors.glass.card,
    borderWidth: 0.5,
    borderColor: colors.glass.buttonSecondary,
  },
  filterText: {
    color: colors.text.muted,
    fontSize: 13,
    fontWeight: '500',
  },
  filterScroll: {
    gap: 8,
  },
  sortBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 20,
    backgroundColor: colors.glass.card,
    borderWidth: 0.5,
    borderColor: colors.glass.buttonSecondary,
    marginLeft: 12,
  },
  sortBtnText: {
    color: colors.text.secondary,
    fontSize: 13,
    fontWeight: '600',
  },
  listContent: {
    paddingTop: 4,
    paddingBottom: 120,
  },
  noResultsWrap: {
    alignItems: 'center',
    paddingTop: 40,
    gap: 12,
  },
  noResultsText: {
    color: colors.text.muted,
    fontSize: 15,
  },
});
