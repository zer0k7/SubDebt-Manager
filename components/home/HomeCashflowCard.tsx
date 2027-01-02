import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette } from '../../utils/homeFormat';

interface HomeCashflowCardProps {
  palette: HomePalette;
  monthlyIncome: number;
  totalMonthlyOutflow: number;
  netMonthlySavings: number;
  savingsRate: number;
  dailyBurnRate: number;
  projected30DayOutflow: number;
  daysRunway?: number;
  isCompact: boolean;
  formatValue: (val: number) => string;
  onOpenSnapshot: () => void;
  onAddIncome: () => void;
}

export const HomeCashflowCard: React.FC<HomeCashflowCardProps> = ({
  palette,
  monthlyIncome,
  totalMonthlyOutflow,
  netMonthlySavings,
  savingsRate,
  dailyBurnRate,
  projected30DayOutflow,
  daysRunway,
  isCompact,
  formatValue,
  onOpenSnapshot,
  onAddIncome,
}) => {
  const { colors } = useTheme();
  const isNetPositive = netMonthlySavings >= 0;

  return (
    <View
      style={[
        styles.card,
        {
          backgroundColor: palette.surface,
          borderColor: palette.border,
          padding: isCompact ? 15 : 18,
        },
      ]}
    >
      <View style={styles.header}>
        <View style={styles.titleGroup}>
          <Text style={[styles.title, { color: colors.text.primary }]} numberOfLines={1}>
            Cashflow
          </Text>
          <Text style={[styles.subtitle, { color: colors.text.muted }]} numberOfLines={1}>
            {isCompact ? '30d runway' : 'This month & 30d runway'}
          </Text>
        </View>
        <View style={styles.headerActions}>
          <TouchableOpacity
            style={[styles.pillBtn, { backgroundColor: palette.accentSoft }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onOpenSnapshot();
            }}
            activeOpacity={0.78}
            hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
          >
            <Text style={[styles.pillBtnText, { color: palette.accent }]}>Snapshot</Text>
            <Ionicons name="arrow-up-outline" size={12} color={palette.accent} style={styles.arrowDiag} />
          </TouchableOpacity>
          <TouchableOpacity
            style={[styles.pillBtn, { backgroundColor: palette.surfaceMuted }]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onAddIncome();
            }}
            activeOpacity={0.78}
            hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
          >
            <Ionicons name="add" size={13} color={colors.text.primary} />
            <Text style={[styles.pillBtnText, { color: colors.text.primary }]}>Income</Text>
          </TouchableOpacity>
        </View>
      </View>

      <View style={styles.statsRow}>
        <View style={styles.statCol}>
          <Text style={[styles.statLabel, { color: colors.text.muted }]} numberOfLines={1}>
            Inflow
          </Text>
          <Text
            style={[styles.statVal, { color: palette.pos }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.62}
          >
            +{formatValue(monthlyIncome)}
          </Text>
        </View>

        <View style={[styles.vDivider, { backgroundColor: palette.divider }]} />

        <View style={[styles.statCol, styles.statColPad]}>
          <Text style={[styles.statLabel, { color: colors.text.muted }]} numberOfLines={1}>
            Outflow
          </Text>
          <Text
            style={[styles.statVal, { color: palette.neg }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.62}
          >
            −{formatValue(totalMonthlyOutflow)}
          </Text>
        </View>

        <View style={[styles.vDivider, { backgroundColor: palette.divider }]} />

        <View style={[styles.statCol, styles.statColPad]}>
          <Text style={[styles.statLabel, { color: colors.text.muted }]} numberOfLines={1}>
            Saved
          </Text>
          <Text
            style={[
              styles.statVal,
              { color: isNetPositive ? colors.text.primary : palette.neg },
            ]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.62}
          >
            {isNetPositive ? '' : '−'}
            {formatValue(Math.abs(netMonthlySavings))}
          </Text>
        </View>
      </View>

      {monthlyIncome > 0 ? (
        <View style={styles.rateBlock}>
          <View style={styles.rateHeader}>
            <Text style={[styles.rateLabel, { color: colors.text.muted }]}>Savings rate</Text>
            <Text style={[styles.ratePct, { color: isNetPositive ? palette.pos : palette.neg }]}>
              {savingsRate}%
            </Text>
          </View>
          <View style={[styles.track, { backgroundColor: palette.surfaceMuted }]}>
            <View
              style={[
                styles.fill,
                {
                  width: `${Math.max(0, Math.min(100, savingsRate))}%`,
                  backgroundColor: isNetPositive ? palette.pos : palette.neg,
                },
              ]}
            />
          </View>
        </View>
      ) : (
        <TouchableOpacity
          style={[styles.emptyIncomeHint, { backgroundColor: palette.surfaceMuted }]}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            onAddIncome();
          }}
          activeOpacity={0.78}
        >
          <Text style={[styles.emptyIncomeText, { color: colors.text.muted }]}>
            Add monthly income to track savings rate
          </Text>
          <Ionicons name="chevron-forward" size={14} color={colors.text.muted} />
        </TouchableOpacity>
      )}

      <View style={[styles.footerStrip, { backgroundColor: palette.surfaceMuted }]}>
        <View style={styles.footerItem}>
          <Text style={[styles.footerLabel, { color: colors.text.muted }]} numberOfLines={1}>
            Daily burn
          </Text>
          <Text
            style={[styles.footerVal, { color: colors.text.primary }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.68}
          >
            {formatValue(Math.round(dailyBurnRate))}
          </Text>
        </View>

        <View style={styles.footerItem}>
          <Text style={[styles.footerLabel, { color: colors.text.muted }]} numberOfLines={1}>
            30d est.
          </Text>
          <Text
            style={[styles.footerVal, { color: colors.text.primary }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.68}
          >
            {formatValue(projected30DayOutflow)}
          </Text>
        </View>

        {daysRunway !== undefined && (
          <View style={styles.footerItem}>
            <Text style={[styles.footerLabel, { color: colors.text.muted }]} numberOfLines={1}>
              Runway
            </Text>
            <Text
              style={[styles.footerVal, { color: palette.accent }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.68}
            >
              {daysRunway} days
            </Text>
          </View>
        )}
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  card: {
    borderRadius: 24,
    borderWidth: 1,
    gap: 14,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  titleGroup: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  title: {
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  subtitle: {
    fontSize: 12,
    fontWeight: '500',
  },
  headerActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flexShrink: 0,
  },
  pillBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
    paddingHorizontal: 9,
    paddingVertical: 6,
    borderRadius: 999,
  },
  pillBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  arrowDiag: {
    transform: [{ rotate: '45deg' }],
  },
  statsRow: {
    flexDirection: 'row',
    alignItems: 'stretch',
  },
  statCol: {
    flex: 1,
    minWidth: 0,
    gap: 3,
  },
  statColPad: {
    paddingLeft: 10,
  },
  statLabel: {
    fontSize: 12,
    fontWeight: '500',
  },
  statVal: {
    fontSize: 16,
    fontWeight: '800',
    letterSpacing: -0.3,
    fontVariant: ['tabular-nums'],
  },
  vDivider: {
    width: 1,
    marginVertical: 2,
  },
  rateBlock: {
    gap: 6,
  },
  rateHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  rateLabel: {
    fontSize: 12,
    fontWeight: '500',
  },
  ratePct: {
    fontSize: 12,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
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
  emptyIncomeHint: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 12,
    paddingVertical: 9,
    borderRadius: 12,
    gap: 8,
  },
  emptyIncomeText: {
    fontSize: 12,
    fontWeight: '500',
    flex: 1,
  },
  footerStrip: {
    flexDirection: 'row',
    borderRadius: 16,
    paddingVertical: 10,
    paddingHorizontal: 8,
    gap: 6,
  },
  footerItem: {
    flex: 1,
    minWidth: 0,
    alignItems: 'center',
    gap: 2,
  },
  footerLabel: {
    fontSize: 11.5,
    fontWeight: '500',
  },
  footerVal: {
    fontSize: 13,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
});
