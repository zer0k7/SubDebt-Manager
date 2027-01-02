import React, { useEffect, useMemo, useState } from 'react';
import {
  Modal,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { PIN_LENGTH } from '../../constants/security';
import { useTheme } from '../../hooks/useTheme';
import { getHomePalette } from '../../utils/homeFormat';

export type PinModalMode = 'setup' | 'verify' | 'change';

interface PinSetupModalProps {
  visible: boolean;
  mode: PinModalMode;
  title?: string;
  subtitle?: string;
  onClose: () => void;
  onVerifyCurrent?: (pin: string) => Promise<boolean>;
  onComplete: (pin: string) => Promise<void> | void;
}

const KEYPAD_ROWS = [
  ['1', '2', '3'],
  ['4', '5', '6'],
  ['7', '8', '9'],
] as const;

type Step = 'verify' | 'enter' | 'confirm';

export const PinSetupModal: React.FC<PinSetupModalProps> = ({
  visible,
  mode,
  title,
  subtitle,
  onClose,
  onVerifyCurrent,
  onComplete,
}) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);

  const initialStep: Step = mode === 'setup' ? 'enter' : 'verify';
  const [step, setStep] = useState<Step>(initialStep);
  const [digits, setDigits] = useState('');
  const [firstPin, setFirstPin] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (visible) {
      setStep(mode === 'setup' ? 'enter' : 'verify');
      setDigits('');
      setFirstPin('');
      setError('');
      setBusy(false);
    }
  }, [mode, visible]);

  const resolvedTitle =
    step === 'verify'
      ? title || 'Enter current PIN'
      : step === 'confirm'
      ? 'Confirm 4-digit PIN'
      : title || 'Create 4-digit PIN';

  const resolvedSubtitle =
    step === 'verify'
      ? subtitle || 'Verify to continue'
      : step === 'confirm'
      ? 'Re-enter the same PIN to confirm'
      : subtitle || 'Used to unlock SubDebt quickly';

  const handleDigit = async (num: string) => {
    if (busy || digits.length >= PIN_LENGTH) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const next = digits + num;
    setDigits(next);
    setError('');

    if (next.length < PIN_LENGTH) return;

    if (step === 'verify') {
      if (!onVerifyCurrent) {
        await onComplete(next);
        return;
      }
      setBusy(true);
      const ok = await onVerifyCurrent(next);
      setBusy(false);
      if (!ok) {
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
        setError('Incorrect PIN. Try again.');
        setTimeout(() => setDigits(''), 180);
        return;
      }
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      if (mode === 'verify') {
        await onComplete(next);
        return;
      }
      setDigits('');
      setStep('enter');
      return;
    }

    if (step === 'enter') {
      setFirstPin(next);
      setTimeout(() => {
        setDigits('');
        setStep('confirm');
      }, 120);
      return;
    }

    if (next !== firstPin) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      setError("PINs didn't match. Try again.");
      setTimeout(() => {
        setDigits('');
        setFirstPin('');
        setStep('enter');
      }, 280);
      return;
    }

    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    setBusy(true);
    await onComplete(next);
    setBusy(false);
  };

  const handleDelete = () => {
    if (digits.length > 0 && !busy) {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
      setDigits((prev) => prev.slice(0, -1));
      setError('');
    }
  };

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onClose}>
      <View style={styles.backdrop}>
        <View
          style={[
            styles.sheet,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <View style={styles.header}>
            <View style={styles.titleBlock}>
              <Text style={[styles.title, { color: colors.text.primary }]}>{resolvedTitle}</Text>
              <Text style={[styles.subtitle, { color: colors.text.muted }]}>{resolvedSubtitle}</Text>
            </View>
            <TouchableOpacity
              style={[styles.closeBtn, { backgroundColor: palette.surfaceMuted }]}
              onPress={onClose}
              accessibilityRole="button"
              accessibilityLabel="Cancel"
            >
              <Ionicons name="close" size={18} color={colors.text.secondary} />
            </TouchableOpacity>
          </View>

          <View style={styles.dotsRow}>
            {Array.from({ length: PIN_LENGTH }).map((_, i) => {
              const filled = digits.length > i;
              return (
                <View
                  key={i}
                  style={[
                    styles.dot,
                    {
                      backgroundColor: filled ? palette.accent : palette.surfaceMuted,
                      borderColor: filled ? palette.accent : palette.border,
                    },
                  ]}
                />
              );
            })}
          </View>

          <View style={styles.errorSlot}>
            {error ? (
              <Text style={[styles.errorText, { color: palette.neg }]}>{error}</Text>
            ) : null}
          </View>

          <View style={styles.keypad}>
            {KEYPAD_ROWS.map((row, rIdx) => (
              <View key={rIdx} style={styles.keypadRow}>
                {row.map((num) => (
                  <TouchableOpacity
                    key={num}
                    style={[styles.keyBtn, { backgroundColor: palette.surfaceMuted }]}
                    onPress={() => handleDigit(num)}
                    disabled={busy}
                    activeOpacity={0.72}
                  >
                    <Text style={[styles.keyText, { color: colors.text.primary }]}>{num}</Text>
                  </TouchableOpacity>
                ))}
              </View>
            ))}

            <View style={styles.keypadRow}>
              <View style={styles.keySpacer} />
              <TouchableOpacity
                style={[styles.keyBtn, { backgroundColor: palette.surfaceMuted }]}
                onPress={() => handleDigit('0')}
                disabled={busy}
                activeOpacity={0.72}
              >
                <Text style={[styles.keyText, { color: colors.text.primary }]}>0</Text>
              </TouchableOpacity>
              <TouchableOpacity
                style={[styles.keyBtn, { backgroundColor: 'transparent' }]}
                onPress={handleDelete}
                disabled={digits.length === 0 || busy}
                activeOpacity={0.72}
              >
                <Ionicons
                  name="backspace-outline"
                  size={21}
                  color={digits.length > 0 ? colors.text.primary : colors.text.muted}
                />
              </TouchableOpacity>
            </View>
          </View>
        </View>
      </View>
    </Modal>
  );
};

const styles = StyleSheet.create({
  backdrop: {
    flex: 1,
    backgroundColor: 'rgba(0, 0, 0, 0.55)',
    alignItems: 'center',
    justifyContent: 'center',
    padding: 20,
  },
  sheet: {
    width: '100%',
    maxWidth: 340,
    borderRadius: 24,
    borderWidth: 1,
    padding: 20,
    alignItems: 'center',
    gap: 12,
  },
  header: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'flex-start',
    justifyContent: 'space-between',
    gap: 10,
  },
  titleBlock: {
    flex: 1,
    gap: 2,
  },
  title: {
    fontSize: 17,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  subtitle: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  closeBtn: {
    width: 32,
    height: 32,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
  dotsRow: {
    flexDirection: 'row',
    gap: 14,
    marginTop: 6,
  },
  dot: {
    width: 14,
    height: 14,
    borderRadius: 7,
    borderWidth: 1.5,
  },
  errorSlot: {
    minHeight: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
  errorText: {
    fontSize: 12,
    fontWeight: '600',
  },
  keypad: {
    width: '100%',
    gap: 10,
  },
  keypadRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingHorizontal: 14,
  },
  keyBtn: {
    width: 58,
    height: 58,
    borderRadius: 29,
    alignItems: 'center',
    justifyContent: 'center',
  },
  keySpacer: {
    width: 58,
    height: 58,
  },
  keyText: {
    fontSize: 22,
    fontWeight: '600',
    fontVariant: ['tabular-nums'],
  },
});
