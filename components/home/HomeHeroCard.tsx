import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette } from '../../utils/homeFormat';

interface HomeHeroCardProps {
  palette: HomePalette;
  netPosition: number;
  totalCredit: number;
  totalDebt: number;
  monthlySpending: number;
  budgetAmount: number;
  amountSize: number;
  isCompact: boolean;
  privacyMode: boolean;
  formatValue: (val: number) => string;
  onPressCredits: () => void;
  onPressDebts: () => void;
  onPressBudget: () => void;
}

export const HomeHeroCard: React.FC<HomeHeroCardProps> = ({
  palette,
  netPosition,
  totalCredit,
  totalDebt,
  monthlySpending,
  budgetAmount,
  amountSize,
  isCompact,
  privacyMode,
  formatValue,
  onPressCredits,
  onPressDebts,
  onPressBudget,
}) => {
  const { colors, isDark } = useTheme();
  const isPositive = netPosition >= 0;
  const budgetPct =
    budgetAmount > 0 ? Math.min(100, Math.round((monthlySpending / budgetAmount) * 100)) : 0;
  const budgetBarColor =
    budgetAmount > 0 && monthlySpending > budgetAmount
      ? palette.neg
      : budgetAmount > 0 && monthlySpending >= budgetAmount * 0.8
      ? palette.warn
      : palette.accent;
  const isOverBudget = budgetAmount > 0 && monthlySpending > budgetAmount;

  return (
    <View
      style={[
        styles.card,
        {
          backgroundColor: palette.surface,
          borderColor: palette.border,
          padding: isCompact ? 16 : 20,
          shadowColor: palette.shadowColor,
          shadowOpacity: palette.shadowOpacity,
        },
      ]}
    >
      <LinearGradient
        colors={[palette.accentSoft, 'transparent']}
        start={{ x: 1, y: 0 }}
        end={{ x: 0.2, y: 0.9 }}
        style={styles.accentWash}
        pointerEvents="none"
      />

      <View style={styles.topRow}>
        <Text style={[styles.label, { color: colors.text.muted }]}>Net position</Text>
        <View
          style={[
            styles.badge,
            { backgroundColor: isPositive ? palette.posBg : palette.negBg },
          ]}
        >
          <Text
            style={[
              styles.badgeText,
              { color: isPositive ? palette.pos : palette.neg },
            ]}
          >
            {isPositive ? 'Net positive' : 'Net liability'}
          </Text>
        </View>
      </View>

      <Text
        style={[
          styles.amount,
          {
            fontSize: amountSize,
            color: isPositive ? colors.text.primary : palette.neg,
          },
        ]}
        numberOfLines={1}
        adjustsFontSizeToFit
        minimumFontScale={0.55}
      >
        {!privacyMode && netPosition < 0 ? '−' : ''}
        {formatValue(Math.abs(netPosition))}
      </Text>

      <View style={styles.breakdownRow}>
        <TouchableOpacity
          style={styles.breakdownItem}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            onPressCredits();
          }}
          activeOpacity={0.72}
          hitSlop={{ top: 6, bottom: 6, left: 4, right: 4 }}
        >
          <View style={[styles.dot, { backgroundColor: palette.pos }]} />
          <Text style={[styles.breakdownLabel, { color: colors.text.muted }]} numberOfLines={1}>
            Owed to you{' '}
            <Text style={[styles.breakdownVal, { color: colors.text.primary }]}>
              {formatValue(totalCredit)}
            </Text>
          </Text>
        </TouchableOpacity>

        <TouchableOpacity
          style={styles.breakdownItem}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            onPressDebts();
          }}
          activeOpacity={0.72}
          hitSlop={{ top: 6, bottom: 6, left: 4, right: 4 }}
        >
          <View style={[styles.dot, { backgroundColor: palette.neg }]} />
          <Text style={[styles.breakdownLabel, { color: colors.text.muted }]} numberOfLines={1}>
            Debts{' '}
            <Text style={[styles.breakdownVal, { color: colors.text.primary }]}>
              {formatValue(totalDebt)}
            </Text>
          </Text>
        </TouchableOpacity>
      </View>

      <View style={[styles.budgetSection, { borderTopColor: palette.divider }]}>
        {budgetAmount > 0 ? (
          <TouchableOpacity
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onPressBudget();
            }}
            activeOpacity={0.8}
            style={styles.budgetTouchable}
          >
            <View style={styles.budgetHeader}>
              <Text style={[styles.budgetLabel, { color: colors.text.muted }]} numberOfLines={1}>
                Monthly budget{isOverBudget ? ' · Exceeded' : ''}
              </Text>
              <Text
                style={[styles.budgetValue, { color: colors.text.primary }]}
                numberOfLines={1}
                adjustsFontSizeToFit
                minimumFontScale={0.72}
              >
                {formatValue(monthlySpending)}{' '}
                <Text style={[styles.budgetOf, { color: colors.text.muted }]}>
                  of {formatValue(budgetAmount)}
                </Text>
              </Text>
            </View>
            <View
              style={[
                styles.track,
                {
                  backgroundColor: isDark
                    ? 'rgba(255, 255, 255, 0.08)'
                    : 'rgba(15, 23, 42, 0.07)',
                },
              ]}
            >
              <View
                style={[
                  styles.fill,
                  { width: `${budgetPct}%`, backgroundColor: budgetBarColor },
                ]}
              />
            </View>
          </TouchableOpacity>
        ) : (
          <TouchableOpacity
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onPressBudget();
            }}
            activeOpacity={0.78}
            style={styles.budgetEmptyRow}
          >
            <Text style={[styles.budgetLabel, { color: colors.text.muted }]}>
              No monthly budget set
            </Text>
            <View style={styles.budgetCta}>
              <Text style={[styles.budgetCtaText, { color: palette.accent }]}>Set budget</Text>
              <Ionicons name="chevron-forward" size={14} color={palette.accent} />
            </View>
          </TouchableOpacity>
        )}
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  card: {
    borderRadius: 26,
    borderWidth: 1,
    overflow: 'hidden',
    elevation: 3,
    shadowOffset: { width: 0, height: 8 },
    shadowRadius: 20,
  },
  accentWash: {
    position: 'absolute',
    top: 0,
    right: 0,
    left: '25%',
    height: 150,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  label: {
    fontSize: 13.5,
    fontWeight: '600',
  },
  badge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
  },
  badgeText: {
    fontSize: 12,
    fontWeight: '700',
  },
  amount: {
    fontWeight: '800',
    letterSpacing: -1.1,
    marginTop: 10,
    fontVariant: ['tabular-nums'],
  },
  breakdownRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    columnGap: 14,
    rowGap: 6,
    marginTop: 10,
  },
  breakdownItem: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flexShrink: 1,
  },
  dot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  breakdownLabel: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  breakdownVal: {
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  budgetSection: {
    marginTop: 16,
    paddingTop: 14,
    borderTopWidth: 1,
  },
  budgetTouchable: {
    gap: 8,
  },
  budgetHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  budgetLabel: {
    fontSize: 12.5,
    fontWeight: '500',
    flexShrink: 1,
  },
  budgetValue: {
    fontSize: 12.5,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
    flexShrink: 1,
    textAlign: 'right',
  },
  budgetOf: {
    fontWeight: '500',
  },
  track: {
    height: 7,
    borderRadius: 4,
    overflow: 'hidden',
  },
  fill: {
    height: '100%',
    borderRadius: 4,
  },
  budgetEmptyRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  budgetCta: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 2,
  },
  budgetCtaText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
});
