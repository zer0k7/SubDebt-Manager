import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  FlatList,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  useWindowDimensions,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { AppPopup } from '../../components/AppPopup';
import { Confetti } from '../../components/Confetti';
import { CreditCard } from '../../components/CreditCard';
import { DebtCard } from '../../components/DebtCard';
import { EmptyState } from '../../components/EmptyState';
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
import { HOME_LAYOUT_BREAKPOINTS } from '../../constants/home';
import { FLOATING_NAV_METRICS, getFloatingNavBottom } from '../../constants/navigation';
import { useNavBarScroll } from '../../context/NavBarScrollContext';
import { useCurrency } from '../../hooks/useCurrency';
import { useCredits } from '../../hooks/useCredits';
import { useDailySpending } from '../../hooks/useDailySpending';
import { Debt, useDebts } from '../../hooks/useDebts';
import { useTheme } from '../../hooks/useTheme';
import { formatCurrency } from '../../utils/dateHelpers';
import { getHomePalette } from '../../utils/homeFormat';
import {
  buildPersonLedgers,
  normalizePersonKey,
  PersonLedgerSummary,
} from '../../utils/personLedger';

const VIEW_MODE_OPTIONS = [
  { key: 'people', label: 'People' },
  { key: 'borrowed', label: 'Borrowed' },
  { key: 'lent', label: 'Lent' },
];

const ENTRY_FILTER_OPTIONS = [
  { key: 'all', label: 'All' },
  { key: 'pending', label: 'Pending' },
  { key: 'paid', label: 'Paid' },
];

const PEOPLE_FILTER_OPTIONS = [
  { key: 'all', label: 'All' },
  { key: 'get', label: 'You get' },
  { key: 'give', label: 'You give' },
  { key: 'settled', label: 'Settled' },
];

const SORT_OPTIONS: SortOption[] = [
  { id: 'date_desc', label: 'Newest First', icon: 'time-outline' },
  { id: 'date_asc', label: 'Oldest First', icon: 'time-outline' },
  { id: 'amount_desc', label: 'Amount: High to Low', icon: 'trending-down-outline' },
  { id: 'amount_asc', label: 'Amount: Low to High', icon: 'trending-up-outline' },
  { id: 'name_asc', label: 'Name: A to Z', icon: 'text-outline' },
];

export default function OwedScreen() {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const { onScroll: onNavScroll } = useNavBarScroll();
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: windowWidth, height: windowHeight } = useWindowDimensions();

  const isLandscape = windowWidth > windowHeight;
  const isCompact = !isLandscape && windowWidth <= HOME_LAYOUT_BREAKPOINTS.compactPhoneMax;
  const isTabletLandscape = isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletLandscapeMin;
  const isTabletPortrait = !isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletPortraitMin;
  const sidePad = isTabletLandscape ? 28 : isTabletPortrait ? 24 : isCompact ? 14 : 16;
  const leftSafePad = Math.max(sidePad, insets.left + 12);
  const rightSafePad = Math.max(sidePad, insets.right + 12);
  const maxWidth = isTabletLandscape ? 920 : isTabletPortrait ? 780 : undefined;
  const bottomPad = getFloatingNavBottom(insets.bottom) + FLOATING_NAV_METRICS.height + 34;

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
      ? palette.neg
      : viewMode === 'lent'
      ? palette.accent
      : palette.pos;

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
    return { totalGet, totalGive, getCount, giveCount, net: totalGet - totalGive };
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
        case 'date_asc':
          return (
            new Date(a.takenDate || a.lentDate).getTime() -
            new Date(b.takenDate || b.lentDate).getTime()
          );
        case 'date_desc':
        default:
          return (
            new Date(b.takenDate || b.lentDate).getTime() -
            new Date(a.takenDate || a.lentDate).getTime()
          );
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

  const centeredWrapStyle = {
    width: '100%' as const,
    maxWidth,
    alignSelf: 'center' as const,
    paddingLeft: leftSafePad,
    paddingRight: rightSafePad,
  };

  const renderHeader = () => {
    const activeFilterOpts = viewMode === 'people' ? PEOPLE_FILTER_OPTIONS : ENTRY_FILTER_OPTIONS;
    const activeFilterVal = viewMode === 'people' ? peopleFilter : filter;

    return (
      <View style={[centeredWrapStyle, styles.headerBlock]}>
        <View style={styles.titleRow}>
          <View style={styles.titleMeta}>
            <Text style={[styles.pageTitle, { color: colors.text.primary }]}>Ledger</Text>
            <Text style={[styles.pageSubtitle, { color: colors.text.muted }]} numberOfLines={1}>
              {viewMode === 'people'
                ? `${personLedgers.length} ${personLedgers.length === 1 ? 'contact' : 'contacts'}`
                : viewMode === 'borrowed'
                ? 'Borrowed entries'
                : 'Lent entries'}
            </Text>
          </View>

          <View style={styles.headerActions}>
            <TouchableOpacity
              style={[styles.iconBtn, { backgroundColor: palette.surface, borderColor: palette.border }]}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                setShowAddContact(true);
              }}
              accessibilityRole="button"
              accessibilityLabel="Add contact"
            >
              <Ionicons name="person-add-outline" size={17} color={palette.accent} />
            </TouchableOpacity>
            <TouchableOpacity
              style={[styles.iconBtn, { backgroundColor: palette.surface, borderColor: palette.border }]}
              onPress={() => router.push('/modals/settings')}
              accessibilityRole="button"
              accessibilityLabel="Open settings"
            >
              <Ionicons name="settings-outline" size={18} color={colors.text.secondary} />
            </TouchableOpacity>
          </View>
        </View>

        <GlassPillFilter
          options={VIEW_MODE_OPTIONS}
          selected={viewMode}
          fullWidth
          onSelect={(next) => {
            if (next === 'people' || next === 'borrowed' || next === 'lent') {
              setViewMode(next);
            }
          }}
        />

        {viewMode === 'people' ? (
          <View
            style={[
              styles.summaryCard,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <View style={styles.summaryTop}>
              <Text style={[styles.summaryLabel, { color: colors.text.muted }]}>
                Net balance
              </Text>
              <TouchableOpacity
                style={[styles.addBtn, { backgroundColor: palette.accentSoft }]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setShowAddContact(true);
                }}
                activeOpacity={0.78}
              >
                <Ionicons name="add" size={14} color={palette.accent} />
                <Text style={[styles.addBtnText, { color: palette.accent }]}>Contact</Text>
              </TouchableOpacity>
            </View>

            <Text
              style={[
                styles.summaryAmount,
                { color: peopleTotals.net >= 0 ? palette.pos : palette.neg },
              ]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.62}
            >
              {peopleTotals.net >= 0 ? '+' : '−'}
              {formatCurrency(Math.abs(peopleTotals.net), currencyCode)}
            </Text>

            <View style={[styles.splitRow, { borderTopColor: palette.divider }]}>
              <TouchableOpacity
                style={[
                  styles.splitCell,
                  peopleFilter === 'get' && { backgroundColor: palette.posBg },
                ]}
                onPress={() => {
                  Haptics.selectionAsync();
                  setPeopleFilter((prev) => (prev === 'get' ? 'all' : 'get'));
                }}
                activeOpacity={0.75}
              >
                <Text style={[styles.splitLabel, { color: colors.text.muted }]}>
                  You&apos;ll get ({peopleTotals.getCount})
                </Text>
                <Text
                  style={[styles.splitVal, { color: palette.pos }]}
                  numberOfLines={1}
                  adjustsFontSizeToFit
                  minimumFontScale={0.72}
                >
                  {formatCurrency(peopleTotals.totalGet, currencyCode)}
                </Text>
              </TouchableOpacity>

              <View style={[styles.splitDivider, { backgroundColor: palette.divider }]} />

              <TouchableOpacity
                style={[
                  styles.splitCell,
                  peopleFilter === 'give' && { backgroundColor: palette.negBg },
                ]}
                onPress={() => {
                  Haptics.selectionAsync();
                  setPeopleFilter((prev) => (prev === 'give' ? 'all' : 'give'));
                }}
                activeOpacity={0.75}
              >
                <Text style={[styles.splitLabel, { color: colors.text.muted }]}>
                  You&apos;ll give ({peopleTotals.giveCount})
                </Text>
                <Text
                  style={[styles.splitVal, { color: palette.neg }]}
                  numberOfLines={1}
                  adjustsFontSizeToFit
                  minimumFontScale={0.72}
                >
                  {formatCurrency(peopleTotals.totalGive, currencyCode)}
                </Text>
              </TouchableOpacity>
            </View>
          </View>
        ) : (
          <View
            style={[
              styles.summaryCard,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <View style={styles.summaryTop}>
              <Text style={[styles.summaryLabel, { color: colors.text.muted }]}>
                {viewMode === 'borrowed' ? 'Total to pay' : 'Total to collect'}
              </Text>
              <View style={[styles.countPill, { backgroundColor: palette.surfaceMuted }]}>
                <Text style={[styles.countPillText, { color: accentColor }]}>
                  {
                    data.filter((d: any) =>
                      viewMode === 'borrowed' ? !d.isPaid : !d.isReturned
                    ).length
                  }{' '}
                  pending
                </Text>
              </View>
            </View>
            <Text
              style={[styles.summaryAmount, { color: accentColor }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.62}
            >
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
          noMargin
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
                    styles.filterChip,
                    {
                      backgroundColor: active ? palette.accentSoft : palette.surface,
                      borderColor: active ? 'transparent' : palette.border,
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
                      {
                        color: active ? palette.accent : colors.text.secondary,
                        fontWeight: active ? '700' : '600',
                      },
                    ]}
                  >
                    {opt.label}
                  </Text>
                </TouchableOpacity>
              );
            })}
          </ScrollView>

          <TouchableOpacity
            style={[styles.sortBtn, { backgroundColor: palette.surface, borderColor: palette.border }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowSortSheet(true);
            }}
            accessibilityRole="button"
            accessibilityLabel="Sort"
          >
            <Ionicons name="swap-vertical" size={15} color={colors.text.secondary} />
            <Text style={[styles.sortText, { color: colors.text.secondary }]}>Sort</Text>
          </TouchableOpacity>
        </View>
      </View>
    );
  };

  const renderPersonCard = ({ item }: { item: PersonLedgerSummary }) => (
    <View style={centeredWrapStyle}>
      <PersonLedgerCard
        ledger={item}
        currencyCode={currencyCode}
        compact={isCompact}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          openPersonLedger(item.personKey, item.displayName, item.phoneNumber);
        }}
      />
    </View>
  );

  const renderRawItem = ({ item }: { item: any }) => (
    <View
      style={{
        width: '100%',
        maxWidth,
        alignSelf: 'center',
      }}
    >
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
    </View>
  );

  const activeListData: any[] = viewMode === 'people' ? filteredPersonLedgers : filteredData;
  const isDefaultEmpty =
    viewMode === 'people'
      ? personLedgers.length === 0 && !searchQuery
      : filteredData.length === 0 && !searchQuery;

  return (
    <TabScreenContainer style={[styles.container, { backgroundColor: palette.bg }]}>
      <Confetti visible={showConfetti} onComplete={() => setShowConfetti(false)} />

      {!isLoaded ? (
        <SkeletonLoader variant="debts" />
      ) : isDefaultEmpty ? (
        <ScrollView
          onScroll={onNavScroll}
          scrollEventThrottle={16}
          contentContainerStyle={{ paddingTop: 6, paddingBottom: bottomPad }}
          showsVerticalScrollIndicator={false}
        >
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
                ? 'Add a contact to track money given, received, and running balance'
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
          onScroll={onNavScroll}
          scrollEventThrottle={16}
          renderItem={viewMode === 'people' ? renderPersonCard : renderRawItem}
          keyExtractor={(item: any) => (viewMode === 'people' ? item.personKey : item.id)}
          ListHeaderComponent={renderHeader}
          contentContainerStyle={{ paddingTop: 6, paddingBottom: bottomPad }}
          showsVerticalScrollIndicator={false}
          refreshControl={
            <RefreshControl
              refreshing={refreshing}
              onRefresh={onRefresh}
              tintColor={accentColor}
              colors={[accentColor]}
            />
          }
          ListEmptyComponent={
            <View style={styles.noResults}>
              <Ionicons name="search-outline" size={28} color={colors.text.muted} />
              <Text style={[styles.noResultsText, { color: colors.text.muted }]}>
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
                  style={[styles.resetChip, { backgroundColor: palette.accentSoft }]}
                  onPress={() => setPeopleFilter('all')}
                  accessibilityRole="button"
                >
                  <Text style={[styles.resetText, { color: palette.accent }]}>Show all</Text>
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
        iconColor={palette.neg}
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
            ? `Record this payment of ${formatCurrency(
                getDebtRemaining(pendingSpendingDebt) > 0
                  ? getDebtRemaining(pendingSpendingDebt)
                  : pendingSpendingDebt.amount,
                pendingSpendingDebt.currency
              )} to ${pendingSpendingDebt.personName} as an expense?`
            : ''
        }
        icon="wallet-outline"
        iconColor={palette.pos}
        cancelText="Skip"
        confirmText="Log Expense"
        onCancel={handleSkipSpendingLog}
        onConfirm={handleConfirmSpendingLog}
      />

      <SortFilterSheet
        visible={showSortSheet}
        onClose={() => setShowSortSheet(false)}
        title="Sort Results"
        options={SORT_OPTIONS}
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

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  headerBlock: {
    gap: 10,
    marginBottom: 10,
  },
  titleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
    paddingTop: 4,
  },
  titleMeta: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  pageTitle: {
    fontSize: 26,
    fontWeight: '800',
    letterSpacing: -0.5,
  },
  pageSubtitle: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  headerActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    flexShrink: 0,
  },
  iconBtn: {
    width: 38,
    height: 38,
    borderRadius: 19,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  summaryCard: {
    borderRadius: 20,
    borderWidth: 1,
    paddingHorizontal: 16,
    paddingVertical: 14,
    gap: 6,
  },
  summaryTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  summaryLabel: {
    fontSize: 12.5,
    fontWeight: '600',
  },
  addBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 999,
  },
  addBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  countPill: {
    paddingHorizontal: 9,
    paddingVertical: 3,
    borderRadius: 999,
  },
  countPillText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  summaryAmount: {
    fontSize: 30,
    fontWeight: '800',
    letterSpacing: -0.7,
    fontVariant: ['tabular-nums'],
  },
  splitRow: {
    flexDirection: 'row',
    alignItems: 'center',
    marginTop: 4,
    paddingTop: 10,
    borderTopWidth: 1,
    gap: 6,
  },
  splitCell: {
    flex: 1,
    minWidth: 0,
    paddingVertical: 5,
    paddingHorizontal: 8,
    borderRadius: 10,
    gap: 2,
  },
  splitLabel: {
    fontSize: 11.5,
    fontWeight: '500',
  },
  splitVal: {
    fontSize: 14.5,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  splitDivider: {
    width: 1,
    height: 26,
  },
  filterRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  filterScroll: {
    gap: 6,
  },
  filterChip: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 999,
    borderWidth: 1,
  },
  filterText: {
    fontSize: 12,
  },
  sortBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 999,
    borderWidth: 1,
    flexShrink: 0,
  },
  sortText: {
    fontSize: 12,
    fontWeight: '600',
  },
  noResults: {
    alignItems: 'center',
    paddingTop: 36,
    gap: 8,
  },
  noResultsText: {
    fontSize: 13.5,
    fontWeight: '600',
  },
  resetChip: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 999,
  },
  resetText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
});
