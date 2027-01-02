import React, { useState } from 'react';
import { Animated, ScrollView, StyleSheet, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { MONTHS, WEEKDAYS, YEARS_PER_PAGE } from '../../constants/calendar';
import { useSettings } from '../../context/SettingsContext';
import { useCalendarSwipe } from '../../hooks/useCalendarSwipe';
import { useTheme } from '../../hooks/useTheme';
import { calendarPage, calendarRange, calendarShortcuts, CalendarView, dayKey, monthGrid, monthStart } from '../../utils/calendar';
import { getContrastInk, getHomePalette } from '../../utils/homeFormat';

interface GridProps {
  draft: Date;
  onChange: (date: Date) => void;
  today: Date;
  range: ReturnType<typeof calendarRange>;
  reduced: boolean;
  landscape: boolean;
}

export function CalendarGrid({ draft, onChange, today, range, reduced, landscape }: GridProps) {
  const { colors, isDark } = useTheme();
  const p = getHomePalette(colors, isDark);
  const action = isDark ? p.accent : colors.accent.primaryDark;
  const { weekStartDay } = useSettings();
  const { height, fontScale, width } = useWindowDimensions();
  const compact = height < 570;
  const rowHeight = Math.max(landscape ? 32 : compact ? 33 : height < 680 ? 36 : 41, Math.ceil(24 * fontScale));
  const [cursor, setCursor] = useState(() => monthStart(draft));
  const [view, setView] = useState<CalendarView>('days');
  const { first, months } = calendarPage(cursor, view);
  const target = (step: number) => monthStart(first, months * step);
  const canMove = (step: number) => range.overlaps(target(step), months);
  const { handlers, navigate, transform } = useCalendarSwipe(reduced, canMove, step => {
    Haptics.selectionAsync();
    setCursor(target(step));
  });
  const pick = (date: Date) => {
    if (!range.includes(date)) return;
    Haptics.selectionAsync();
    const selection = new Date(date);
    selection.setHours(draft.getHours(), draft.getMinutes(), draft.getSeconds(), draft.getMilliseconds());
    onChange(range.clamp(selection));
    setCursor(monthStart(date));
    setView('days');
  };
  const days = monthGrid(cursor, weekStartDay);
  const weeks = days[35].getMonth() === cursor.getMonth() ? 6 : 5;
  const shortcuts = calendarShortcuts(today, range);
  const year = first.getFullYear();
  const label = view === 'days' ? MONTHS[cursor.getMonth()] + ' ' + year :
    view === 'months' ? String(year) : year + ' – ' + (year + YEARS_PER_PAGE - 1);
  const arrow = (step: number) => (
    <TouchableOpacity accessibilityRole="button" disabled={!canMove(step)} accessibilityState={{ disabled: !canMove(step) }}
      accessibilityLabel={(step < 0 ? 'Previous ' : 'Next ') + (view === 'days' ? 'month' : view === 'months' ? 'year' : 'years')}
      onPress={() => navigate(step)} style={[styles.arrow, { backgroundColor: p.surfaceMuted, opacity: canMove(step) ? 1 : 0.32 }]}>
      <Ionicons name={step < 0 ? 'chevron-back' : 'chevron-forward'} size={18} color={colors.text.primary} />
    </TouchableOpacity>
  );
  return (
    <View>
      <View style={[styles.navigation, compact && { paddingVertical: 3 }]}>
        <TouchableOpacity accessibilityRole="button" onPress={() => setView(view === 'days' ? 'months' : view === 'months' ? 'years' : 'days')}
          accessibilityHint={view === 'days' ? 'Choose month' : view === 'months' ? 'Choose year' : 'Return to days'}
          style={styles.month}>
          <Text style={{ color: colors.text.primary, fontSize: 17, fontWeight: '700', flexShrink: 1 }}>{label}</Text>
          <Ionicons name={view === 'years' ? 'chevron-up' : 'chevron-down'} color={action} size={16} />
        </TouchableOpacity>
        {arrow(-1)}
        {arrow(1)}
      </View>
      <View style={{ overflow: 'hidden' }} {...handlers}>
        <Animated.View style={{ transform }}>
          {view === 'days' ? (
            <>
              <View style={styles.week}>
                {days.slice(0, 7).map(date => (
                  <Text key={date.getDay()} maxFontSizeMultiplier={1.35}
                    style={[styles.weekday, compact && { paddingVertical: 3 }, { color: colors.text.secondary }]}>
                    {WEEKDAYS[date.getDay()].slice(0, width < 350 || fontScale > 1.15 ? 2 : 3)}
                  </Text>
                ))}
              </View>
              {Array.from({ length: weeks }, (_, week) => (
                <View key={week} style={styles.week}>
                  {days.slice(week * 7, week * 7 + 7).map(date => {
                    const active = dayKey(date) === dayKey(draft);
                    const current = dayKey(date) === dayKey(today);
                    const disabled = !range.includes(date);
                    const other = date.getMonth() !== cursor.getMonth();
                    const text = active ? getContrastInk(action) : current ? action : colors.text.primary;
                    return (
                      <TouchableOpacity key={date.getTime()} disabled={disabled} onPress={() => pick(date)}
                        accessibilityRole="button" accessibilityState={{ disabled, selected: active }}
                        accessibilityLabel={date.toDateString() + (current ? ', today' : '')}
                        style={[styles.cell, { height: rowHeight, opacity: disabled ? 0.24 : other && !active && !current ? 0.48 : 1 }]}>
                        <View style={[styles.day, { width: rowHeight - 2, height: rowHeight - 2,
                          backgroundColor: active ? action : current ? p.accentSoft : undefined,
                          borderWidth: current && !active ? 1 : 0, borderColor: action }]}>
                          <Text maxFontSizeMultiplier={1.5} adjustsFontSizeToFit numberOfLines={1}
                            style={{ color: text, fontSize: 14, fontWeight: active || current ? '700' : '500', fontVariant: ['tabular-nums'] }}>
                            {date.getDate()}
                          </Text>
                        </View>
                      </TouchableOpacity>
                    );
                  })}
                </View>
              ))}
            </>
          ) : (
            <View style={styles.options}>
              {Array.from({ length: view === 'years' ? YEARS_PER_PAGE : 12 }, (_, i) => {
                const date = monthStart(first, view === 'years' ? i * 12 : i);
                const active = date.getFullYear() === draft.getFullYear() && (view === 'years' || i === draft.getMonth());
                const disabled = !range.overlaps(date, view === 'years' ? 12 : 1);
                return (
                  <TouchableOpacity key={i} disabled={disabled} accessibilityRole="button" accessibilityState={{ selected: active, disabled }}
                    onPress={() => { setCursor(date); setView(view === 'months' ? 'days' : 'months'); }}
                    style={{ width: '33.33%', padding: 4, minHeight: (rowHeight * weeks + 22) / 4, opacity: disabled ? 0.28 : 1 }}>
                    <View style={[styles.option, { backgroundColor: active ? action : p.surfaceMuted }]}>
                      <Text style={{ color: active ? getContrastInk(action) : colors.text.primary, fontWeight: '600' }}>
                        {view === 'months' ? MONTHS[i].slice(0, 3) : date.getFullYear()}
                      </Text>
                    </View>
                  </TouchableOpacity>
                );
              })}
            </View>
          )}
        </Animated.View>
      </View>
      {shortcuts.length > 0 && (
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={[styles.shortcuts, compact && { paddingTop: 6 }, landscape && { paddingBottom: 8 }]}>
          {shortcuts.map(({ label: shortcut, date }) => {
            const selected = dayKey(date) === dayKey(draft);
            return (
              <TouchableOpacity key={shortcut} accessibilityRole="button" accessibilityState={{ selected }} onPress={() => pick(date)}
                style={[styles.pill, { backgroundColor: selected ? p.accentStrong : p.surfaceMuted }]}>
                <Text style={{ fontSize: 13, fontWeight: '600', color: selected ? action : colors.text.secondary }}>{shortcut}</Text>
              </TouchableOpacity>
            );
          })}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  navigation: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingVertical: 8 },
  month: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 6, minHeight: 40 },
  arrow: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
  week: { flexDirection: 'row' },
  weekday: { flex: 1, textAlign: 'center', fontSize: 12, fontWeight: '600', paddingVertical: 6 },
  cell: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  day: { maxWidth: '100%', borderRadius: 32, alignItems: 'center', justifyContent: 'center' },
  options: { flexDirection: 'row', flexWrap: 'wrap' },
  option: { flex: 1, alignItems: 'center', justifyContent: 'center', borderRadius: 14 },
  shortcuts: { paddingTop: 12, gap: 7 },
  pill: { paddingHorizontal: 14, paddingVertical: 10, borderRadius: 22 },
});
