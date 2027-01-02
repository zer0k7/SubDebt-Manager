import React from 'react';
import { View, Text, StyleSheet } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { getCategoryIcon } from '../../constants/categories';
import { HomePalette } from '../../utils/homeFormat';

export interface HomeCategoryProgressItem {
  category: string;
  limit: number;
  spending: number;
  pct: number;
}

interface HomeCategoryLimitsCardProps {
  palette: HomePalette;
  items: HomeCategoryProgressItem[];
  isCompact: boolean;
  formatValue: (val: number) => string;
}

export const HomeCategoryLimitsCard: React.FC<HomeCategoryLimitsCardProps> = ({
  palette,
  items,
  isCompact,
  formatValue,
}) => {
  const { colors } = useTheme();

  if (items.length === 0) {
    return null;
  }

  return (
    <View
      style={[
        styles.card,
        {
          backgroundColor: palette.surface,
          borderColor: palette.border,
          padding: isCompact ? 14 : 17,
        },
      ]}
    >
      <View style={styles.header}>
        <Text style={[styles.title, { color: colors.text.primary }]}>Category limits</Text>
        <Text style={[styles.meta, { color: colors.text.muted }]}>{items.length} set</Text>
      </View>

      <View style={styles.list}>
        {items.map((item) => {
          const icon = getCategoryIcon(item.category);
          const barColor =
            item.pct >= 90 ? palette.neg : item.pct >= 70 ? palette.warn : palette.accent;

          return (
            <View key={item.category} style={styles.row}>
              <View style={styles.rowHeader}>
                <View style={styles.nameWrap}>
                  <Ionicons name={icon as any} size={15} color={colors.text.secondary} />
                  <Text style={[styles.name, { color: colors.text.primary }]} numberOfLines={1}>
                    {item.category}
                  </Text>
                </View>
                <Text
                  style={[styles.val, { color: colors.text.muted }]}
                  numberOfLines={1}
                  adjustsFontSizeToFit
                  minimumFontScale={0.7}
                >
                  <Text style={{ color: colors.text.primary, fontWeight: '700' }}>
                    {formatValue(item.spending)}
                  </Text>{' '}
                  / {formatValue(item.limit)}
                </Text>
              </View>
              <View style={[styles.track, { backgroundColor: palette.surfaceMuted }]}>
                <View
                  style={[
                    styles.fill,
                    { width: `${Math.min(100, item.pct)}%`, backgroundColor: barColor },
                  ]}
                />
              </View>
            </View>
          );
        })}
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  card: {
    borderRadius: 24,
    borderWidth: 1,
    gap: 12,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  title: {
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  meta: {
    fontSize: 12,
    fontWeight: '500',
  },
  list: {
    gap: 12,
  },
  row: {
    gap: 6,
  },
  rowHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  nameWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    flex: 1,
    minWidth: 0,
  },
  name: {
    fontSize: 13,
    fontWeight: '600',
    flexShrink: 1,
  },
  val: {
    fontSize: 12,
    fontWeight: '500',
    fontVariant: ['tabular-nums'],
    flexShrink: 0,
    textAlign: 'right',
  },
  track: {
    height: 6,
    borderRadius: 3,
    overflow: 'hidden',
  },
  fill: {
    height: '100%',
    borderRadius: 3,
  },
});
