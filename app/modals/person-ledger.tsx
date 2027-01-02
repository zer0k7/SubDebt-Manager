import React, { useCallback, useMemo, useState } from 'react';
import {
  Linking,
  ScrollView,
  Share,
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
import { AppDatePicker } from '../../components/AppDatePicker';
import { Confetti } from '../../components/Confetti';
import { GlassPillFilter } from '../../components/GlassPillFilter';
import { PersonLedgerChart } from '../../components/owed/PersonLedgerChart';
import {
  QuickEntrySubmitPayload,
  QuickLedgerEntrySheet,
} from '../../components/owed/QuickLedgerEntrySheet';
import { getCurrencyByCode } from '../../constants/currencies';
import { HOME_LAYOUT_BREAKPOINTS } from '../../constants/home';
import { useSettings } from '../../context/SettingsContext';
import { useCredits } from '../../hooks/useCredits';
import { useCurrency } from '../../hooks/useCurrency';
import { useDailySpending } from '../../hooks/useDailySpending';
import { useDebts } from '../../hooks/useDebts';
import { useTheme } from '../../hooks/useTheme';
import { getAvatarColor, hexToRgba } from '../../utils/colorHelpers';
import { getHomePalette } from '../../utils/homeFormat';
import {
  buildPersonLedgers,
  LedgerDirection,
  normalizePersonKey,
  PersonLedgerEvent,
} from '../../utils/personLedger';
import { getCalendarDateFromMs, getDeviceTimeZone, toDateKey } from '../../utils/notificationDate';

const TIMELINE_FILTERS = [
  { key: 'all', label: 'All' },
  { key: 'gave', label: 'Gave' },
  { key: 'got', label: 'Got' },
];

export default function PersonLedgerScreen() {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: windowWidth, height: windowHeight } = useWindowDimensions();

  const isLandscape = windowWidth > windowHeight;
  const isTabletLandscape = isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletLandscapeMin;
  const isTabletPortrait = !isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletPortraitMin;
  const sidePad = isTabletLandscape ? 28 : isTabletPortrait ? 24 : 16;
  const leftSafePad = Math.max(sidePad, insets.left + 12);
  const rightSafePad = Math.max(sidePad, insets.right + 12);
  const maxWidth = isTabletLandscape ? 1140 : isTabletPortrait ? 780 : undefined;

  const { personKey, fallbackName, fallbackPhone } = useLocalSearchParams<{
    personKey: string;
    fallbackName?: string;
    fallbackPhone?: string;
  }>();

  const {
    rawDebts,
    addDebt,
    updateDebt,
    settlePersonDebtsFifo,
    refresh: refreshDebts,
  } = useDebts();
  const {
    rawCredits,
    addCredit,
    updateCredit,
    settlePersonCreditsFifo,
    refresh: refreshCredits,
  } = useCredits();
  const { addEntry: addSpendingEntry } = useDailySpending();
  const { currencyCode, convertAmount, refresh: refreshCurrency } = useCurrency();
  const { formatCurrency, formatDate } = useSettings();

  const [entryDirection, setEntryDirection] = useState<LedgerDirection | null>(null);
  const [timelineFilter, setTimelineFilter] = useState<'all' | 'gave' | 'got'>('all');
  const [showConfetti, setShowConfetti] = useState(false);
  const [showDuePicker, setShowDuePicker] = useState(false);

  useFocusEffect(
    useCallback(() => {
      refreshDebts();
      refreshCredits();
      refreshCurrency();
    }, [refreshDebts, refreshCredits, refreshCurrency])
  );

  const normalizedKey = normalizePersonKey(personKey || fallbackName || '');

  const ledger = useMemo(() => {
    const all = buildPersonLedgers(rawDebts, rawCredits, (amt, cur) => convertAmount(amt, cur));
    return all.find((item) => item.personKey === normalizedKey) || null;
  }, [rawDebts, rawCredits, normalizedKey, convertAmount]);

  const filteredEvents = useMemo(() => {
    if (!ledger) return [];
    if (timelineFilter === 'all') return ledger.timelineNewestFirst;
    return ledger.timelineNewestFirst.filter((ev) => ev.direction === timelineFilter);
  }, [ledger, timelineFilter]);

  const displayName = ledger?.displayName || fallbackName || 'Contact Ledger';
  const contactPhone = ledger?.phoneNumber || fallbackPhone;
  const currencySymbol = getCurrencyByCode(currencyCode).symbol;
  const avatarColor = getAvatarColor(displayName);
  const netBalance = ledger?.netBalance ?? 0;
  const isReceivable = netBalance > 0;
  const isPayable = netBalance < 0;
  const netColor = isReceivable ? palette.pos : isPayable ? palette.neg : colors.text.primary;

  const largerFlow = ledger ? Math.max(ledger.totalYouGave, ledger.totalYouGot) : 0;
  const smallerFlow = ledger ? Math.min(ledger.totalYouGave, ledger.totalYouGot) : 0;
  const settledPct =
    largerFlow > 0
      ? Math.round((smallerFlow / largerFlow) * 100)
      : ledger && ledger.entriesCount > 0
      ? 100
      : 0;
  const openCount = ledger ? ledger.openDebts.length + ledger.openCredits.length : 0;

  const handleShareSummary = async () => {
    if (!ledger) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const statusLine =
      ledger.netBalance > 0
        ? `Pending to receive: ${formatCurrency(ledger.netBalance, currencyCode)}`
        : ledger.netBalance < 0
        ? `Pending to pay: ${formatCurrency(Math.abs(ledger.netBalance), currencyCode)}`
        : 'All accounts settled.';

    const recentLines = ledger.timelineNewestFirst.slice(0, 6).map((ev) => {
      const sign = ev.direction === 'gave' ? 'Gave' : 'Got';
      return `${formatDate(ev.date)}: ${sign} ${formatCurrency(ev.amount, currencyCode)} (${ev.title})`;
    });

    const msg = [
      `Ledger Statement for ${ledger.displayName}`,
      statusLine,
      `Gave: ${formatCurrency(ledger.totalYouGave, currencyCode)} | Got: ${formatCurrency(ledger.totalYouGot, currencyCode)}`,
      '',
      'Recent Entries:',
      ...recentLines,
    ].join('\n');

    try {
      await Share.share({ message: msg });
    } catch {}
  };

  const handleCallContact = () => {
    if (!contactPhone) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    Linking.openURL(`tel:${contactPhone}`).catch(() => {});
  };

  const handleConfirmDueDate = async (selectedDate: Date) => {
    setShowDuePicker(false);
    if (!ledger) return;
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    const dateKey = toDateKey(getCalendarDateFromMs(selectedDate.getTime(), getDeviceTimeZone()));
    if (ledger.netBalance >= 0 && ledger.openCredits.length > 0) {
      await updateCredit(ledger.openCredits[0].id, { expectedReturnDate: dateKey });
    } else if (ledger.openDebts.length > 0) {
      await updateDebt(ledger.openDebts[0].id, { dueDate: dateKey });
    } else if (ledger.openCredits.length > 0) {
      await updateCredit(ledger.openCredits[0].id, { expectedReturnDate: dateKey });
    }
  };

  const handleSubmitQuickEntry = async (payload: QuickEntrySubmitPayload) => {
    const nowIso = new Date().toISOString();
    const targetName = displayName;
    const pKey = ledger?.personKey || normalizedKey;

    if (payload.direction === 'gave') {
      if (payload.intent === 'settle_first' && (ledger?.openDebtPending || 0) > 0) {
        const res = await settlePersonDebtsFifo(
          pKey,
          payload.amount,
          payload.notes,
          (amt, cur) => convertAmount(amt, cur),
          (baseAmt, targetCur) => convertAmount(baseAmt, currencyCode, targetCur)
        );
        if (payload.logToSpending && res.appliedInBase > 0) {
          await addSpendingEntry({
            title: `Paid back ${targetName}`,
            amount: Number(res.appliedInBase.toFixed(2)),
            currency: currencyCode,
            category: 'Debt & EMI',
            spentAt: nowIso,
            notes: payload.notes,
          });
        }
        if (res.excessInBase > 0.01) {
          await addCredit({
            personName: targetName,
            phoneNumber: contactPhone,
            amount: Number(res.excessInBase.toFixed(2)),
            currency: currencyCode,
            purpose: payload.notes || 'Advance / Balance Lent',
            lentDate: nowIso,
            notes: payload.notes,
            isReturned: false,
          });
        }
        if (res.settledIds.length > 0 && res.excessInBase <= 0.01) {
          setShowConfetti(true);
        }
      } else {
        await addCredit({
          personName: targetName,
          phoneNumber: contactPhone,
          amount: payload.amount,
          currency: currencyCode,
          purpose: payload.notes || 'Money Lent',
          lentDate: nowIso,
          notes: payload.notes,
          isReturned: false,
        });
      }
    } else if (payload.intent === 'settle_first' && (ledger?.openCreditPending || 0) > 0) {
      const res = await settlePersonCreditsFifo(
        pKey,
        payload.amount,
        payload.notes,
        (amt, cur) => convertAmount(amt, cur),
        (baseAmt, targetCur) => convertAmount(baseAmt, currencyCode, targetCur)
      );
      if (res.excessInBase > 0.01) {
        await addDebt({
          personName: targetName,
          phoneNumber: contactPhone,
          amount: Number(res.excessInBase.toFixed(2)),
          currency: currencyCode,
          purpose: payload.notes || 'Advance / Balance Borrowed',
          takenDate: nowIso,
          notes: payload.notes,
          isPaid: false,
        });
      }
      if (res.settledIds.length > 0 && res.excessInBase <= 0.01) {
        setShowConfetti(true);
      }
    } else {
      await addDebt({
        personName: targetName,
        phoneNumber: contactPhone,
        amount: payload.amount,
        currency: currencyCode,
        purpose: payload.notes || 'Money Borrowed',
        takenDate: nowIso,
        notes: payload.notes,
        isPaid: false,
      });
    }
  };

  const handleOpenUnderlyingRecord = (ev: PersonLedgerEvent) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    router.push({
      pathname: ev.sourceType === 'debt' ? '/modals/edit-debt' : '/modals/edit-credit',
      params: { id: ev.sourceRecordId },
    });
  };

  const getKindLabel = (ev: PersonLedgerEvent) => {
    switch (ev.kind) {
      case 'credit_given':
        return 'Lent';
      case 'credit_recovery':
        return 'Recovered';
      case 'debt_taken':
        return 'Borrowed';
      case 'debt_repayment':
        return 'Repaid';
    }
  };

  const summaryNode = (
    <View
      style={[
        styles.summaryCard,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
    >
      <View style={styles.summaryTop}>
        <Text style={[styles.summaryLabel, { color: colors.text.muted }]}>
          {isReceivable ? "You'll get" : isPayable ? "You'll give" : 'Settled'}
        </Text>
        {(ledger?.openCredits.length || 0) > 0 || (ledger?.openDebts.length || 0) > 0 ? (
          <TouchableOpacity
            style={[
              styles.dueChip,
              {
                backgroundColor: ledger?.hasOverdue ? palette.negBg : palette.surfaceMuted,
              },
            ]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowDuePicker(true);
            }}
            activeOpacity={0.76}
            accessibilityRole="button"
            accessibilityLabel="Set due date reminder"
          >
            <Ionicons
              name="calendar-outline"
              size={12}
              color={ledger?.hasOverdue ? palette.neg : colors.text.secondary}
            />
            <Text
              style={[
                styles.dueChipText,
                { color: ledger?.hasOverdue ? palette.neg : colors.text.secondary },
              ]}
            >
              {ledger?.nextDueDate ? formatDate(ledger.nextDueDate) : 'Remind'}
            </Text>
          </TouchableOpacity>
        ) : null}
      </View>

      <Text
        style={[styles.summaryAmount, { color: netColor }]}
        numberOfLines={1}
        adjustsFontSizeToFit
        minimumFontScale={0.62}
      >
        {formatCurrency(Math.abs(netBalance), currencyCode)}
      </Text>

      {ledger ? (
        <View style={[styles.metricsStrip, { borderTopColor: palette.divider }]}>
          <View style={styles.metricItem}>
            <Text style={[styles.metricLabel, { color: colors.text.muted }]}>Gave</Text>
            <Text
              style={[styles.metricVal, { color: palette.neg }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.7}
            >
              {formatCurrency(ledger.totalYouGave, currencyCode)}
            </Text>
          </View>
          <View style={[styles.metricDivider, { backgroundColor: palette.divider }]} />
          <View style={styles.metricItem}>
            <Text style={[styles.metricLabel, { color: colors.text.muted }]}>Got</Text>
            <Text
              style={[styles.metricVal, { color: palette.pos }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.7}
            >
              {formatCurrency(ledger.totalYouGot, currencyCode)}
            </Text>
          </View>
          <View style={[styles.metricDivider, { backgroundColor: palette.divider }]} />
          <View style={styles.metricItem}>
            <Text style={[styles.metricLabel, { color: colors.text.muted }]}>Settled</Text>
            <Text style={[styles.metricVal, { color: colors.text.primary }]}>
              {settledPct}%{openCount > 0 ? ` · ${openCount} open` : ''}
            </Text>
          </View>
        </View>
      ) : null}
    </View>
  );

  const chartNode =
    ledger && ledger.chartPoints.length > 0 ? (
      <PersonLedgerChart
        points={ledger.chartPoints}
        totalYouGave={ledger.totalYouGave}
        totalYouGot={ledger.totalYouGot}
        netBalance={ledger.netBalance}
        currencyCode={currencyCode}
      />
    ) : null;

  const entriesNode = (
    <View style={styles.entriesSection}>
      {ledger && ledger.timelineNewestFirst.length > 0 ? (
        <GlassPillFilter
          options={TIMELINE_FILTERS}
          selected={timelineFilter}
          fullWidth
          onSelect={(next) => {
            if (next === 'all' || next === 'gave' || next === 'got') {
              setTimelineFilter(next);
            }
          }}
        />
      ) : null}

      <View
        style={[
          styles.entriesCard,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <View style={[styles.entriesHeader, { borderBottomColor: palette.divider }]}>
          <Text style={[styles.entriesHeaderTitle, { color: colors.text.primary }]}>
            Activity
          </Text>
          <Text style={[styles.entriesHeaderCount, { color: colors.text.muted }]}>
            {filteredEvents.length} {filteredEvents.length === 1 ? 'entry' : 'entries'}
          </Text>
        </View>

        {!ledger || filteredEvents.length === 0 ? (
          <View style={styles.emptyState}>
            <Ionicons name="receipt-outline" size={24} color={colors.text.muted} />
            <Text style={[styles.emptyText, { color: colors.text.muted }]}>
              {ledger
                ? `No ${timelineFilter} entries`
                : `Tap Gave or Got to record your first entry with ${displayName}`}
            </Text>
          </View>
        ) : (
          filteredEvents.map((ev, index) => {
            const isGave = ev.direction === 'gave';
            const bal = ev.runningBalanceAfter;
            const balLabel =
              Math.abs(bal) < 0.01
                ? 'Settled'
                : bal > 0
                ? `Get ${formatCurrency(bal, currencyCode)}`
                : `Pay ${formatCurrency(Math.abs(bal), currencyCode)}`;
            const tone = isGave ? palette.neg : palette.pos;
            const toneBg = isGave ? palette.negBg : palette.posBg;

            return (
              <TouchableOpacity
                key={ev.id}
                style={[
                  styles.entryRow,
                  index > 0 && { borderTopWidth: 1, borderTopColor: palette.divider },
                ]}
                onPress={() => handleOpenUnderlyingRecord(ev)}
                activeOpacity={0.72}
                accessibilityRole="button"
                accessibilityLabel={`${ev.title}, ${isGave ? 'gave' : 'got'} ${formatCurrency(ev.amount, currencyCode)}, balance ${balLabel}`}
              >
                <View style={[styles.entryIcon, { backgroundColor: toneBg }]}>
                  <Ionicons
                    name={isGave ? 'arrow-up-outline' : 'arrow-down-outline'}
                    size={15}
                    color={tone}
                  />
                </View>

                <View style={styles.entryBody}>
                  <Text
                    style={[styles.entryTitle, { color: colors.text.primary }]}
                    numberOfLines={1}
                  >
                    {ev.title}
                  </Text>
                  <Text style={[styles.entryMeta, { color: colors.text.muted }]} numberOfLines={1}>
                    {formatDate(ev.date)} · {getKindLabel(ev)} · Bal {balLabel}
                  </Text>
                  {ev.notes ? (
                    <Text
                      style={[styles.entryNotes, { color: colors.text.secondary }]}
                      numberOfLines={1}
                    >
                      {ev.notes}
                    </Text>
                  ) : null}
                </View>

                <Text
                  style={[styles.entryAmount, { color: tone }]}
                  numberOfLines={1}
                  adjustsFontSizeToFit
                  minimumFontScale={0.75}
                >
                  {isGave ? '−' : '+'}
                  {formatCurrency(ev.amount, currencyCode)}
                </Text>
              </TouchableOpacity>
            );
          })
        )}
      </View>
    </View>
  );

  return (
    <View style={[styles.container, { backgroundColor: palette.bg, paddingTop: insets.top }]}>
      <Confetti visible={showConfetti} onComplete={() => setShowConfetti(false)} />

      <View style={styles.headerOuter}>
        <View
          style={[
            styles.topBar,
            {
              paddingLeft: leftSafePad,
              paddingRight: rightSafePad,
              maxWidth,
            },
          ]}
        >
          <TouchableOpacity
            style={styles.headerIconBtn}
            onPress={() => router.back()}
            hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
            accessibilityRole="button"
            accessibilityLabel="Back to ledger"
          >
            <Ionicons name="chevron-back" size={22} color={colors.text.primary} />
          </TouchableOpacity>

          <View
            style={[
              styles.avatar,
              { backgroundColor: hexToRgba(avatarColor, isDark ? 0.22 : 0.14) },
            ]}
          >
            <Text style={[styles.avatarText, { color: avatarColor }]}>
              {displayName.charAt(0).toUpperCase()}
            </Text>
          </View>

          <View style={styles.nameCol}>
            <Text style={[styles.headerName, { color: colors.text.primary }]} numberOfLines={1}>
              {displayName}
            </Text>
            <Text style={[styles.headerSub, { color: colors.text.muted }]} numberOfLines={1}>
              {contactPhone || `${ledger?.entriesCount || 0} entries`}
            </Text>
          </View>

          <View style={styles.headerActions}>
            {contactPhone ? (
              <TouchableOpacity
                style={[styles.roundAction, { backgroundColor: palette.surfaceMuted }]}
                onPress={handleCallContact}
                accessibilityRole="button"
                accessibilityLabel={`Call ${displayName}`}
              >
                <Ionicons name="call-outline" size={17} color={colors.text.primary} />
              </TouchableOpacity>
            ) : null}
            <TouchableOpacity
              style={[styles.roundAction, { backgroundColor: palette.surfaceMuted }]}
              onPress={handleShareSummary}
              disabled={!ledger}
              accessibilityRole="button"
              accessibilityLabel={`Share statement for ${displayName}`}
            >
              <Ionicons
                name="share-outline"
                size={17}
                color={ledger ? colors.text.primary : colors.text.muted}
              />
            </TouchableOpacity>
          </View>
        </View>
      </View>

      <ScrollView
        contentContainerStyle={{
          paddingLeft: leftSafePad,
          paddingRight: rightSafePad,
          paddingTop: 6,
          paddingBottom: Math.max(insets.bottom, 12) + 84,
          alignItems: 'center',
        }}
        showsVerticalScrollIndicator={false}
      >
        <View style={[styles.innerWrap, { maxWidth }]}>
          {isTabletLandscape ? (
            <View style={styles.twoCol}>
              <View style={styles.leftCol}>
                {summaryNode}
                {chartNode}
              </View>
              <View style={styles.rightCol}>{entriesNode}</View>
            </View>
          ) : (
            <View style={styles.singleCol}>
              {summaryNode}
              {chartNode}
              {entriesNode}
            </View>
          )}
        </View>
      </ScrollView>

      <View
        style={[
          styles.bottomBar,
          {
            backgroundColor: palette.surface,
            borderTopColor: palette.border,
            paddingBottom: Math.max(insets.bottom, 10) + 2,
          },
        ]}
      >
        <View
          style={[
            styles.bottomInner,
            { paddingLeft: leftSafePad, paddingRight: rightSafePad, maxWidth },
          ]}
        >
          <TouchableOpacity
            style={[styles.actionBtn, { backgroundColor: palette.negBg }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
              setEntryDirection('gave');
            }}
            activeOpacity={0.78}
            accessibilityRole="button"
            accessibilityLabel={`Record money you gave to ${displayName}`}
          >
            <Ionicons name="arrow-up-outline" size={17} color={palette.neg} />
            <Text style={[styles.actionBtnText, { color: palette.neg }]}>
              Gave {currencySymbol}
            </Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={[styles.actionBtn, { backgroundColor: palette.posBg }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
              setEntryDirection('got');
            }}
            activeOpacity={0.78}
            accessibilityRole="button"
            accessibilityLabel={`Record money you got from ${displayName}`}
          >
            <Ionicons name="arrow-down-outline" size={17} color={palette.pos} />
            <Text style={[styles.actionBtnText, { color: palette.pos }]}>
              Got {currencySymbol}
            </Text>
          </TouchableOpacity>
        </View>
      </View>

      <QuickLedgerEntrySheet
        visible={entryDirection !== null}
        direction={entryDirection || 'gave'}
        personName={displayName}
        openDebtPending={ledger?.openDebtPending || 0}
        openCreditPending={ledger?.openCreditPending || 0}
        currencyCode={currencyCode}
        onClose={() => setEntryDirection(null)}
        onSubmit={handleSubmitQuickEntry}
      />

      <AppDatePicker
        visible={showDuePicker}
        date={
          ledger?.nextDueDate
            ? new Date(ledger.nextDueDate)
            : new Date(Date.now() + 7 * 86400000)
        }
        minimumDate={new Date()}
        onConfirm={handleConfirmDueDate}
        onCancel={() => setShowDuePicker(false)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  headerOuter: {
    alignItems: 'center',
  },
  topBar: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    paddingVertical: 8,
    gap: 10,
  },
  headerIconBtn: {
    width: 34,
    height: 34,
    alignItems: 'center',
    justifyContent: 'center',
    marginLeft: -6,
  },
  avatar: {
    width: 34,
    height: 34,
    borderRadius: 17,
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  avatarText: {
    fontSize: 14,
    fontWeight: '700',
  },
  nameCol: {
    flex: 1,
    minWidth: 0,
  },
  headerName: {
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  headerSub: {
    fontSize: 11.5,
    fontWeight: '500',
  },
  headerActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flexShrink: 0,
  },
  roundAction: {
    width: 34,
    height: 34,
    borderRadius: 17,
    alignItems: 'center',
    justifyContent: 'center',
  },
  innerWrap: {
    width: '100%',
  },
  singleCol: {
    gap: 12,
  },
  twoCol: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 18,
  },
  leftCol: {
    flex: 5,
    minWidth: 0,
    gap: 12,
  },
  rightCol: {
    flex: 7,
    minWidth: 0,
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
  dueChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 9,
    paddingVertical: 4,
    borderRadius: 999,
  },
  dueChipText: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  summaryAmount: {
    fontSize: 32,
    fontWeight: '800',
    letterSpacing: -0.8,
    fontVariant: ['tabular-nums'],
  },
  metricsStrip: {
    flexDirection: 'row',
    alignItems: 'center',
    marginTop: 6,
    paddingTop: 10,
    borderTopWidth: 1,
    gap: 6,
  },
  metricItem: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  metricLabel: {
    fontSize: 11,
    fontWeight: '500',
  },
  metricVal: {
    fontSize: 12.5,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  metricDivider: {
    width: 1,
    height: 24,
  },
  entriesSection: {
    gap: 10,
  },
  entriesCard: {
    borderRadius: 20,
    borderWidth: 1,
    overflow: 'hidden',
  },
  entriesHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 14,
    paddingVertical: 10,
    borderBottomWidth: 1,
  },
  entriesHeaderTitle: {
    fontSize: 13.5,
    fontWeight: '700',
  },
  entriesHeaderCount: {
    fontSize: 12,
    fontWeight: '500',
  },
  emptyState: {
    alignItems: 'center',
    paddingHorizontal: 20,
    paddingVertical: 28,
    gap: 8,
  },
  emptyText: {
    fontSize: 12.5,
    fontWeight: '500',
    textAlign: 'center',
  },
  entryRow: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 14,
    paddingVertical: 10,
    gap: 11,
  },
  entryIcon: {
    width: 30,
    height: 30,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  entryBody: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  entryTitle: {
    fontSize: 13.5,
    fontWeight: '600',
  },
  entryMeta: {
    fontSize: 11.5,
    fontWeight: '500',
    fontVariant: ['tabular-nums'],
  },
  entryNotes: {
    fontSize: 11.5,
    fontWeight: '500',
  },
  entryAmount: {
    fontSize: 14,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
    flexShrink: 0,
    textAlign: 'right',
    maxWidth: '34%',
  },
  bottomBar: {
    position: 'absolute',
    left: 0,
    right: 0,
    bottom: 0,
    borderTopWidth: 1,
    paddingTop: 10,
    alignItems: 'center',
  },
  bottomInner: {
    width: '100%',
    flexDirection: 'row',
    gap: 10,
  },
  actionBtn: {
    flex: 1,
    height: 44,
    borderRadius: 14,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
  },
  actionBtnText: {
    fontSize: 14,
    fontWeight: '700',
  },
});
