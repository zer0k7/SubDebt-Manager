import React from 'react';
import { Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { getHomePalette } from '../../utils/homeFormat';

export function TimeControls({ date, onChange }: { date: Date; onChange: (date: Date) => void }) {
  const { colors, isDark } = useTheme();
  const p = getHomePalette(colors, isDark);
  const hour = date.getHours();
  const minute = date.getMinutes();
  const adjust = (unit: string, step: number) => {
    const updated = new Date(date);
    const h = unit === 'hour' ? (hour + step + 24) % 24 : unit === 'period' ? (hour + 12) % 24 : hour;
    updated.setHours(h, unit === 'minute' ? (minute + step + 60) % 60 : minute, 0, 0);
    onChange(updated);
  };
  const column = (unit: string, value: string) => (
    <View style={{ flex: 1, alignItems: 'center', backgroundColor: p.surfaceMuted, borderRadius: 16 }}>
      <TouchableOpacity accessibilityRole="button" accessibilityLabel={'Increase ' + unit} onPress={() => adjust(unit, 1)} style={{ padding: 12 }}>
        <Ionicons name="chevron-up" size={20} color={p.accent} />
      </TouchableOpacity>
      <Text style={{ fontSize: 23, fontWeight: '700', color: colors.text.primary }}>{value}</Text>
      <TouchableOpacity accessibilityRole="button" accessibilityLabel={'Decrease ' + unit} onPress={() => adjust(unit, -1)} style={{ padding: 12 }}>
        <Ionicons name="chevron-down" size={20} color={p.accent} />
      </TouchableOpacity>
    </View>
  );
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, paddingTop: 16 }}>
      {column('hour', String(hour % 12 || 12))}
      <Text style={{ fontSize: 21, color: colors.text.primary }}>:</Text>
      {column('minute', String(minute).padStart(2, '0'))}
      {column('period', hour < 12 ? 'AM' : 'PM')}
    </View>
  );
}
