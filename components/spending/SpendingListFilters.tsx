import React from 'react';
import { ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useSettings } from '../../context/SettingsContext';
import { useTheme } from '../../hooks/useTheme';
import { getCategoryIcon } from '../../constants/categories';
import { getHomePalette } from '../../utils/homeFormat';
import { SearchBar } from '../SearchBar';

interface Props {
  categories: string[];
  selected: string | null;
  select: (category: string | null) => void;
  query: string;
  search: (query: string) => void;
  count: number;
  total: number;
  currency: string;
  range: string;
}

export function SpendingListFilters({ categories, selected, select, query, search, count, total, currency, range }: Props) {
  const { colors, isDark } = useTheme();
  const p = getHomePalette(colors, isDark);
  const { formatCurrency } = useSettings();
  const accent = isDark ? p.accent : colors.accent.primaryDark;
  return (
    <View style={styles.container}>
      <SearchBar noMargin value={query} onChangeText={search} placeholder="Search spending" accentColor={accent} />
      {categories.length > 0 && (
        <ScrollView horizontal keyboardShouldPersistTaps="handled" showsHorizontalScrollIndicator={false} contentContainerStyle={styles.categories}>
          {[null, ...categories].map(item => {
            const active = selected === item;
            const ink = active ? accent : colors.text.secondary;
            return (
              <TouchableOpacity key={item === null ? 'all' : 'category-' + item} accessibilityRole="button"
                accessibilityState={{ selected: active }} onPress={() => { Haptics.selectionAsync(); select(active ? null : item); }}
                style={[styles.pill, { backgroundColor: active ? p.accentStrong : p.surface, borderColor: active ? p.accentStrong : p.border }]}>
                <Ionicons name={item ? getCategoryIcon(item) as keyof typeof Ionicons.glyphMap : 'grid-outline'} size={15} color={ink} />
                <Text style={[styles.caption, { color: ink }]}>{item ?? 'All categories'}</Text>
              </TouchableOpacity>
            );
          })}
        </ScrollView>
      )}
      <View style={[styles.summary, { backgroundColor: p.accentSoft }]}>
        <View style={{ flexShrink: 1 }}>
          <Text style={[styles.caption, { color: colors.text.primary }]}>{range}</Text>
          <Text style={{ fontSize: 12, marginTop: 3, color: colors.text.secondary }}>
            {count} {count === 1 ? 'entry' : 'entries'}
          </Text>
        </View>
        <Text style={[styles.total, { color: accent }]}>{formatCurrency(total, currency)}</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { gap: 10, marginBottom: 4 },
  categories: { gap: 7 },
  pill: { minHeight: 37, paddingHorizontal: 12, flexDirection: 'row', alignItems: 'center', gap: 6, borderRadius: 18, borderWidth: 1 },
  caption: { fontSize: 13, fontWeight: '600' },
  summary: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: 8, paddingHorizontal: 14, paddingVertical: 11, borderRadius: 15 },
  total: { fontSize: 19, fontWeight: '700', fontVariant: ['tabular-nums'], marginLeft: 'auto', maxWidth: '100%' },
});
