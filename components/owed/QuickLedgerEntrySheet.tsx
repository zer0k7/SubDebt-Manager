import React, { useEffect, useState } from 'react';
import {
  View,
  Text,
  StyleSheet,
  Modal,
  TouchableOpacity,
  TextInput,
  Switch,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../../hooks/useTheme';
import { useSettings } from '../../context/SettingsContext';
import { LedgerDirection } from '../../utils/personLedger';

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
  const insets = useSafeAreaInsets();
  const styles = getStyles(colors, isDark);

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

  useEffect(() => {
    if (visible) {
      setAmountStr('');
      setNotes('');
      setIntent(canSettleCounterBalance ? 'settle_first' : 'new_record');
      setLogToSpending(false);
      setError('');
    }
  }, [visible, direction, canSettleCounterBalance]);

  const accent = direction === 'gave' ? colors.accent.red : colors.accent.green;

  const handleConfirm = async () => {
    const parsed = Number(amountStr.trim());
    if (!amountStr.trim() || isNaN(parsed) || parsed <= 0) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      setError('Enter a valid amount greater than 0.');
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

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onClose}>
      <View style={styles.overlay}>
        <TouchableOpacity style={styles.backdrop} activeOpacity={1} onPress={onClose} />
        <View style={[styles.sheet, { paddingBottom: Math.max(insets.bottom, 16) }]}>
          <View style={styles.handle} />

          <View style={styles.header}>
            <View style={{ flex: 1 }}>
              <Text style={[styles.title, { color: accent }]}>
                {direction === 'gave' ? `You Gave to ${personName}` : `You Got from ${personName}`}
              </Text>
              <Text style={styles.subtitle}>
                {direction === 'gave'
                  ? 'Records an outflow: settles open debts or lends money'
                  : 'Records an inflow: collects lent money or borrows'}
              </Text>
            </View>
            <TouchableOpacity style={styles.closeBtn} onPress={onClose}>
              <Ionicons name="close" size={18} color={colors.text.tertiary} />
            </TouchableOpacity>
          </View>

          {canSettleCounterBalance ? (
            <View style={styles.intentRow}>
              <TouchableOpacity
                style={[styles.intentPill, intent === 'settle_first' && { backgroundColor: accent }]}
                onPress={() => {
                  Haptics.selectionAsync();
                  setIntent('settle_first');
                }}
              >
                <Text style={[styles.intentText, intent === 'settle_first' && { color: '#FFFFFF' }]}>
                  {direction === 'gave' ? 'Settle My Debt' : 'Receive Payment'}
                </Text>
              </TouchableOpacity>

              <TouchableOpacity
                style={[styles.intentPill, intent === 'new_record' && { backgroundColor: accent }]}
                onPress={() => {
                  Haptics.selectionAsync();
                  setIntent('new_record');
                }}
              >
                <Text style={[styles.intentText, intent === 'new_record' && { color: '#FFFFFF' }]}>
                  {direction === 'gave' ? 'Separate New Loan' : 'Separate New Borrow'}
                </Text>
              </TouchableOpacity>
            </View>
          ) : null}

          <View style={[styles.amountInputWrap, { borderColor: error ? colors.accent.red : `${accent}55` }]}>
            <Text style={[styles.currencyTag, { color: accent }]}>{currencyCode}</Text>
            <TextInput
              style={styles.amountInput}
              placeholder="0.00"
              placeholderTextColor={colors.text.muted}
              keyboardType="decimal-pad"
              autoFocus
              value={amountStr}
              onChangeText={(val) => {
                setAmountStr(val.replace(/[^0-9.]/g, ''));
                if (error) setError('');
              }}
            />
          </View>
          {error ? <Text style={styles.errorText}>{error}</Text> : null}

          <View style={styles.chipsRow}>
            {canSettleCounterBalance && counterBalance > 0 ? (
              <TouchableOpacity
                style={[styles.quickChip, { borderColor: `${accent}55`, backgroundColor: `${accent}16` }]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setAmountStr(String(Math.round(counterBalance * 100) / 100));
                }}
              >
                <Text style={[styles.quickChipText, { color: accent }]}>
                  Settle {formatCurrency(counterBalance, currencyCode)}
                </Text>
              </TouchableOpacity>
            ) : null}
            {[100, 500, 1000, 2000].map((preset) => (
              <TouchableOpacity
                key={preset}
                style={styles.quickChip}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  const cur = Number(amountStr) || 0;
                  setAmountStr(String(cur + preset));
                }}
              >
                <Text style={styles.quickChipText}>+{preset}</Text>
              </TouchableOpacity>
            ))}
          </View>

          <TextInput
            style={styles.notesInput}
            placeholder="Reason or note (optional, e.g. Dinner, Rent, UPI)"
            placeholderTextColor={colors.text.muted}
            value={notes}
            onChangeText={setNotes}
          />

          {direction === 'gave' && canSettleCounterBalance && intent === 'settle_first' ? (
            <View style={styles.spendingToggleRow}>
              <View style={{ flex: 1 }}>
                <Text style={styles.spendingToggleTitle}>Log repayment in Daily Spending</Text>
                <Text style={styles.spendingToggleSub}>Tracks debt repayment under Debt & EMI</Text>
              </View>
              <Switch
                value={logToSpending}
                onValueChange={setLogToSpending}
                trackColor={{
                  false: isDark ? 'rgba(255,255,255,0.12)' : '#CBD5E1',
                  true: colors.accent.green,
                }}
                thumbColor="#FFFFFF"
              />
            </View>
          ) : null}

          <TouchableOpacity
            style={[styles.submitBtn, { backgroundColor: accent }, saving && { opacity: 0.65 }]}
            onPress={handleConfirm}
            disabled={saving}
            activeOpacity={0.85}
          >
            <Ionicons
              name={direction === 'gave' ? 'arrow-up-circle-outline' : 'arrow-down-circle-outline'}
              size={19}
              color="#FFFFFF"
            />
            <Text style={styles.submitBtnText}>
              {saving ? 'Saving...' : direction === 'gave' ? 'Save You Gave' : 'Save You Got'}
            </Text>
          </TouchableOpacity>
        </View>
      </View>
    </Modal>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    overlay: {
      flex: 1,
      justifyContent: 'flex-end',
      backgroundColor: 'rgba(0, 0, 0, 0.7)',
    },
    backdrop: {
      ...StyleSheet.absoluteFillObject,
    },
    sheet: {
      backgroundColor: colors.background.primary,
      borderTopLeftRadius: 28,
      borderTopRightRadius: 28,
      paddingHorizontal: 18,
      paddingTop: 12,
      borderTopWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 12,
    },
    handle: {
      width: 40,
      height: 4,
      borderRadius: 2,
      backgroundColor: isDark ? 'rgba(255,255,255,0.2)' : 'rgba(0,0,0,0.18)',
      alignSelf: 'center',
      marginBottom: 4,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 10,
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
      alignItems: 'center',
      justifyContent: 'center',
    },
    intentRow: {
      flexDirection: 'row',
      gap: 8,
      padding: 4,
      borderRadius: 12,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    intentPill: {
      flex: 1,
      paddingVertical: 8,
      borderRadius: 9,
      alignItems: 'center',
    },
    intentText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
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
      paddingVertical: 6,
      borderRadius: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    quickChipText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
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
    submitBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 8,
      paddingVertical: 14,
      borderRadius: 16,
      marginTop: 2,
    },
    submitBtnText: {
      color: '#FFFFFF',
      fontSize: 15,
      fontWeight: '800',
    },
  });
