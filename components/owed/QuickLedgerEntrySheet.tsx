import React, { useEffect, useRef, useState } from 'react';
import {
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';
import Animated, {
  interpolateColor,
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { MOTION_DURATIONS, MOTION_SPRINGS } from '../../constants/motion';
import { useSettings } from '../../context/SettingsContext';
import { useMotionConfig } from '../../hooks/useMotionConfig';
import { useTheme } from '../../hooks/useTheme';
import { LedgerDirection } from '../../utils/personLedger';
import { GlassButton } from '../GlassButton';
import { MotionSheet } from '../MotionSheet';

export interface QuickEntrySubmitPayload {
  direction: LedgerDirection;
  intent: 'settle_first' | 'new_record';
  amount: number;
  notes?: string;
  logToSpending: boolean;
}

interface QuickLedgerEntrySheetProps {
  visible: boolean;
  direction: LedgerDirection;
  personName: string;
  openDebtPending: number;
  openCreditPending: number;
  currencyCode: string;
  onClose: () => void;
  onSubmit: (payload: QuickEntrySubmitPayload) => Promise<void>;
}

const PRESET_AMOUNTS = [100, 500, 1000, 2000] as const;

export const QuickLedgerEntrySheet: React.FC<QuickLedgerEntrySheetProps> = ({
  visible,
  direction,
  personName,
  openDebtPending,
  openCreditPending,
  currencyCode,
  onClose,
  onSubmit,
}) => {
  const { colors, isDark } = useTheme();
  const { formatCurrency } = useSettings();
  const { reduceMotion } = useMotionConfig();
  const styles = getStyles(colors, isDark);

  const amountRef = useRef<TextInput>(null);
  const notesRef = useRef<TextInput>(null);

  const canSettleCounterBalance =
    direction === 'gave' ? openDebtPending > 0 : openCreditPending > 0;
  const counterBalance = direction === 'gave' ? openDebtPending : openCreditPending;

  const [amountStr, setAmountStr] = useState('');
  const [notes, setNotes] = useState('');
  const [intent, setIntent] = useState<'settle_first' | 'new_record'>(
    canSettleCounterBalance ? 'settle_first' : 'new_record'
  );
  const [logToSpending, setLogToSpending] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [amountFocused, setAmountFocused] = useState(false);
  const [intentTrackWidth, setIntentTrackWidth] = useState(0);

  const amountFocusProgress = useSharedValue(0);
  const intentOffset = useSharedValue(0);

  useEffect(() => {
    if (visible) {
      setAmountStr('');
      setNotes('');
      setIntent(canSettleCounterBalance ? 'settle_first' : 'new_record');
      setLogToSpending(false);
      setError('');
      setAmountFocused(false);
    }
  }, [visible, direction, canSettleCounterBalance]);

  useEffect(() => {
    const target = amountFocused ? 1 : 0;
    if (reduceMotion) {
      amountFocusProgress.value = target;
      return;
    }
    amountFocusProgress.value = withTiming(target, { duration: MOTION_DURATIONS.focus });
  }, [amountFocusProgress, amountFocused, reduceMotion]);

  const halfTrack = Math.max(0, (intentTrackWidth - 8) / 2);

  useEffect(() => {
    const target = intent === 'new_record' ? halfTrack : 0;
    if (reduceMotion || intentTrackWidth === 0) {
      intentOffset.value = target;
      return;
    }
    intentOffset.value = withSpring(target, MOTION_SPRINGS.pill);
  }, [halfTrack, intent, intentOffset, intentTrackWidth, reduceMotion]);

  const accent = direction === 'gave' ? colors.accent.red : colors.accent.green;

  const amountWrapStyle = useAnimatedStyle(() => ({
    borderColor: error
      ? colors.accent.red
      : interpolateColor(amountFocusProgress.value, [0, 1], [`${accent}55`, accent]),
  }));

  const intentCapsuleStyle = useAnimatedStyle(() => ({
    width: halfTrack,
    transform: [{ translateX: intentOffset.value }],
  }));

  const handleConfirm = async () => {
    const parsed = Number(amountStr.trim());
    if (!amountStr.trim() || isNaN(parsed) || parsed <= 0) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      setError('Enter a valid amount greater than 0.');
      amountRef.current?.focus();
      return;
    }

    setSaving(true);
    try {
      await onSubmit({
        direction,
        intent: canSettleCounterBalance ? intent : 'new_record',
        amount: parsed,
        notes: notes.trim() || undefined,
        logToSpending: direction === 'gave' && intent === 'settle_first' ? logToSpending : false,
      });
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      onClose();
    } catch {
      setError('Unable to save entry. Please try again.');
    } finally {
      setSaving(false);
    }
  };

  const titleText =
    direction === 'gave' ? `You Gave to ${personName}` : `You Got from ${personName}`;

  return (
    <MotionSheet
      visible={visible}
      onClose={onClose}
      accessibilityLabel={titleText}
      sheetStyle={styles.sheetPadding}
    >
      <ScrollView
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
        bounces={false}
        contentContainerStyle={styles.scrollContent}
      >
        <View style={styles.header}>
          <View style={styles.headerTextWrap}>
            <Text style={[styles.title, { color: accent }]}>{titleText}</Text>
            <Text style={styles.subtitle}>
              {direction === 'gave'
                ? 'Records an outflow: settles open debts or lends money'
                : 'Records an inflow: collects lent money or borrows'}
            </Text>
          </View>
          <TouchableOpacity
            style={styles.closeBtn}
            onPress={onClose}
            accessibilityRole="button"
            accessibilityLabel="Close entry sheet"
            hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
          >
            <Ionicons name="close" size={18} color={colors.text.tertiary} />
          </TouchableOpacity>
        </View>

        {canSettleCounterBalance ? (
          <View
            style={styles.intentRow}
            accessibilityRole="tablist"
            onLayout={(event) => setIntentTrackWidth(event.nativeEvent.layout.width)}
          >
            {halfTrack > 0 ? (
              <Animated.View
                pointerEvents="none"
                style={[styles.intentCapsule, { backgroundColor: accent }, intentCapsuleStyle]}
              />
            ) : null}
            <TouchableOpacity
              style={styles.intentPill}
              onPress={() => {
                Haptics.selectionAsync();
                setIntent('settle_first');
              }}
              accessibilityRole="tab"
              accessibilityState={{ selected: intent === 'settle_first' }}
            >
              <Text style={[styles.intentText, intent === 'settle_first' && styles.intentTextActive]}>
                {direction === 'gave' ? 'Settle My Debt' : 'Receive Payment'}
              </Text>
            </TouchableOpacity>

            <TouchableOpacity
              style={styles.intentPill}
              onPress={() => {
                Haptics.selectionAsync();
                setIntent('new_record');
              }}
              accessibilityRole="tab"
              accessibilityState={{ selected: intent === 'new_record' }}
            >
              <Text style={[styles.intentText, intent === 'new_record' && styles.intentTextActive]}>
                {direction === 'gave' ? 'Separate New Loan' : 'Separate New Borrow'}
              </Text>
            </TouchableOpacity>
          </View>
        ) : null}

        <Animated.View style={[styles.amountInputWrap, amountWrapStyle]}>
          <Text style={[styles.currencyTag, { color: accent }]}>{currencyCode}</Text>
          <TextInput
            ref={amountRef}
            style={styles.amountInput}
            placeholder="0.00"
            placeholderTextColor={colors.text.muted}
            keyboardType="decimal-pad"
            returnKeyType="next"
            autoFocus
            value={amountStr}
            accessibilityLabel={`Amount in ${currencyCode}`}
            onFocus={() => setAmountFocused(true)}
            onBlur={() => setAmountFocused(false)}
            onSubmitEditing={() => notesRef.current?.focus()}
            onChangeText={(val) => {
              setAmountStr(val.replace(/[^0-9.]/g, ''));
              if (error) setError('');
            }}
          />
        </Animated.View>
        {error ? (
          <Text style={styles.errorText} accessibilityLiveRegion="polite" accessibilityRole="alert">
            {error}
          </Text>
        ) : null}

        <View style={styles.chipsRow}>
          {canSettleCounterBalance && counterBalance > 0 ? (
            <TouchableOpacity
              style={[styles.quickChip, { borderColor: `${accent}55`, backgroundColor: `${accent}16` }]}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                setAmountStr(String(Math.round(counterBalance * 100) / 100));
                if (error) setError('');
              }}
              accessibilityRole="button"
              accessibilityLabel={`Fill exact balance ${formatCurrency(counterBalance, currencyCode)}`}
            >
              <Text style={[styles.quickChipText, { color: accent }]}>
                Settle {formatCurrency(counterBalance, currencyCode)}
              </Text>
            </TouchableOpacity>
          ) : null}
          {PRESET_AMOUNTS.map((preset) => (
            <TouchableOpacity
              key={preset}
              style={styles.quickChip}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                const cur = Number(amountStr) || 0;
                setAmountStr(String(cur + preset));
                if (error) setError('');
              }}
              accessibilityRole="button"
              accessibilityLabel={`Add ${preset}`}
            >
              <Text style={styles.quickChipText}>+{preset}</Text>
            </TouchableOpacity>
          ))}
        </View>

        <TextInput
          ref={notesRef}
          style={styles.notesInput}
          placeholder="Reason or note (optional, e.g. Dinner, Rent, UPI)"
          placeholderTextColor={colors.text.muted}
          returnKeyType="done"
          value={notes}
          onChangeText={setNotes}
          onSubmitEditing={handleConfirm}
          accessibilityLabel="Reason or note"
        />

        {direction === 'gave' && canSettleCounterBalance && intent === 'settle_first' ? (
          <View style={styles.spendingToggleRow}>
            <View style={styles.spendingToggleTextWrap}>
              <Text style={styles.spendingToggleTitle}>Log repayment in Daily Spending</Text>
              <Text style={styles.spendingToggleSub}>Tracks debt repayment under Debt & EMI</Text>
            </View>
            <Switch
              value={logToSpending}
              onValueChange={setLogToSpending}
              accessibilityLabel="Log repayment in Daily Spending"
              trackColor={{
                false: isDark ? 'rgba(255,255,255,0.12)' : '#CBD5E1',
                true: colors.accent.green,
              }}
              thumbColor="#FFFFFF"
            />
          </View>
        ) : null}

        <GlassButton
          title={saving ? 'Saving...' : direction === 'gave' ? 'Save You Gave' : 'Save You Got'}
          variant={direction === 'gave' ? 'danger' : 'primary'}
          size="large"
          loading={saving}
          onPress={handleConfirm}
          leftIcon={
            <Ionicons
              name={direction === 'gave' ? 'arrow-up-circle-outline' : 'arrow-down-circle-outline'}
              size={19}
              color={direction === 'gave' ? colors.accent.red : '#FFFFFF'}
            />
          }
          style={undefined}
          gradientColors={
            direction === 'got' ? [colors.accent.green, colors.accent.green] : undefined
          }
        />
      </ScrollView>
    </MotionSheet>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    sheetPadding: {
      paddingHorizontal: 18,
    },
    scrollContent: {
      gap: 12,
      paddingBottom: 4,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 10,
    },
    headerTextWrap: {
      flex: 1,
    },
    title: {
      fontSize: 17,
      fontWeight: '800',
    },
    subtitle: {
      color: colors.text.muted,
      fontSize: 11.5,
      marginTop: 2,
    },
    closeBtn: {
      width: 34,
      height: 34,
      borderRadius: 17,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignItems: 'center',
      justifyContent: 'center',
    },
    intentRow: {
      flexDirection: 'row',
      position: 'relative',
      padding: 4,
      borderRadius: 12,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    intentCapsule: {
      position: 'absolute',
      left: 4,
      top: 4,
      bottom: 4,
      borderRadius: 9,
    },
    intentPill: {
      flex: 1,
      paddingVertical: 9,
      borderRadius: 9,
      alignItems: 'center',
      zIndex: 1,
    },
    intentText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
    },
    intentTextActive: {
      color: '#FFFFFF',
    },
    amountInputWrap: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
      borderRadius: 16,
      borderWidth: 1.5,
      backgroundColor: colors.glass.card,
      paddingHorizontal: 14,
      height: 58,
    },
    currencyTag: {
      fontSize: 15,
      fontWeight: '800',
    },
    amountInput: {
      flex: 1,
      color: colors.text.primary,
      fontSize: 26,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    errorText: {
      color: colors.accent.red,
      fontSize: 12,
      fontWeight: '600',
      marginTop: -6,
    },
    chipsRow: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      gap: 8,
    },
    quickChip: {
      paddingHorizontal: 11,
      paddingVertical: 7,
      borderRadius: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    quickChipText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
      fontVariant: ['tabular-nums'],
    },
    notesInput: {
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      borderRadius: 14,
      paddingHorizontal: 14,
      paddingVertical: 11,
      color: colors.text.primary,
      fontSize: 13.5,
    },
    spendingToggleRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      borderRadius: 14,
      paddingHorizontal: 12,
      paddingVertical: 10,
    },
    spendingToggleTextWrap: {
      flex: 1,
    },
    spendingToggleTitle: {
      color: colors.text.primary,
      fontSize: 12.5,
      fontWeight: '700',
    },
    spendingToggleSub: {
      color: colors.text.muted,
      fontSize: 11,
      marginTop: 1,
    },
  });
