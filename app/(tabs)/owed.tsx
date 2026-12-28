import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  FlatList,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { AmbientBackground } from '../../components/AmbientBackground';
import { AppPopup } from '../../components/AppPopup';
import { Confetti } from '../../components/Confetti';
import { CreditCard } from '../../components/CreditCard';
import { DebtCard } from '../../components/DebtCard';
import { EmptyState } from '../../components/EmptyState';
import { FloatingTopHeader } from '../../components/FloatingTopHeader';
import { GlassPillFilter } from '../../components/GlassPillFilter';
import { SearchBar } from '../../components/SearchBar';
import { SettlementCardModal } from '../../components/SettlementCardModal';
import { SkeletonLoader } from '../../components/SkeletonLoader';
import { SortFilterSheet, SortOption } from '../../components/SortFilterSheet';
import { SwipeableRow } from '../../components/SwipeableRow';
import { TabScreenContainer } from '../../components/TabScreenContainer';
import {
  AddContactPayload,
  AddContactSheet,
} from '../../components/owed/AddContactSheet';
import { PersonLedgerCard } from '../../components/owed/PersonLedgerCard';
import { useCurrency } from '../../hooks/useCurrency';
import { useCredits } from '../../hooks/useCredits';
import { useDailySpending } from '../../hooks/useDailySpending';
import { Debt, useDebts } from '../../hooks/useDebts';
import { useTheme } from '../../hooks/useTheme';
import { formatCurrency } from '../../utils/dateHelpers';
import {
  buildPersonLedgers,
  normalizePersonKey,
  PersonLedgerSummary,
} from '../../utils/personLedger';

const viewModeOptions = [
  { key: 'people', label: 'People' },
  { key: 'borrowed', label: 'Borrowed' },
  { key: 'lent', label: 'Lent' },
];

const entryFilterOptions = [
  { key: 'all', label: 'All' },
  { key: 'pending', label: 'Pending' },
  { key: 'paid', label: 'Paid' },
];

const peopleFilterOptions = [
  { key: 'all', label: 'All' },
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
  const params = useLocalSearchParams<{
    mode?: string;
    filter?: string;
    addContact?: string;
  }>();

  const [viewMode, setViewMode] = useState<'people' | 'borrowed' | 'lent'>('people');
  const [filter, setFilter] = useState('all');
  const [peopleFilter, setPeopleFilter] = useState('all');
  const [refreshing, setRefreshing] = useState(false);
  const [deleteId, setDeleteId] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [showConfetti, setShowConfetti] = useState(false);
  const [showSortSheet, setShowSortSheet] = useState(false);
  const [showAddContact, setShowAddContact] = useState(false);
  const [sortBy, setSortBy] = useState('date_desc');
  const [shareItem, setShareItem] = useState<{ item: any; type: 'borrowed' | 'lent' } | null>(null);
  const [pendingSpendingDebt, setPendingSpendingDebt] = useState<Debt | null>(null);

  const {
    debts,
    rawDebts,
    isLoaded: debtsLoaded,
    addDebt,
    deleteDebt,
    markDebtAsPaid,
    getTotalPendingAmount: getDebtPending,
    getRemainingAmount: getDebtRemaining,
    refresh: refreshDebts,
  } = useDebts();
  const {
    credits,
    rawCredits,
    isLoaded: creditsLoaded,
    addCredit,
    deleteCredit,
    markCreditAsReturned,
    getTotalPendingAmount: getCreditPending,
    refresh: refreshCredits,
  } = useCredits();
  const { addEntry: addSpendingEntry } = useDailySpending();
  const { currencyCode, convertAmount, refresh: refreshCurrency } = useCurrency();

  useEffect(() => {
    if (params.mode === 'people' || params.mode === 'borrowed' || params.mode === 'lent') {
      setViewMode(params.mode);
    }
    if (
      params.filter === 'all' ||
      params.filter === 'get' ||
      params.filter === 'give' ||
      params.filter === 'settled'
    ) {
      setPeopleFilter(params.filter);
    }
    if (params.addContact === '1') {
      setShowAddContact(true);
    }
  }, [params.addContact, params.filter, params.mode]);

  const isLoaded = debtsLoaded && creditsLoaded;
  const data = viewMode === 'borrowed' ? debts : credits;
  const accentColor =
    viewMode === 'borrowed'
      ? colors.accent.red
      : viewMode === 'lent'
      ? colors.accent.blue
      : colors.accent.green;

  const personLedgers = useMemo(
    () => buildPersonLedgers(rawDebts, rawCredits, (amt, cur) => convertAmount(amt, cur)),
    [rawDebts, rawCredits, convertAmount]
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
    let getCount = 0;
    let giveCount = 0;
    for (const p of personLedgers) {
      if (p.netBalance > 0) {
        totalGet += p.netBalance;
        getCount += 1;
      } else if (p.netBalance < 0) {
        totalGive += Math.abs(p.netBalance);
        giveCount += 1;
      }
    }
    return {
      totalGet,
      totalGive,
      getCount,
      giveCount,
      net: totalGet - totalGive,
    };
  }, [personLedgers]);

  const filteredData = useMemo(() => {
    let result = [...data];

    if (filter === 'pending') {
      result = result.filter((d: any) => (viewMode === 'borrowed' ? !d.isPaid : !d.isReturned));
    } else if (filter === 'paid') {
      result = result.filter((d: any) => (viewMode === 'borrowed' ? d.isPaid : d.isReturned));
    }

    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      result = result.filter(
        (d: any) =>
          d.personName.toLowerCase().includes(q) ||
          (d.purpose && d.purpose.toLowerCase().includes(q)) ||
          (d.notes && d.notes.toLowerCase().includes(q)) ||
          (d.phoneNumber && d.phoneNumber.includes(q))
      );
    }

    result.sort((a: any, b: any) => {
      switch (sortBy) {
        case 'amount_desc':
          return b.amount - a.amount;
        case 'amount_asc':
          return a.amount - b.amount;
        case 'name_asc':
          return a.personName.localeCompare(b.personName);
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

  const totalPending =
    viewMode === 'borrowed'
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

  const openPersonLedger = useCallback(
    (personKey: string, fallbackName: string, fallbackPhone?: string) => {
      router.push({
        pathname: '/modals/person-ledger',
        params: {
          personKey,
          fallbackName,
          ...(fallbackPhone ? { fallbackPhone } : {}),
        },
      });
    },
    [router]
  );

  const handleCreateContact = useCallback(
    async (payload: AddContactPayload) => {
      const nowIso = new Date().toISOString();
      const key = normalizePersonKey(payload.personName);

      if (payload.openingDirection && payload.openingAmount && payload.openingAmount > 0) {
        if (payload.openingDirection === 'gave') {
          await addCredit({
            personName: payload.personName,
            phoneNumber: payload.phoneNumber,
            amount: payload.openingAmount,
            currency: currencyCode,
            purpose: payload.openingNote || 'Opening Balance Lent',
            lentDate: nowIso,
            notes: payload.openingNote,
            isReturned: false,
          });
        } else {
          await addDebt({
            personName: payload.personName,
            phoneNumber: payload.phoneNumber,
            amount: payload.openingAmount,
            currency: currencyCode,
            purpose: payload.openingNote || 'Opening Balance Borrowed',
            takenDate: nowIso,
            notes: payload.openingNote,
            isPaid: false,
          });
        }
      }

      openPersonLedger(key, payload.personName, payload.phoneNumber);
    },
    [addCredit, addDebt, currencyCode, openPersonLedger]
  );

  const handleAddPress = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    if (viewMode === 'people') {
      setShowAddContact(true);
      return;
    }
    router.push(viewMode === 'borrowed' ? '/modals/add-debt' : '/modals/add-credit');
  };

  const handleTogglePaid = (id: string) => {
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    if (viewMode === 'borrowed') {
      const itemToShare = debts.find((d) => d.id === id);
      markDebtAsPaid(id);
      setShowConfetti(true);
      if (itemToShare) {
        setPendingSpendingDebt({
          ...itemToShare,
          isPaid: true,
          paidDate: new Date().toISOString(),
        });
      }
    } else {
      markCreditAsReturned(id);
      const itemToShare = credits.find((c) => c.id === id);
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
      setShareItem({ item: itemToShare, type: 'borrowed' });
    }
  };

  const handleSkipSpendingLog = () => {
    if (pendingSpendingDebt) {
      const itemToShare = pendingSpendingDebt;
      setPendingSpendingDebt(null);
      setShareItem({ item: itemToShare, type: 'borrowed' });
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
    <SwipeableRow onEdit={() => handleEdit(item)} onDelete={() => handleDelete(item.id)}>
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
      <View style={styles.headerBlock}>
        <View style={styles.modeSwitchWrap}>
          <GlassPillFilter
            options={viewModeOptions}
            selected={viewMode}
            onSelect={(next) => {
              if (next === 'people' || next === 'borrowed' || next === 'lent') {
                setViewMode(next);
              }
            }}
          />
        </View>

        {viewMode === 'people' ? (
          <View style={[styles.summaryCard, { borderColor: `${colors.accent.green}35` }]}>
            <View style={styles.summaryTop}>
              <Text style={styles.summaryLabel}>Net Party Balance</Text>
              <TouchableOpacity
                style={[styles.addPartyBtn, { borderColor: `${colors.accent.green}44`, backgroundColor: `${colors.accent.green}16` }]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setShowAddContact(true);
                }}
                accessibilityRole="button"
                accessibilityLabel="Add new contact ledger"
              >
                <Ionicons name="person-add-outline" size={13} color={colors.accent.green} />
                <Text style={[styles.addPartyBtnText, { color: colors.accent.green }]}>
                  Add Contact
                </Text>
              </TouchableOpacity>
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
              <TouchableOpacity
                style={[
                  styles.peopleSplitCol,
                  peopleFilter === 'get' && { backgroundColor: `${colors.accent.green}14` },
                ]}
                onPress={() => {
                  Haptics.selectionAsync();
                  setPeopleFilter((prev) => (prev === 'get' ? 'all' : 'get'));
                }}
                accessibilityRole="button"
                accessibilityLabel={`Filter contacts you will get, ${formatCurrency(peopleTotals.totalGet, currencyCode)}`}
              >
                <Text style={styles.peopleSplitLabel}>
                  You'll Get ({peopleTotals.getCount})
                </Text>
                <Text style={[styles.peopleSplitVal, { color: colors.accent.green }]} numberOfLines={1}>
                  {formatCurrency(peopleTotals.totalGet, currencyCode)}
                </Text>
              </TouchableOpacity>

              <View style={styles.peopleSplitDivider} />

              <TouchableOpacity
                style={[
                  styles.peopleSplitCol,
                  peopleFilter === 'give' && { backgroundColor: `${colors.accent.red}14` },
                ]}
                onPress={() => {
                  Haptics.selectionAsync();
                  setPeopleFilter((prev) => (prev === 'give' ? 'all' : 'give'));
                }}
                accessibilityRole="button"
                accessibilityLabel={`Filter contacts you will give, ${formatCurrency(peopleTotals.totalGive, currencyCode)}`}
              >
                <Text style={styles.peopleSplitLabel}>
                  You'll Give ({peopleTotals.giveCount})
                </Text>
                <Text style={[styles.peopleSplitVal, { color: colors.accent.red }]} numberOfLines={1}>
                  {formatCurrency(peopleTotals.totalGive, currencyCode)}
                </Text>
              </TouchableOpacity>
            </View>
          </View>
        ) : (
          <View
            style={[
              styles.summaryCard,
              {
                borderColor: `${accentColor}40`,
              },
            ]}
          >
            <View style={styles.summaryTop}>
              <Text style={styles.summaryLabel}>
                {viewMode === 'borrowed' ? 'Total to Pay' : 'Total to Collect'}
              </Text>
              <View style={[styles.pendingBadge, { backgroundColor: `${accentColor}1A` }]}>
                <Text style={[styles.pendingBadgeText, { color: accentColor }]}>
                  {data.filter((d: any) => (viewMode === 'borrowed' ? !d.isPaid : !d.isReturned)).length}{' '}
                  pending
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
          placeholder={
            viewMode === 'people' ? 'Search contact or phone...' : `Search ${viewMode}...`
          }
          accentColor={accentColor}
        />

        <View style={styles.filterRow}>
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.filterScroll}
          >
            {activeFilterOpts.map((opt) => {
              const active = activeFilterVal === opt.key;
              return (
                <TouchableOpacity
                  key={opt.key}
                  style={[
                    styles.filterPill,
                    active && {
                      backgroundColor: `${accentColor}1A`,
                      borderColor: `${accentColor}55`,
                    },
                  ]}
                  onPress={() => {
                    Haptics.selectionAsync();
                    if (viewMode === 'people') setPeopleFilter(opt.key);
                    else setFilter(opt.key);
                  }}
                  accessibilityRole="tab"
                  accessibilityState={{ selected: active }}
                >
                  <Text
                    style={[
                      styles.filterText,
                      active && { color: accentColor, fontWeight: '700' },
                    ]}
                  >
                    {opt.label}
                  </Text>
                </TouchableOpacity>
              );
            })}
          </ScrollView>
          <TouchableOpacity
            style={styles.sortBtn}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowSortSheet(true);
            }}
            accessibilityRole="button"
            accessibilityLabel="Sort contacts"
          >
            <Ionicons name="swap-vertical" size={16} color={colors.text.secondary} />
            <Text style={styles.sortBtnText}>Sort</Text>
          </TouchableOpacity>
        </View>
      </View>
    );
  };

  const renderPersonCard = ({ item }: { item: PersonLedgerSummary }) => (
    <PersonLedgerCard
      ledger={item}
      currencyCode={currencyCode}
      onPress={() => {
        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
        openPersonLedger(item.personKey, item.displayName, item.phoneNumber);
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
            ? 'Contacts & Running Passbook'
            : viewMode === 'borrowed'
            ? 'Raw Borrowed Entries'
            : 'Raw Lent Entries'
        }
        rightActions={
          <View style={styles.headerActionRow}>
            <TouchableOpacity
              style={styles.iconButton}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                setShowAddContact(true);
              }}
              accessibilityRole="button"
              accessibilityLabel="Add contact"
            >
              <Ionicons name="person-add-outline" size={18} color={colors.accent.green} />
            </TouchableOpacity>
            <TouchableOpacity
              style={styles.iconButton}
              onPress={() => router.push('/modals/settings')}
              accessibilityRole="button"
              accessibilityLabel="Open settings"
            >
              <Ionicons name="settings-outline" size={19} color={colors.text.tertiary} />
            </TouchableOpacity>
          </View>
        }
      />

      {!isLoaded ? (
        <SkeletonLoader variant="debts" />
      ) : isDefaultEmpty ? (
        <ScrollView contentContainerStyle={styles.listContent}>
          {renderHeader()}
          <EmptyState
            icon={
              viewMode === 'borrowed'
                ? 'wallet-outline'
                : viewMode === 'lent'
                ? 'cash-outline'
                : 'people-outline'
            }
            title={viewMode === 'people' ? 'No contact ledgers yet' : `No ${viewMode} recorded`}
            subtitle={
              viewMode === 'people'
                ? 'Add a contact to track You Gave, You Got, balance graph, and exact math'
                : viewMode === 'borrowed'
                ? 'Track money you owe to people'
                : 'Track money people owe you'
            }
            actionLabel={
              viewMode === 'people'
                ? 'Add Contact'
                : viewMode === 'lent'
                ? 'Add Credit'
                : 'Add Debt'
            }
            onAction={handleAddPress}
            variant={viewMode === 'lent' ? 'credits' : 'debts'}
          />
        </ScrollView>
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
            <View style={styles.noResultsWrap}>
              <Ionicons name="search-outline" size={34} color={colors.text.muted} />
              <Text style={styles.noResultsText}>
                {searchQuery
                  ? `No results for "${searchQuery}"`
                  : peopleFilter === 'give'
                  ? 'Nobody you owe right now'
                  : peopleFilter === 'get'
                  ? 'Nobody owes you right now'
                  : 'No settled contacts yet'}
              </Text>
              {viewMode === 'people' && peopleFilter !== 'all' ? (
                <TouchableOpacity
                  style={styles.resetFilterChip}
                  onPress={() => setPeopleFilter('all')}
                  accessibilityRole="button"
                >
                  <Text style={[styles.resetFilterText, { color: colors.accent.blue }]}>
                    Show all contacts
                  </Text>
                </TouchableOpacity>
              ) : null}
            </View>
          }
        />
      )}

      <AddContactSheet
        visible={showAddContact}
        existingLedgers={personLedgers}
        currencyCode={currencyCode}
        onClose={() => setShowAddContact(false)}
        onSelectExisting={(ledger) =>
          openPersonLedger(ledger.personKey, ledger.displayName, ledger.phoneNumber)
        }
        onCreate={handleCreateContact}
      />

      <AppPopup
        visible={Boolean(deleteId)}
        title={`Delete ${viewMode === 'borrowed' ? 'Debt' : 'Credit'}`}
        message="Are you sure you want to permanently delete this? Action cannot be undone."
        icon="trash-outline"
        iconColor={colors.accent.red}
        cancelText="Cancel"
        confirmText="Delete"
        isDestructive
        onCancel={() => setDeleteId(null)}
        onConfirm={confirmDelete}
      />

      <AppPopup
        visible={Boolean(pendingSpendingDebt)}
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
        visible={Boolean(shareItem)}
        onClose={() => setShareItem(null)}
        item={shareItem?.item}
        type={shareItem?.type}
      />
    </TabScreenContainer>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: {
      flex: 1,
      backgroundColor: colors.background.primary,
    },
    headerBlock: {
      gap: 10,
      marginBottom: 4,
    },
    headerActionRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    iconButton: {
      width: 36,
      height: 36,
      borderRadius: 18,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      justifyContent: 'center',
      alignItems: 'center',
    },
    modeSwitchWrap: {
      marginTop: 6,
      alignItems: 'center',
    },
    summaryCard: {
      marginHorizontal: 16,
      paddingHorizontal: 16,
      paddingVertical: 14,
      borderRadius: 18,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 6,
    },
    summaryTop: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      alignItems: 'center',
      gap: 8,
    },
    summaryLabel: {
      color: colors.text.tertiary,
      fontSize: 11,
      fontWeight: '700',
      textTransform: 'uppercase',
      letterSpacing: 0.6,
    },
    addPartyBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 5,
      paddingHorizontal: 9,
      paddingVertical: 4,
      borderRadius: 10,
      borderWidth: 1,
    },
    addPartyBtnText: {
      fontSize: 11,
      fontWeight: '700',
    },
    pendingBadge: {
      paddingHorizontal: 9,
      paddingVertical: 3,
      borderRadius: 10,
    },
    pendingBadgeText: {
      fontSize: 11,
      fontWeight: '700',
    },
    summaryAmount: {
      fontSize: 28,
      fontWeight: '800',
      letterSpacing: -0.7,
      fontVariant: ['tabular-nums'],
    },
    peopleSplitRow: {
      flexDirection: 'row',
      alignItems: 'center',
      marginTop: 4,
      paddingTop: 8,
      borderTopWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    peopleSplitCol: {
      flex: 1,
      minWidth: 0,
      gap: 2,
      paddingVertical: 4,
      paddingHorizontal: 8,
      borderRadius: 10,
    },
    peopleSplitLabel: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '600',
    },
    peopleSplitVal: {
      fontSize: 14,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    peopleSplitDivider: {
      width: 1,
      height: 26,
      backgroundColor: colors.glass.cardBorder,
      marginHorizontal: 6,
    },
    filterRow: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingHorizontal: 16,
      gap: 8,
      marginBottom: 8,
    },
    filterPill: {
      paddingHorizontal: 12,
      paddingVertical: 6,
      borderRadius: 16,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    filterText: {
      color: colors.text.muted,
      fontSize: 12,
      fontWeight: '600',
    },
    filterScroll: {
      gap: 6,
    },
    sortBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 6,
      borderRadius: 16,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    sortBtnText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '600',
    },
    listContent: {
      paddingTop: 2,
      paddingBottom: 120,
    },
    noResultsWrap: {
      alignItems: 'center',
      paddingTop: 36,
      gap: 10,
    },
    noResultsText: {
      color: colors.text.muted,
      fontSize: 14,
      fontWeight: '600',
    },
    resetFilterChip: {
      paddingHorizontal: 12,
      paddingVertical: 6,
      borderRadius: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    resetFilterText: {
      fontSize: 12,
      fontWeight: '700',
    },
  });
