import React, { useCallback, useMemo, useState } from 'react';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TouchableOpacity,
  Share,
  Linking,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../../hooks/useTheme';
import { useDebts } from '../../hooks/useDebts';
import { useCredits } from '../../hooks/useCredits';
import { useDailySpending } from '../../hooks/useDailySpending';
import { useCurrency } from '../../hooks/useCurrency';
import { useSettings } from '../../context/SettingsContext';
import { getAvatarColor, hexToRgba } from '../../utils/colorHelpers';
import { buildPersonLedgers, LedgerDirection, PersonLedgerEvent } from '../../utils/personLedger';
import { AmbientBackground } from '../../components/AmbientBackground';
import { AppDatePicker } from '../../components/AppDatePicker';
import { PersonLedgerChart } from '../../components/owed/PersonLedgerChart';
import {
  QuickEntrySubmitPayload,
  QuickLedgerEntrySheet,
} from '../../components/owed/QuickLedgerEntrySheet';
import { Confetti } from '../../components/Confetti';

export default function PersonLedgerScreen() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { personKey, fallbackName } = useLocalSearchParams<{
    personKey: string;
    fallbackName?: string;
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
  const [showConfetti, setShowConfetti] = useState(false);
  const [showDuePicker, setShowDuePicker] = useState(false);

  useFocusEffect(
    useCallback(() => {
      refreshDebts();
      refreshCredits();
      refreshCurrency();
    }, [refreshDebts, refreshCredits, refreshCurrency])
  );

  const ledger = useMemo(() => {
    const all = buildPersonLedgers(rawDebts, rawCredits, (amt, cur) => convertAmount(amt, cur));
    return all.find((item) => item.personKey === personKey) || null;
  }, [rawDebts, rawCredits, personKey, convertAmount]);

  const displayName = ledger?.displayName || fallbackName || 'Contact Ledger';
  const avatarColor = getAvatarColor(displayName);
  const netBalance = ledger?.netBalance ?? 0;
  const isReceivable = netBalance > 0;
  const isPayable = netBalance < 0;
  const netColor = isReceivable
    ? colors.accent.green
    : isPayable
    ? colors.accent.red
    : colors.accent.blue;

  const handleShareSummary = async () => {
    if (!ledger) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const statusLine =
      ledger.netBalance > 0
        ? `Pending to receive: ${formatCurrency(ledger.netBalance, currencyCode)}`
        : ledger.netBalance < 0
        ? `Pending to pay: ${formatCurrency(Math.abs(ledger.netBalance), currencyCode)}`
        : 'All accounts settled cleanly.';

    const recentLines = ledger.timelineNewestFirst.slice(0, 6).map((ev) => {
      const sign = ev.direction === 'gave' ? 'Gave' : 'Got';
      return `• ${formatDate(ev.date)}: ${sign} ${formatCurrency(ev.amount, currencyCode)} (${ev.title})`;
    });

    const msg = [
      `Ledger Statement — ${ledger.displayName}`,
      statusLine,
      `Total Gave: ${formatCurrency(ledger.totalYouGave, currencyCode)} | Total Got: ${formatCurrency(ledger.totalYouGot, currencyCode)}`,
      '',
      'Recent Entries:',
      ...recentLines,
    ].join('\n');

    try {
      await Share.share({ message: msg });
    } catch {}
  };

  const handleCallContact = () => {
    if (!ledger?.phoneNumber) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    Linking.openURL(`tel:${ledger.phoneNumber}`).catch(() => {});
  };

  const handleConfirmDueDate = async (selectedDate: Date) => {
    setShowDuePicker(false);
    if (!ledger) return;
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    const iso = selectedDate.toISOString();
    if (ledger.netBalance >= 0 && ledger.openCredits.length > 0) {
      await updateCredit(ledger.openCredits[0].id, { expectedReturnDate: iso });
    } else if (ledger.openDebts.length > 0) {
      await updateDebt(ledger.openDebts[0].id, { dueDate: iso });
    } else if (ledger.openCredits.length > 0) {
      await updateCredit(ledger.openCredits[0].id, { expectedReturnDate: iso });
    }
  };

  const handleSubmitQuickEntry = async (payload: QuickEntrySubmitPayload) => {
    const nowIso = new Date().toISOString();
    const targetName = displayName;
    const targetPhone = ledger?.phoneNumber;
    const pKey = ledger?.personKey || (personKey || '').toLowerCase();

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
            phoneNumber: targetPhone,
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
          phoneNumber: targetPhone,
          amount: payload.amount,
          currency: currencyCode,
          purpose: payload.notes || 'Money Lent',
          lentDate: nowIso,
          notes: payload.notes,
          isReturned: false,
        });
      }
    } else {
      if (payload.intent === 'settle_first' && (ledger?.openCreditPending || 0) > 0) {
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
            phoneNumber: targetPhone,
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
          phoneNumber: targetPhone,
          amount: payload.amount,
          currency: currencyCode,
          purpose: payload.notes || 'Money Borrowed',
          takenDate: nowIso,
          notes: payload.notes,
          isPaid: false,
        });
      }
    }
  };

  const handleOpenUnderlyingRecord = (ev: PersonLedgerEvent) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    router.push({
      pathname: ev.sourceType === 'debt' ? '/modals/edit-debt' : '/modals/edit-credit',
      params: { id: ev.sourceRecordId },
    });
  };

  const renderEventKindBadge = (ev: PersonLedgerEvent) => {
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

  return (
    <View style={[styles.container, { paddingTop: insets.top }]}>
      <AmbientBackground />
      <Confetti visible={showConfetti} onComplete={() => setShowConfetti(false)} />

      <View style={styles.topBar}>
        <TouchableOpacity style={styles.iconBtn} onPress={() => router.back()}>
          <Ionicons name="arrow-back" size={20} color={colors.text.primary} />
        </TouchableOpacity>

        <View
          style={[
            styles.avatar,
            {
              backgroundColor: hexToRgba(avatarColor, isDark ? 0.22 : 0.14),
              borderColor: hexToRgba(avatarColor, isDark ? 0.36 : 0.26),
            },
          ]}
        >
          <Text style={[styles.avatarText, { color: avatarColor }]}>
            {displayName.charAt(0).toUpperCase()}
          </Text>
        </View>

        <View style={styles.nameCol}>
          <Text style={styles.headerName} numberOfLines={1}>
            {displayName}
          </Text>
          <Text style={styles.headerSub} numberOfLines={1}>
            {ledger?.phoneNumber || `${ledger?.entriesCount || 0} recorded transactions`}
          </Text>
        </View>

        <View style={styles.headerActions}>
          {ledger?.phoneNumber ? (
            <TouchableOpacity style={styles.iconBtn} onPress={handleCallContact}>
              <Ionicons name="call-outline" size={18} color={colors.accent.green} />
            </TouchableOpacity>
          ) : null}
          <TouchableOpacity style={styles.iconBtn} onPress={handleShareSummary}>
            <Ionicons name="share-social-outline" size={18} color={colors.accent.blue} />
          </TouchableOpacity>
        </View>
      </View>

      <ScrollView
        contentContainerStyle={[
          styles.scrollContent,
          { paddingBottom: Math.max(insets.bottom, 16) + 96 },
        ]}
        showsVerticalScrollIndicator={false}
      >
        <View style={[styles.heroCard, { borderColor: `${netColor}40` }]}>
          <View style={styles.heroTop}>
            <Text style={styles.heroKicker}>
              {isReceivable ? 'YOU WILL GET' : isPayable ? 'YOU WILL GIVE' : 'NET SETTLED'}
            </Text>
            {(ledger?.openCredits.length || 0) > 0 || (ledger?.openDebts.length || 0) > 0 ? (
              <TouchableOpacity
                style={[
                  styles.dueChip,
                  {
                    backgroundColor: ledger?.hasOverdue
                      ? `${colors.accent.red}1E`
                      : `${colors.accent.blue}1A`,
                  },
                ]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setShowDuePicker(true);
                }}
                activeOpacity={0.8}
              >
                <Ionicons
                  name="calendar-outline"
                  size={12}
                  color={ledger?.hasOverdue ? colors.accent.red : colors.accent.blue}
                />
                <Text
                  style={[
                    styles.dueChipText,
                    { color: ledger?.hasOverdue ? colors.accent.red : colors.accent.blue },
                  ]}
                >
                  {ledger?.nextDueDate ? `Due ${formatDate(ledger.nextDueDate)}` : 'Set Reminder'}
                </Text>
              </TouchableOpacity>
            ) : null}
          </View>

          <Text
            style={[styles.heroBalance, { color: netColor }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.65}
          >
            {formatCurrency(Math.abs(netBalance), currencyCode)}
          </Text>

          <View style={styles.statsRow}>
            <View style={styles.statCol}>
              <Text style={styles.statLabel}>You Gave</Text>
              <Text style={[styles.statVal, { color: colors.accent.red }]} numberOfLines={1}>
                {formatCurrency(ledger?.totalYouGave || 0, currencyCode)}
              </Text>
            </View>
            <View style={styles.statDivider} />
            <View style={styles.statCol}>
              <Text style={styles.statLabel}>You Got</Text>
              <Text style={[styles.statVal, { color: colors.accent.green }]} numberOfLines={1}>
                {formatCurrency(ledger?.totalYouGot || 0, currencyCode)}
              </Text>
            </View>
            <View style={styles.statDivider} />
            <View style={styles.statCol}>
              <Text style={styles.statLabel}>Entries</Text>
              <Text style={styles.statVal}>{ledger?.entriesCount || 0}</Text>
            </View>
          </View>
        </View>

        {ledger && ledger.chartPoints.length > 0 ? (
          <PersonLedgerChart
            points={ledger.chartPoints}
            totalYouGave={ledger.totalYouGave}
            totalYouGot={ledger.totalYouGot}
            netBalance={ledger.netBalance}
            currencyCode={currencyCode}
          />
        ) : null}

        <View style={styles.ledgerBox}>
          <View style={styles.ledgerColsHeader}>
            <Text style={[styles.colHeaderText, { flex: 1.5 }]}>ENTRIES</Text>
            <Text style={[styles.colHeaderText, styles.numColHeader]}>YOU GAVE</Text>
            <Text style={[styles.colHeaderText, styles.numColHeader]}>YOU GOT</Text>
          </View>

          {!ledger || ledger.timelineNewestFirst.length === 0 ? (
            <View style={styles.emptyTimeline}>
              <Ionicons name="receipt-outline" size={32} color={colors.text.muted} />
              <Text style={styles.emptyTimelineText}>No ledger entries yet with {displayName}</Text>
            </View>
          ) : (
            ledger.timelineNewestFirst.map((ev, index) => {
              const isGave = ev.direction === 'gave';
              const bal = ev.runningBalanceAfter;
              const balLabel =
                Math.abs(bal) < 0.01
                  ? 'Settled'
                  : bal > 0
                  ? `Get ${formatCurrency(bal, currencyCode)}`
                  : `Pay ${formatCurrency(Math.abs(bal), currencyCode)}`;

              return (
                <TouchableOpacity
                  key={ev.id}
                  style={[
                    styles.entryRow,
                    index === ledger.timelineNewestFirst.length - 1 && { borderBottomWidth: 0 },
                  ]}
                  onPress={() => handleOpenUnderlyingRecord(ev)}
                  activeOpacity={0.78}
                >
                  <View style={styles.entryLeft}>
                    <View style={styles.entryDateKindRow}>
                      <Text style={styles.entryDate}>{formatDate(ev.date)}</Text>
                      <View style={styles.kindChip}>
                        <Text style={styles.kindChipText}>{renderEventKindBadge(ev)}</Text>
                      </View>
                    </View>
                    <Text style={styles.entryTitle} numberOfLines={1}>
                      {ev.title}
                    </Text>
                    {ev.notes ? (
                      <Text style={styles.entryNotes} numberOfLines={2}>
                        {ev.notes}
                      </Text>
                    ) : null}
                    <View style={styles.balChip}>
                      <Text style={styles.balChipText}>Bal: {balLabel}</Text>
                    </View>
                  </View>

                  <View style={[styles.amountCell, isGave && styles.gaveCellBg]}>
                    {isGave ? (
                      <Text style={[styles.amountCellVal, { color: colors.accent.red }]} numberOfLines={1} adjustsFontSizeToFit minimumFontScale={0.7}>
                        {formatCurrency(ev.amount, currencyCode)}
                      </Text>
                    ) : null}
                  </View>

                  <View style={[styles.amountCell, !isGave && styles.gotCellBg]}>
                    {!isGave ? (
                      <Text style={[styles.amountCellVal, { color: colors.accent.green }]} numberOfLines={1} adjustsFontSizeToFit minimumFontScale={0.7}>
                        {formatCurrency(ev.amount, currencyCode)}
                      </Text>
                    ) : null}
                  </View>
                </TouchableOpacity>
              );
            })
          )}
        </View>
      </ScrollView>

      <View
        style={[
          styles.bottomBar,
          { paddingBottom: Math.max(insets.bottom, 12) + 4 },
        ]}
      >
        <TouchableOpacity
          style={[styles.actionBtn, { backgroundColor: colors.accent.red }]}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
            setEntryDirection('gave');
          }}
          activeOpacity={0.86}
        >
          <Ionicons name="arrow-up-circle-outline" size={19} color="#FFFFFF" />
          <Text style={styles.actionBtnText}>YOU GAVE ₹</Text>
        </TouchableOpacity>

        <TouchableOpacity
          style={[styles.actionBtn, { backgroundColor: colors.accent.green }]}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
            setEntryDirection('got');
          }}
          activeOpacity={0.86}
        >
          <Ionicons name="arrow-down-circle-outline" size={19} color="#FFFFFF" />
          <Text style={styles.actionBtnText}>YOU GOT ₹</Text>
        </TouchableOpacity>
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
        date={ledger?.nextDueDate ? new Date(ledger.nextDueDate) : new Date(Date.now() + 7 * 86400000)}
        minimumDate={new Date()}
        onConfirm={handleConfirmDueDate}
        onCancel={() => setShowDuePicker(false)}
      />
    </View>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: {
      flex: 1,
      backgroundColor: colors.background.primary,
    },
    topBar: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingHorizontal: 16,
      paddingVertical: 10,
      gap: 10,
    },
    iconBtn: {
      width: 36,
      height: 36,
      borderRadius: 18,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignItems: 'center',
      justifyContent: 'center',
    },
    avatar: {
      width: 38,
      height: 38,
      borderRadius: 13,
      borderWidth: 1,
      alignItems: 'center',
      justifyContent: 'center',
    },
    avatarText: {
      fontSize: 16,
      fontWeight: '800',
    },
    nameCol: {
      flex: 1,
      minWidth: 0,
    },
    headerName: {
      color: colors.text.primary,
      fontSize: 16,
      fontWeight: '800',
    },
    headerSub: {
      color: colors.text.muted,
      fontSize: 11,
      marginTop: 1,
    },
    headerActions: {
      flexDirection: 'row',
      gap: 8,
    },
    scrollContent: {
      paddingHorizontal: 16,
      paddingTop: 6,
      gap: 14,
    },
    heroCard: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderRadius: 22,
      padding: 18,
      borderWidth: 1,
      gap: 10,
    },
    heroTop: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 8,
    },
    heroKicker: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '800',
      letterSpacing: 0.8,
    },
    dueChip: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 8,
      paddingVertical: 3,
      borderRadius: 8,
    },
    dueChipText: {
      fontSize: 10.5,
      fontWeight: '700',
    },
    heroBalance: {
      fontSize: 34,
      fontWeight: '800',
      letterSpacing: -0.8,
      fontVariant: ['tabular-nums'],
    },
    statsRow: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingTop: 10,
      borderTopWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    statCol: {
      flex: 1,
      minWidth: 0,
      alignItems: 'center',
      gap: 2,
    },
    statLabel: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '600',
    },
    statVal: {
      color: colors.text.primary,
      fontSize: 13.5,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    statDivider: {
      width: 1,
      height: 26,
      backgroundColor: colors.glass.cardBorder,
    },
    ledgerBox: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderRadius: 20,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      overflow: 'hidden',
    },
    ledgerColsHeader: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingHorizontal: 14,
      paddingVertical: 10,
      borderBottomWidth: 1,
      borderColor: colors.glass.cardBorder,
      backgroundColor: isDark ? 'rgba(255,255,255,0.03)' : 'rgba(15,23,42,0.03)',
    },
    colHeaderText: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '800',
      letterSpacing: 0.6,
    },
    numColHeader: {
      width: 78,
      textAlign: 'right',
    },
    emptyTimeline: {
      alignItems: 'center',
      paddingVertical: 32,
      gap: 8,
    },
    emptyTimelineText: {
      color: colors.text.muted,
      fontSize: 13,
      fontWeight: '600',
    },
    entryRow: {
      flexDirection: 'row',
      alignItems: 'stretch',
      paddingHorizontal: 14,
      paddingVertical: 11,
      borderBottomWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 6,
    },
    entryLeft: {
      flex: 1.5,
      minWidth: 0,
      gap: 3,
      paddingRight: 4,
    },
    entryDateKindRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
    },
    entryDate: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '600',
    },
    kindChip: {
      paddingHorizontal: 6,
      paddingVertical: 1.5,
      borderRadius: 5,
      backgroundColor: isDark ? 'rgba(255,255,255,0.07)' : 'rgba(15,23,42,0.06)',
    },
    kindChipText: {
      color: colors.text.secondary,
      fontSize: 9.5,
      fontWeight: '700',
    },
    entryTitle: {
      color: colors.text.primary,
      fontSize: 13.5,
      fontWeight: '700',
    },
    entryNotes: {
      color: colors.text.muted,
      fontSize: 11,
    },
    balChip: {
      alignSelf: 'flex-start',
      marginTop: 2,
      paddingHorizontal: 7,
      paddingVertical: 2,
      borderRadius: 6,
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : 'rgba(15,23,42,0.05)',
    },
    balChipText: {
      color: colors.text.secondary,
      fontSize: 10,
      fontWeight: '700',
    },
    amountCell: {
      width: 78,
      alignItems: 'flex-end',
      justifyContent: 'center',
      borderRadius: 10,
      paddingHorizontal: 6,
    },
    gaveCellBg: {
      backgroundColor: isDark ? 'rgba(244, 63, 94, 0.1)' : 'rgba(225, 29, 72, 0.06)',
    },
    gotCellBg: {
      backgroundColor: isDark ? 'rgba(16, 185, 129, 0.1)' : 'rgba(5, 150, 105, 0.06)',
    },
    amountCellVal: {
      fontSize: 13,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    bottomBar: {
      position: 'absolute',
      left: 0,
      right: 0,
      bottom: 0,
      flexDirection: 'row',
      gap: 10,
      paddingHorizontal: 16,
      paddingTop: 12,
      backgroundColor: isDark ? 'rgba(10, 10, 14, 0.96)' : 'rgba(255, 255, 255, 0.97)',
      borderTopWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    actionBtn: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 7,
      paddingVertical: 14,
      borderRadius: 15,
    },
    actionBtnText: {
      color: '#FFFFFF',
      fontSize: 13.5,
      fontWeight: '800',
      letterSpacing: 0.3,
    },
  });
