import React, { useState } from 'react';
import { Modal, Pressable, ScrollView, StyleSheet, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';
import { overlayScrim } from '../constants/colors';
import { MONTHS, WEEKDAYS } from '../constants/calendar';
import { calendarRange } from '../utils/calendar';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';
import { CalendarGrid } from './calendar/CalendarGrid';
import { TimeControls } from './calendar/TimeControls';

export interface AppDatePickerProps {
  visible: boolean;
  date?: Date;
  mode?: 'date' | 'time';
  onConfirm: (date: Date) => void;
  onCancel: () => void;
  minimumDate?: Date;
  maximumDate?: Date;
  title?: string;
}

export function AppDatePicker(props: AppDatePickerProps) {
  return props.visible ? <PickerDialog {...props} /> : null;
}

function PickerDialog({ date, mode = 'date', onConfirm, onCancel, minimumDate, maximumDate, title }: AppDatePickerProps) {
  const { colors, isDark } = useTheme();
  const p = getHomePalette(colors, isDark);
  const action = isDark ? p.accent : colors.accent.primaryDark;
  const { reduceMotion } = useMotionConfig();
  const { width, height, fontScale } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const landscape = width - insets.left - insets.right >= 520 && height <= 500 && fontScale < 1.5;
  const compact = height < 570;
  const [today] = useState(() => new Date());
  const range = calendarRange(minimumDate, maximumDate);
  const [draft, setDraft] = useState(() => range.clamp(date ?? today));
  const valid = range.includes(draft);
  const confirm = () => {
    if (!valid) return;
    Haptics.selectionAsync();
    onConfirm(range.clamp(draft));
  };
  const time = mode === 'time';
  const summary = WEEKDAYS[draft.getDay()] + ', ' + draft.getDate() + ' ' + MONTHS[draft.getMonth()].slice(0, 3) + ' ' + draft.getFullYear();

  const header = (
    <View style={[styles.header, compact && { paddingVertical: 8 }, landscape && { borderBottomWidth: 0 }, { borderBottomColor: p.divider }]}>
      {!landscape && <View style={[styles.icon, { backgroundColor: p.accentSoft }]}>
        <Ionicons name={time ? 'time-outline' : 'calendar-outline'} color={action} size={21} />
      </View>}
      <View style={{ flex: 1 }}>
        <Text accessibilityRole="header" style={{ color: colors.text.secondary, fontSize: time ? 17 : 13, fontWeight: '600' }}>
          {title || (time ? 'Select time' : 'Select date')}
        </Text>
        {!time && <Text accessibilityLiveRegion="polite" style={[styles.summary, { color: colors.text.primary }]}>{summary}</Text>}
      </View>
    </View>
  );
  const actions = (
    <View style={[styles.actions, compact && { paddingVertical: 9 }, landscape && { flexDirection: 'column-reverse' }]}>
      <TouchableOpacity accessibilityRole="button" onPress={onCancel} style={[styles.button, landscape && { flex: 0 }, { backgroundColor: p.surfaceMuted }]}>
        <Text style={[styles.buttonText, { color: colors.text.primary }]}>Cancel</Text>
      </TouchableOpacity>
      <TouchableOpacity accessibilityRole="button" accessibilityState={{ disabled: !valid }} onPress={confirm} disabled={!valid}
        style={[styles.button, { flex: landscape ? 0 : 1.25, backgroundColor: action, opacity: valid ? 1 : 0.4 }]}>
        <Text style={[styles.buttonText, { color: getContrastInk(action) }]}>{time ? 'Set time' : 'Set date'}</Text>
      </TouchableOpacity>
    </View>
  );

  return (
    <Modal visible transparent statusBarTranslucent animationType={reduceMotion ? 'none' : 'fade'} onRequestClose={onCancel}>
      <View style={[styles.overlay, { paddingTop: insets.top + 8, paddingBottom: insets.bottom + 8,
        paddingHorizontal: Math.max(12, insets.left, insets.right) }]}>
        <Pressable accessibilityRole="button" accessibilityLabel="Dismiss picker" onPress={onCancel} style={StyleSheet.absoluteFill} />
        <View accessibilityViewIsModal style={[styles.card, landscape && styles.wide, { backgroundColor: p.surface, borderColor: p.border }]}>
          {landscape && (
            <View style={[styles.sidebar, { borderColor: p.divider }]}>
              <ScrollView bounces={false} contentContainerStyle={{ flexGrow: 1, justifyContent: 'center' }}>{header}</ScrollView>
              {actions}
            </View>
          )}
          <ScrollView bounces={false} showsVerticalScrollIndicator={compact} style={landscape ? { flex: 1 } : { flexGrow: 0, flexShrink: 1 }}>
            {!landscape && header}
            {!range.valid ? <Text style={{ paddingVertical: 20, color: colors.text.secondary }}>No dates available in this range.</Text> :
              time ? <TimeControls date={draft} onChange={setDraft} /> :
                <CalendarGrid draft={draft} today={today} range={range} reduced={reduceMotion} landscape={landscape} onChange={setDraft} />}
          </ScrollView>
          {!landscape && actions}
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  overlay: { flex: 1, backgroundColor: overlayScrim, alignItems: 'center', justifyContent: 'center' },
  card: { width: '100%', maxWidth: 372, maxHeight: '100%', flexShrink: 1, borderRadius: 26, borderWidth: 1, paddingHorizontal: 15 },
  wide: { maxWidth: 590, flexDirection: 'row', gap: 14 },
  sidebar: { width: '32%', borderRightWidth: 1, paddingRight: 14 },
  header: { flexDirection: 'row', gap: 12, alignItems: 'center', paddingVertical: 15, borderBottomWidth: 1 },
  icon: { width: 42, height: 42, borderRadius: 14, alignItems: 'center', justifyContent: 'center' },
  summary: { fontWeight: '700', fontSize: 18, marginTop: 2 },
  actions: { flexDirection: 'row', paddingVertical: 15, gap: 10 },
  button: { flex: 1, minHeight: 46, padding: 8, alignItems: 'center', justifyContent: 'center', borderRadius: 15 },
  buttonText: { textAlign: 'center', fontSize: 15, fontWeight: '700' },
});
