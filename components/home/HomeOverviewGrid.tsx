import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette } from '../../utils/homeFormat';

interface HomeOverviewGridProps {
  palette: HomePalette;
  totalDebt: number;
  pendingDebtsCount: number;
  totalCredit: number;
  pendingCreditsCount: number;
  totalSubs: number;
  activeSubsCount: number;
  monthlySpending: number;
  dailyAvg: number;
  privacyMode: boolean;
  isCompact: boolean;
  gap: number;
  formatValue: (val: number) => string;
  onPressDebts: () => void;
  onPressCredits: () => void;
  onPressSubs: () => void;
  onPressSpending: () => void;
}

export const HomeOverviewGrid: React.FC<HomeOverviewGridProps> = ({
  palette,
  totalDebt,
  pendingDebtsCount,
  totalCredit,
  pendingCreditsCount,
  totalSubs,
  activeSubsCount,
  monthlySpending,
  dailyAvg,
  privacyMode,
  isCompact,
  gap,
  formatValue,
  onPressDebts,
  onPressCredits,
  onPressSubs,
  onPressSpending,
}) => {
  const { colors } = useTheme();

  const items = [
    {
      key: 'debts',
      label: 'Debts owed',
      value: formatValue(totalDebt),
      chip: `${pendingDebtsCount} pending`,
      chipColor: palette.neg,
      chipBg: palette.negBg,
      onPress: onPressDebts,
    },
    {
      key: 'credits',
      label: 'Owed to you',
      value: formatValue(totalCredit),
      chip: `${pendingCreditsCount} active`,
      chipColor: palette.pos,
      chipBg: palette.posBg,
      onPress: onPressCredits,
    },
    {
      key: 'subs',
      label: 'Subscriptions',
      value: formatValue(totalSubs),
      chip: `${activeSubsCount} active`,
      chipColor: palette.accent,
      chipBg: palette.accentSoft,
      onPress: onPressSubs,
    },
    {
      key: 'spend',
      label: 'Spent month',
      value: formatValue(monthlySpending),
      chip: privacyMode ? '••• / day' : `~${formatValue(Math.round(dailyAvg))}/day`,
      chipColor: colors.text.secondary,
      chipBg: palette.surfaceMuted,
      onPress: onPressSpending,
    },
  ];

  return (
    <View style={styles.section}>
      <View style={styles.headerRow}>
        <Text style={[styles.sectionTitle, { color: colors.text.primary }]}>Overview</Text>
        <Text style={[styles.sectionMeta, { color: colors.text.muted }]}>4 trackers</Text>
      </View>

      <View style={[styles.grid, { gap }]}>
        {items.map((item) => (
          <TouchableOpacity
            key={item.key}
            style={[
              styles.card,
              {
                backgroundColor: palette.surface,
                borderColor: palette.border,
                padding: isCompact ? 13 : 15,
              },
            ]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              item.onPress();
            }}
            activeOpacity={0.78}
            accessibilityRole="button"
            accessibilityLabel={`${item.label}, ${item.value}`}
          >
            <Text style={[styles.cardLabel, { color: colors.text.muted }]} numberOfLines={1}>
              {item.label}
            </Text>
            <Text
              style={[
                styles.cardValue,
                { color: colors.text.primary, fontSize: isCompact ? 19 : 21 },
              ]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.58}
            >
              {item.value}
            </Text>
            <View style={[styles.chip, { backgroundColor: item.chipBg }]}>
              <Text
                style={[styles.chipText, { color: item.chipColor }]}
                numberOfLines={1}
                adjustsFontSizeToFit
                minimumFontScale={0.72}
              >
                {item.chip}
              </Text>
            </View>
          </TouchableOpacity>
        ))}
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  section: {
    gap: 10,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 4,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  sectionMeta: {
    fontSize: 12,
    fontWeight: '500',
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
  },
  card: {
    flexBasis: '46%',
    flexGrow: 1,
    minWidth: 0,
    borderRadius: 22,
    borderWidth: 1,
    gap: 9,
  },
  cardLabel: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  cardValue: {
    fontWeight: '800',
    letterSpacing: -0.5,
    fontVariant: ['tabular-nums'],
  },
  chip: {
    alignSelf: 'flex-start',
    paddingHorizontal: 9,
    paddingVertical: 3,
    borderRadius: 999,
    maxWidth: '100%',
  },
  chipText: {
    fontSize: 11.5,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
});
