import React, { useEffect, useMemo, useState } from 'react';
import { StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { DEFAULT_PREFERENCES, MAX_CUSTOM_LEAD_DAYS } from '../../constants/notifications';
import { NotificationPreferences, ReminderMode } from '../../types/notifications';
import { getNotificationEngine } from '../../utils/notificationEngine';
import {
  inferReminderMode,
  offsetsFromReminderMode,
  previewItemReminders,
} from '../../utils/notificationPlanner';
import { getDeviceLocale, getDeviceTimeZone, isValidTimeString } from '../../utils/notificationDate';

interface ItemReminderControlsProps {
  kind: 'subscription' | 'bill' | 'recharge' | 'debt' | 'credit';
  targetDate: string | null | undefined;
  reminderDays: number[];
  reminderEnabled?: boolean;
  onChange: (nextOffsets: number[], nextEnabled: boolean) => void;
  isActive?: boolean;
  isCompleted?: boolean;
  isTrial?: boolean;
  cutoffTime?: string;
  onCutoffTimeChange?: (val: string) => void;
  showCutoffInput?: boolean;
  label?: string;
}

const MODE_OPTIONS: Array<{ key: ReminderMode; label: string }> = [
  { key: 'off', label: 'Off' },
  { key: 'same_day', label: 'Same day' },
  { key: 'advance', label: '1 day before' },
  { key: 'both', label: 'Both' },
  { key: 'custom', label: 'Custom' },
];

export const ItemReminderControls: React.FC<ItemReminderControlsProps> = ({
  kind,
  targetDate,
  reminderDays,
  reminderEnabled = true,
  onChange,
  isActive = true,
  isCompleted = false,
  isTrial = false,
  cutoffTime,
  onCutoffTimeChange,
  showCutoffInput = false,
  label = 'Reminder',
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);

  const [prefs, setPrefs] = useState<NotificationPreferences>(DEFAULT_PREFERENCES);
  const mode = inferReminderMode(reminderDays, reminderEnabled);
  const [customDaysInput, setCustomDaysInput] = useState(
    mode === 'custom' && reminderDays.length > 0 ? String(reminderDays[0]) : '3'
  );

  useEffect(() => {
    getNotificationEngine()
      .getPreferences()
      .then(setPrefs)
      .catch(() => {});
  }, []);

  const preview = useMemo(() => {
    return previewItemReminders({
      preferences: prefs,
      timeZone: getDeviceTimeZone(),
      locale: getDeviceLocale(),
      nowMs: Date.now(),
      kind,
      targetDate,
      isActive,
      isCompleted,
      isTrial,
      cutoffTime: cutoffTime && isValidTimeString(cutoffTime) ? cutoffTime : undefined,
      reminderDaysBefore: reminderDays,
      reminderEnabled,
    });
  }, [prefs, kind, targetDate, isActive, isCompleted, isTrial, cutoffTime, reminderDays, reminderEnabled]);

  const handleSelectMode = (nextMode: ReminderMode) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    if (nextMode === 'off') {
      onChange([], false);
      return;
    }
    const parsedCustom = parseInt(customDaysInput, 10);
    const nextOffsets = offsetsFromReminderMode(
      nextMode,
      Number.isFinite(parsedCustom) ? parsedCustom : 3
    );
    onChange(nextOffsets, true);
  };

  const handleCustomDaysChange = (text: string) => {
    const digits = text.replace(/[^0-9]/g, '');
    setCustomDaysInput(digits);
    const num = parseInt(digits, 10);
    if (Number.isFinite(num) && num >= 0 && num <= MAX_CUSTOM_LEAD_DAYS) {
      onChange([num], true);
    }
  };

  const statusColor =
    preview.status === 'scheduled'
      ? colors.accent.green
      : preview.status === 'past_time' || preview.status === 'expired'
      ? colors.accent.amber
      : colors.text.muted;

  return (
    <View style={styles.wrap}>
      <Text style={styles.label}>{label}</Text>
      <View style={styles.chipRow}>
        {MODE_OPTIONS.map((opt) => {
          const active = mode === opt.key;
          return (
            <TouchableOpacity
              key={opt.key}
              style={[styles.chip, active && styles.chipActive]}
              onPress={() => handleSelectMode(opt.key)}
              activeOpacity={0.75}
              accessibilityRole="button"
              accessibilityState={{ selected: active }}
            >
              <Text style={[styles.chipText, active && styles.chipTextActive]}>{opt.label}</Text>
            </TouchableOpacity>
          );
        })}
      </View>

      {mode === 'custom' && (
        <View style={styles.customRow}>
          <Text style={styles.customLabel}>Days before (0 to {MAX_CUSTOM_LEAD_DAYS})</Text>
          <TextInput
            style={styles.customInput}
            value={customDaysInput}
            onChangeText={handleCustomDaysChange}
            keyboardType="number-pad"
            maxLength={2}
            placeholder="3"
            placeholderTextColor={colors.text.muted}
          />
        </View>
      )}

      {showCutoffInput && onCutoffTimeChange && (
        <View style={styles.customRow}>
          <Text style={styles.customLabel}>Cutoff time (HH:mm, optional)</Text>
          <TextInput
            style={[styles.customInput, { width: 78 }]}
            value={cutoffTime || ''}
            onChangeText={onCutoffTimeChange}
            placeholder="18:00"
            placeholderTextColor={colors.text.muted}
            maxLength={5}
            autoCapitalize="none"
          />
        </View>
      )}

      <View style={styles.previewRow}>
        <Ionicons
          name={preview.status === 'scheduled' ? 'notifications-outline' : 'information-circle-outline'}
          size={14}
          color={statusColor}
        />
        <Text style={[styles.previewText, { color: statusColor }]}>{preview.statusMessage}</Text>
      </View>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    wrap: {
      marginTop: 12,
      marginBottom: 8,
    },
    label: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
      textTransform: 'uppercase',
      letterSpacing: 0.5,
      marginBottom: 8,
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
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    chipActive: {
      backgroundColor: colors.accent.alpha(0.16),
      borderColor: colors.accent.primary,
    },
    chipText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '600',
    },
    chipTextActive: {
      color: colors.accent.primary,
      fontWeight: '700',
    },
    customRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginTop: 10,
      paddingHorizontal: 12,
      paddingVertical: 8,
      borderRadius: 12,
      backgroundColor: colors.glass.card,
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    customLabel: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '500',
    },
    customInput: {
      width: 56,
      height: 34,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.04)',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      color: colors.text.primary,
      textAlign: 'center',
      fontSize: 13,
      fontWeight: '700',
    },
    previewRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      marginTop: 8,
      paddingHorizontal: 4,
    },
    previewText: {
      fontSize: 11.5,
      fontWeight: '500',
      flex: 1,
    },
  });
