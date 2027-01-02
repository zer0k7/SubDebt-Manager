import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Modal,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSequence,
  withTiming,
} from 'react-native-reanimated';
import { Ionicons } from '@expo/vector-icons';
import * as SplashScreen from 'expo-splash-screen';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { MAX_PIN_ATTEMPTS, PIN_COOLDOWN_MS, PIN_LENGTH } from '../constants/security';
import { useTheme } from '../hooks/useTheme';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';

interface SecurityLockOverlayProps {
  visible: boolean;
  hasPin: boolean;
  allowBiometric: boolean;
  biometricAvailable: boolean;
  onVerifyPin: (pin: string) => Promise<boolean>;
  onRequestBiometric: () => Promise<boolean>;
  onUnlockSuccess: () => void;
}

const KEYPAD_ROWS = [
  ['1', '2', '3'],
  ['4', '5', '6'],
  ['7', '8', '9'],
] as const;

export const SecurityLockOverlay: React.FC<SecurityLockOverlayProps> = ({
  visible,
  hasPin,
  allowBiometric,
  biometricAvailable,
  onVerifyPin,
  onRequestBiometric,
  onUnlockSuccess,
}) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const insets = useSafeAreaInsets();

  const [enteredPin, setEnteredPin] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [attempts, setAttempts] = useState(0);
  const [cooldownUntil, setCooldownUntil] = useState<number | null>(null);
  const [cooldownSeconds, setCooldownSeconds] = useState(0);
  const [verifying, setVerifying] = useState(false);

  const autoPromptedRef = useRef(false);
  const shakeX = useSharedValue(0);

  const shakeStyle = useAnimatedStyle(() => ({
    transform: [{ translateX: shakeX.value }],
  }));

  const triggerShake = useCallback(() => {
    shakeX.value = withSequence(
      withTiming(-10, { duration: 45 }),
      withTiming(10, { duration: 45 }),
      withTiming(-7, { duration: 45 }),
      withTiming(7, { duration: 45 }),
      withTiming(0, { duration: 45 })
    );
  }, [shakeX]);

  const handleBiometricPress = useCallback(async () => {
    if (!allowBiometric && hasPin) return;
    const ok = await onRequestBiometric();
    if (ok) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      setEnteredPin('');
      setErrorMsg('');
      setAttempts(0);
      setCooldownUntil(null);
      onUnlockSuccess();
    }
  }, [allowBiometric, hasPin, onRequestBiometric, onUnlockSuccess]);

  useEffect(() => {
    if (!visible) {
      autoPromptedRef.current = false;
      setEnteredPin('');
      setErrorMsg('');
      setVerifying(false);
      return;
    }

    if ((allowBiometric || !hasPin) && !autoPromptedRef.current) {
      autoPromptedRef.current = true;
      const timer = setTimeout(() => {
        handleBiometricPress();
      }, 180);
      return () => clearTimeout(timer);
    }
  }, [allowBiometric, handleBiometricPress, hasPin, visible]);

  useEffect(() => {
    if (!cooldownUntil) {
      setCooldownSeconds(0);
      return;
    }
    const update = () => {
      const remaining = Math.max(0, Math.ceil((cooldownUntil - Date.now()) / 1000));
      setCooldownSeconds(remaining);
      if (remaining === 0) {
        setCooldownUntil(null);
        setAttempts(0);
        setErrorMsg('');
      }
    };
    update();
    const interval = setInterval(update, 500);
    return () => clearInterval(interval);
  }, [cooldownUntil]);

  const handleKeyPress = async (digit: string) => {
    if (!hasPin || verifying || cooldownSeconds > 0 || enteredPin.length >= PIN_LENGTH) {
      return;
    }

    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const nextPin = enteredPin + digit;
    setEnteredPin(nextPin);
    setErrorMsg('');

    if (nextPin.length === PIN_LENGTH) {
      setVerifying(true);
      const valid = await onVerifyPin(nextPin);
      setVerifying(false);

      if (valid) {
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
        setEnteredPin('');
        setErrorMsg('');
        setAttempts(0);
        setCooldownUntil(null);
        onUnlockSuccess();
        return;
      }

      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      triggerShake();
      const nextAttempts = attempts + 1;
      setAttempts(nextAttempts);

      if (nextAttempts >= MAX_PIN_ATTEMPTS) {
        setCooldownUntil(Date.now() + PIN_COOLDOWN_MS);
        setErrorMsg('Too many wrong attempts.');
      } else {
        const left = MAX_PIN_ATTEMPTS - nextAttempts;
        setErrorMsg(`Incorrect PIN · ${left} ${left === 1 ? 'try' : 'tries'} left`);
      }

      setTimeout(() => setEnteredPin(''), 180);
    }
  };

  const handleDelete = () => {
    if (enteredPin.length > 0 && !verifying) {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
      setEnteredPin((prev) => prev.slice(0, -1));
      setErrorMsg('');
    }
  };

  if (!visible) return null;

  const isCoolingDown = cooldownSeconds > 0;
  const accentInk = getContrastInk(palette.accent);

  return (
    <Modal visible={visible} animationType="fade" statusBarTranslucent transparent={false}>
      <ScrollView
        onLayout={SplashScreen.hide}
        style={{ backgroundColor: palette.bg }}
        contentContainerStyle={[
          styles.container,
          {
            paddingTop: insets.top + 24,
            paddingBottom: Math.max(insets.bottom, 20) + 12,
          },
        ]}
      >
        <View style={styles.content}>
          <View style={styles.headerBlock}>
            <View style={[styles.lockCircle, { backgroundColor: palette.accentSoft }]}>
              <Ionicons name="lock-closed-outline" size={26} color={palette.accent} />
            </View>
            <Text style={[styles.title, { color: colors.text.primary }]}>SubDebt is locked</Text>
            <Text style={[styles.subtitle, { color: colors.text.muted }]}>
              {hasPin && allowBiometric && biometricAvailable
                ? 'Enter your PIN or use biometrics'
                : hasPin
                ? 'Enter your 4-digit PIN'
                : 'Unlock with your device security'}
            </Text>
          </View>

          {hasPin ? (
            <>
              <Animated.View style={[styles.dotsRow, shakeStyle]}>
                {Array.from({ length: PIN_LENGTH }).map((_, i) => {
                  const filled = enteredPin.length > i;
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
              </Animated.View>

              <View style={styles.feedbackSlot}>
                {isCoolingDown ? (
                  <Text style={[styles.errorText, { color: palette.neg }]}>
                    Try again in {cooldownSeconds}s
                  </Text>
                ) : errorMsg ? (
                  <Text style={[styles.errorText, { color: palette.neg }]}>{errorMsg}</Text>
                ) : null}
              </View>

              <View style={styles.keypad}>
                {KEYPAD_ROWS.map((row, rowIdx) => (
                  <View key={rowIdx} style={styles.keypadRow}>
                    {row.map((num) => (
                      <TouchableOpacity
                        key={num}
                        style={[
                          styles.keyBtn,
                          { backgroundColor: palette.surface, borderColor: palette.border },
                          isCoolingDown && styles.keyDisabled,
                        ]}
                        disabled={isCoolingDown || verifying}
                        onPress={() => handleKeyPress(num)}
                        activeOpacity={0.72}
                        accessibilityRole="button"
                        accessibilityLabel={num}
                      >
                        <Text style={[styles.keyText, { color: colors.text.primary }]}>{num}</Text>
                      </TouchableOpacity>
                    ))}
                  </View>
                ))}

                <View style={styles.keypadRow}>
                  {allowBiometric && biometricAvailable ? (
                    <TouchableOpacity
                      style={[styles.keyBtn, { backgroundColor: palette.accentSoft }]}
                      onPress={handleBiometricPress}
                      activeOpacity={0.72}
                      accessibilityRole="button"
                      accessibilityLabel="Unlock with biometrics"
                    >
                      <Ionicons name="finger-print-outline" size={24} color={palette.accent} />
                    </TouchableOpacity>
                  ) : (
                    <View style={styles.keySpacer} />
                  )}

                  <TouchableOpacity
                    style={[
                      styles.keyBtn,
                      { backgroundColor: palette.surface, borderColor: palette.border },
                      isCoolingDown && styles.keyDisabled,
                    ]}
                    disabled={isCoolingDown || verifying}
                    onPress={() => handleKeyPress('0')}
                    activeOpacity={0.72}
                    accessibilityRole="button"
                    accessibilityLabel="0"
                  >
                    <Text style={[styles.keyText, { color: colors.text.primary }]}>0</Text>
                  </TouchableOpacity>

                  <TouchableOpacity
                    style={[styles.keyBtn, { backgroundColor: palette.surfaceMuted }]}
                    disabled={enteredPin.length === 0 || verifying}
                    onPress={handleDelete}
                    activeOpacity={0.72}
                    accessibilityRole="button"
                    accessibilityLabel="Delete digit"
                  >
                    <Ionicons
                      name="backspace-outline"
                      size={22}
                      color={enteredPin.length > 0 ? colors.text.primary : colors.text.muted}
                    />
                  </TouchableOpacity>
                </View>
              </View>
            </>
          ) : (
            <View style={styles.bioOnlyBlock}>
              <TouchableOpacity
                style={[styles.bioPrimaryBtn, { backgroundColor: palette.accent }]}
                onPress={handleBiometricPress}
                activeOpacity={0.82}
                accessibilityRole="button"
                accessibilityLabel="Unlock SubDebt"
              >
                <Ionicons name="finger-print-outline" size={22} color={accentInk} />
                <Text style={[styles.bioPrimaryText, { color: accentInk }]}>
                  {biometricAvailable ? 'Unlock with biometrics' : 'Unlock with device lock'}
                </Text>
              </TouchableOpacity>
              {!biometricAvailable ? (
                <Text style={[styles.bioHint, { color: colors.text.muted }]}>
                  Biometrics unavailable. Use your phone PIN, pattern, or password to unlock.
                </Text>
              ) : null}
            </View>
          )}
        </View>
      </ScrollView>
    </Modal>
  );
};

const styles = StyleSheet.create({
  container: {
    flexGrow: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 24,
  },
  content: {
    width: '100%',
    maxWidth: 320,
    alignItems: 'center',
    gap: 16,
  },
  headerBlock: {
    alignItems: 'center',
    gap: 8,
  },
  lockCircle: {
    width: 56,
    height: 56,
    borderRadius: 28,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 4,
  },
  title: {
    fontSize: 22,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  subtitle: {
    fontSize: 13,
    fontWeight: '500',
    textAlign: 'center',
  },
  dotsRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
    marginTop: 6,
  },
  dot: {
    width: 14,
    height: 14,
    borderRadius: 7,
    borderWidth: 1.5,
  },
  feedbackSlot: {
    minHeight: 18,
    alignItems: 'center',
    justifyContent: 'center',
  },
  errorText: {
    fontSize: 12.5,
    fontWeight: '600',
  },
  keypad: {
    width: '100%',
    gap: 12,
    marginTop: 4,
  },
  keypadRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingHorizontal: 12,
  },
  keyBtn: {
    width: 64,
    height: 64,
    borderRadius: 32,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  keySpacer: {
    width: 64,
    height: 64,
  },
  keyDisabled: {
    opacity: 0.42,
  },
  keyText: {
    fontSize: 24,
    fontWeight: '600',
    fontVariant: ['tabular-nums'],
  },
  bioOnlyBlock: {
    width: '100%',
    alignItems: 'center',
    gap: 12,
    marginTop: 12,
  },
  bioPrimaryBtn: {
    width: '100%',
    height: 48,
    borderRadius: 14,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
  },
  bioPrimaryText: {
    fontSize: 14.5,
    fontWeight: '700',
  },
  bioHint: {
    fontSize: 12,
    lineHeight: 17,
    textAlign: 'center',
  },
});
