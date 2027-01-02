import React from 'react';
import { StyleSheet, Switch, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  AppLockTimeout,
  LOCK_TIMEOUT_OPTIONS,
  getTimeoutLabel,
} from '../../constants/security';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette, getContrastInk } from '../../utils/homeFormat';
import {
  SettingsActionButton,
  SettingsBadge,
  SettingsRow,
  SettingsSectionCard,
} from './SettingsPrimitives';

interface SettingsSecuritySectionProps {
  palette: HomePalette;
  isCompact: boolean;
  isLockEnabled: boolean;
  biometricEnabled: boolean;
  biometricAvailable: boolean;
  hasPin: boolean;
  lockTimeout: AppLockTimeout;
  privacyScreenEnabled: boolean;
  hasMasterPassword: boolean;
  onToggleAppLock: (next: boolean) => void;
  onEnableWithBiometric: () => void;
  onToggleBiometric: (next: boolean) => void;
  onPressPin: () => void;
  onRemovePin: () => void;
  onChangeTimeout: (timeout: AppLockTimeout) => void;
  onLockNow: () => void;
  onTogglePrivacyScreen: (value: boolean) => void;
  onOpenMasterPassword: () => void;
}

export const SettingsSecuritySection: React.FC<SettingsSecuritySectionProps> = ({
  palette,
  isCompact,
  isLockEnabled,
  biometricEnabled,
  biometricAvailable,
  hasPin,
  lockTimeout,
  privacyScreenEnabled,
  hasMasterPassword,
  onToggleAppLock,
  onEnableWithBiometric,
  onToggleBiometric,
  onPressPin,
  onRemovePin,
  onChangeTimeout,
  onLockNow,
  onTogglePrivacyScreen,
  onOpenMasterPassword,
}) => {
  const { colors, isDark } = useTheme();
  const trackOff = isDark ? 'rgba(255, 255, 255, 0.14)' : 'rgba(15, 23, 42, 0.14)';
  const activeChipInk = getContrastInk(palette.accent);
  const canRemovePin = hasPin && biometricEnabled && biometricAvailable;

  return (
    <SettingsSectionCard
      title="Security & Privacy"
      subtitle="App lock, timeout & encryption"
      palette={palette}
      isCompact={isCompact}
      rightSlot={
        <SettingsBadge
          label={isLockEnabled ? 'Locked' : 'Off'}
          color={isLockEnabled ? palette.pos : colors.text.muted}
          backgroundColor={isLockEnabled ? palette.posBg : palette.surfaceMuted}
        />
      }
    >
      <SettingsRow
        icon="lock-closed-outline"
        title="App lock"
        subtitle={
          isLockEnabled
            ? `Auto-locks: ${getTimeoutLabel(lockTimeout)}`
            : 'Protect SubDebt with PIN or biometrics'
        }
        palette={palette}
        iconColor={isLockEnabled ? palette.pos : palette.accent}
        iconBg={isLockEnabled ? palette.posBg : palette.accentSoft}
        rightSlot={
          <Switch
            value={isLockEnabled}
            onValueChange={(val) => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onToggleAppLock(val);
            }}
            trackColor={{ false: trackOff, true: palette.accent }}
            thumbColor="#FFFFFF"
          />
        }
      >
        {!isLockEnabled ? (
          <View style={styles.setupBtns}>
            <SettingsActionButton
              label="Set 4-digit PIN"
              icon="keypad-outline"
              palette={palette}
              variant="soft"
              flex
              onPress={onPressPin}
            />
            {biometricAvailable ? (
              <SettingsActionButton
                label="Use biometrics"
                icon="finger-print-outline"
                palette={palette}
                variant="neutral"
                flex
                onPress={onEnableWithBiometric}
              />
            ) : null}
          </View>
        ) : null}
      </SettingsRow>

      {isLockEnabled ? (
        <>
          <SettingsRow
            icon="finger-print-outline"
            title="Biometric unlock"
            subtitle={
              biometricAvailable
                ? 'Fingerprint or face unlock'
                : 'No biometrics enrolled on this device'
            }
            palette={palette}
            disabledVisual={!biometricAvailable && !biometricEnabled}
            rightSlot={
              <Switch
                value={biometricEnabled}
                disabled={!biometricAvailable && !biometricEnabled}
                onValueChange={(val) => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  onToggleBiometric(val);
                }}
                trackColor={{ false: trackOff, true: palette.accent }}
                thumbColor="#FFFFFF"
              />
            }
          />

          <SettingsRow
            icon="keypad-outline"
            title={hasPin ? 'Change 4-digit PIN' : 'Add 4-digit PIN'}
            subtitle={
              hasPin
                ? 'Fallback PIN when biometrics fail'
                : 'Recommended backup unlock method'
            }
            palette={palette}
            badge={
              hasPin ? (
                <SettingsBadge
                  label="Set"
                  color={palette.pos}
                  backgroundColor={palette.posBg}
                />
              ) : undefined
            }
            onPress={onPressPin}
            rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
          >
            {canRemovePin ? (
              <TouchableOpacity
                style={[styles.removePinBtn, { backgroundColor: palette.negBg }]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  onRemovePin();
                }}
                activeOpacity={0.76}
              >
                <Ionicons name="trash-outline" size={13} color={palette.neg} />
                <Text style={[styles.removePinText, { color: palette.neg }]}>Remove PIN</Text>
              </TouchableOpacity>
            ) : null}
          </SettingsRow>

          <SettingsRow
            icon="timer-outline"
            title="Auto-lock delay"
            subtitle="Choose when SubDebt asks to unlock again"
            palette={palette}
          >
            <View style={styles.chipRow}>
              {LOCK_TIMEOUT_OPTIONS.map((opt) => {
                const active = lockTimeout === opt.value;
                return (
                  <TouchableOpacity
                    key={opt.value}
                    style={[
                      styles.chip,
                      { backgroundColor: active ? palette.accent : palette.surfaceMuted },
                    ]}
                    onPress={() => {
                      Haptics.selectionAsync();
                      onChangeTimeout(opt.value);
                    }}
                    activeOpacity={0.78}
                    accessibilityRole="button"
                    accessibilityState={{ selected: active }}
                  >
                    <Text
                      style={[
                        styles.chipText,
                        { color: active ? activeChipInk : colors.text.secondary },
                      ]}
                    >
                      {opt.label}
                    </Text>
                  </TouchableOpacity>
                );
              })}
            </View>
          </SettingsRow>

          <SettingsRow
            icon="shield-outline"
            title="Lock now"
            subtitle="Test your unlock screen immediately"
            palette={palette}
            onPress={onLockNow}
            rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
          />
        </>
      ) : null}

      <SettingsRow
        icon="eye-off-outline"
        title="Privacy shield"
        subtitle="Hide balances in the recent apps switcher"
        palette={palette}
        rightSlot={
          <Switch
            value={privacyScreenEnabled}
            onValueChange={onTogglePrivacyScreen}
            trackColor={{ false: trackOff, true: palette.accent }}
            thumbColor="#FFFFFF"
          />
        }
      />

      <SettingsRow
        icon="key-outline"
        title="Master password"
        subtitle={
          hasMasterPassword
            ? 'Exports & cloud backups use AES-256-GCM'
            : 'Encrypt local exports and cloud backups'
        }
        palette={palette}
        iconColor={hasMasterPassword ? palette.pos : palette.accent}
        iconBg={hasMasterPassword ? palette.posBg : palette.accentSoft}
        showDivider={false}
        badge={
          <SettingsBadge
            label={hasMasterPassword ? 'Active' : 'Not set'}
            color={hasMasterPassword ? palette.pos : colors.text.muted}
            backgroundColor={hasMasterPassword ? palette.posBg : palette.surfaceMuted}
          />
        }
        onPress={onOpenMasterPassword}
        rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
      />
    </SettingsSectionCard>
  );
};

const styles = StyleSheet.create({
  setupBtns: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  chipRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  chip: {
    paddingHorizontal: 11,
    paddingVertical: 7,
    borderRadius: 10,
  },
  chipText: {
    fontSize: 12,
    fontWeight: '600',
  },
  removePinBtn: {
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 9,
  },
  removePinText: {
    fontSize: 12,
    fontWeight: '700',
  },
});
