import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { useSettings } from '../../context/SettingsContext';
import { useTheme } from '../../hooks/useTheme';
import { PersonLedgerSummary } from '../../utils/personLedger';

interface LedgerMathStripProps {
  ledger: PersonLedgerSummary;
  currencyCode: string;
}

export const LedgerMathStrip: React.FC<LedgerMathStripProps> = ({
  ledger,
  currencyCode,
}) => {
  const { colors, isDark } = useTheme();
  const { formatCurrency } = useSettings();
  const styles = getStyles(colors, isDark);

  const avgEntry =
    ledger.entriesCount > 0
      ? (ledger.totalYouGave + ledger.totalYouGot) / ledger.entriesCount
      : 0;

  const largerFlow = Math.max(ledger.totalYouGave, ledger.totalYouGot);
  const smallerFlow = Math.min(ledger.totalYouGave, ledger.totalYouGot);
  const settledPct =
    largerFlow > 0 ? Math.round((smallerFlow / largerFlow) * 100) : ledger.entriesCount > 0 ? 100 : 0;

  const openCount = ledger.openDebts.length + ledger.openCredits.length;
  const netColor =
    ledger.netBalance > 0
      ? colors.accent.green
      : ledger.netBalance < 0
      ? colors.accent.red
      : colors.accent.blue;

  const netSign = ledger.netBalance > 0 ? '+' : ledger.netBalance < 0 ? '-' : '';

  return (
    <View style={styles.card}>
      <View style={styles.formulaRow}>
        <View style={styles.termCol}>
          <Text style={styles.termLabel}>GAVE</Text>
          <Text
            style={[styles.termVal, { color: colors.accent.red }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.65}
          >
            {formatCurrency(ledger.totalYouGave, currencyCode)}
          </Text>
        </View>

        <Text style={styles.operator}>−</Text>

        <View style={styles.termCol}>
          <Text style={styles.termLabel}>GOT</Text>
          <Text
            style={[styles.termVal, { color: colors.accent.green }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.65}
          >
            {formatCurrency(ledger.totalYouGot, currencyCode)}
          </Text>
        </View>

        <Text style={styles.operator}>=</Text>

        <View style={styles.termCol}>
          <Text style={styles.termLabel}>NET</Text>
          <Text
            style={[styles.termVal, { color: netColor }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.65}
          >
            {netSign}
            {formatCurrency(Math.abs(ledger.netBalance), currencyCode)}
          </Text>
        </View>
      </View>

      <View style={styles.metricsRow}>
        <View style={styles.metricPill}>
          <Text style={styles.metricLabel}>Avg</Text>
          <Text style={styles.metricVal} numberOfLines={1}>
            {formatCurrency(avgEntry, currencyCode)}
          </Text>
        </View>
        <View style={styles.metricPill}>
          <Text style={styles.metricLabel}>Settled</Text>
          <Text style={styles.metricVal}>{settledPct}%</Text>
        </View>
        <View style={styles.metricPill}>
          <Text style={styles.metricLabel}>Open</Text>
          <Text style={styles.metricVal}>{openCount}</Text>
        </View>
      </View>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderRadius: 16,
      paddingHorizontal: 12,
      paddingVertical: 10,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 8,
    },
    formulaRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 4,
    },
    termCol: {
      flex: 1,
      alignItems: 'center',
      minWidth: 0,
    },
    termLabel: {
      color: colors.text.muted,
      fontSize: 9,
      fontWeight: '800',
      letterSpacing: 0.6,
    },
    termVal: {
      fontSize: 12.5,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
      marginTop: 1,
    },
    operator: {
      color: colors.text.muted,
      fontSize: 13,
      fontWeight: '800',
      paddingTop: 8,
    },
    metricsRow: {
      flexDirection: 'row',
      gap: 6,
      paddingTop: 6,
      borderTopWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    metricPill: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 4,
      paddingVertical: 4,
      paddingHorizontal: 6,
      borderRadius: 8,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
    },
    metricLabel: {
      color: colors.text.muted,
      fontSize: 9.5,
      fontWeight: '700',
    },
    metricVal: {
      color: colors.text.primary,
      fontSize: 10.5,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
  });
