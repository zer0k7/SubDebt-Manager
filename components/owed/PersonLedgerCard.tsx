import React, { useMemo } from 'react';
import { StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useSettings } from '../../context/SettingsContext';
import { useTheme } from '../../hooks/useTheme';
import { getAvatarColor, hexToRgba } from '../../utils/colorHelpers';
import { getDaysRemaining } from '../../utils/dateHelpers';
import { getHomePalette } from '../../utils/homeFormat';
import { PersonLedgerSummary } from '../../utils/personLedger';

interface PersonLedgerCardProps {
  ledger: PersonLedgerSummary;
  currencyCode: string;
  onPress: () => void;
  showDivider?: boolean;
  compact?: boolean;
}

export const PersonLedgerCard: React.FC<PersonLedgerCardProps> = ({
  ledger,
  currencyCode,
  onPress,
  showDivider = false,
  compact = false,
}) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const { formatCurrency, formatDate } = useSettings();

  const avatarColor = getAvatarColor(ledger.displayName);
  const isReceivable = ledger.netBalance > 0;
  const isPayable = ledger.netBalance < 0;
  const isSettled = ledger.netBalance === 0;

  const balanceColor = isReceivable
    ? palette.pos
    : isPayable
    ? palette.neg
    : colors.text.muted;

  const balanceTag = isReceivable
    ? "You'll get"
    : isPayable
    ? "You'll give"
    : 'Settled';

  const dueDays = ledger.nextDueDate ? getDaysRemaining(ledger.nextDueDate) : null;
  const balanceText = formatCurrency(Math.abs(ledger.netBalance), currencyCode);

  return (
    <TouchableOpacity
      style={[
        styles.row,
        {
          backgroundColor: palette.surface,
          borderColor: palette.border,
          paddingHorizontal: compact ? 12 : 14,
          paddingVertical: compact ? 9 : 11,
        },
        showDivider && { borderBottomWidth: 1, borderBottomColor: palette.divider },
        isSettled && styles.settled,
      ]}
      onPress={onPress}
      activeOpacity={0.76}
      accessibilityRole="button"
      accessibilityLabel={`${ledger.displayName}, ${balanceTag} ${balanceText}, ${ledger.entriesCount} entries`}
    >
      <View
        style={[
          styles.avatar,
          {
            backgroundColor: hexToRgba(avatarColor, isDark ? 0.2 : 0.12),
          },
        ]}
      >
        <Text style={[styles.avatarText, { color: avatarColor }]}>
          {ledger.displayName.charAt(0).toUpperCase()}
        </Text>
      </View>

      <View style={styles.infoCol}>
        <Text style={[styles.personName, { color: colors.text.primary }]} numberOfLines={1}>
          {ledger.displayName}
        </Text>
        <View style={styles.metaRow}>
          <Text style={[styles.metaText, { color: colors.text.muted }]} numberOfLines={1}>
            {ledger.entriesCount} {ledger.entriesCount === 1 ? 'entry' : 'entries'} ·{' '}
            {formatDate(ledger.lastActivityAt)}
          </Text>
          {ledger.hasOverdue ? (
            <View style={[styles.duePill, { backgroundColor: palette.negBg }]}>
              <Text style={[styles.duePillText, { color: palette.neg }]}>Overdue</Text>
            </View>
          ) : dueDays !== null && dueDays >= 0 && dueDays <= 7 && !isSettled ? (
            <View style={[styles.duePill, { backgroundColor: palette.warnBg }]}>
              <Text style={[styles.duePillText, { color: palette.warn }]}>
                {dueDays === 0 ? 'Today' : `${dueDays}d`}
              </Text>
            </View>
          ) : null}
        </View>
      </View>

      <View style={styles.balanceCol}>
        <Text
          style={[styles.balanceAmount, { color: balanceColor }]}
          numberOfLines={1}
          adjustsFontSizeToFit
          minimumFontScale={0.72}
        >
          {balanceText}
        </Text>
        <Text style={[styles.balanceTag, { color: isSettled ? colors.text.muted : balanceColor }]}>
          {balanceTag}
        </Text>
      </View>
    </TouchableOpacity>
  );
};

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 11,
    borderRadius: 16,
    borderWidth: 1,
    marginBottom: 7,
  },
  settled: {
    opacity: 0.72,
  },
  avatar: {
    width: 38,
    height: 38,
    borderRadius: 19,
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  avatarText: {
    fontSize: 15,
    fontWeight: '700',
  },
  infoCol: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  personName: {
    fontSize: 14.5,
    fontWeight: '600',
  },
  metaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  metaText: {
    fontSize: 11.5,
    fontWeight: '500',
    flexShrink: 1,
  },
  duePill: {
    paddingHorizontal: 6,
    paddingVertical: 1.5,
    borderRadius: 6,
    flexShrink: 0,
  },
  duePillText: {
    fontSize: 10.5,
    fontWeight: '700',
  },
  balanceCol: {
    alignItems: 'flex-end',
    maxWidth: '38%',
    gap: 1,
    flexShrink: 0,
  },
  balanceAmount: {
    fontSize: 15,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  balanceTag: {
    fontSize: 11,
    fontWeight: '600',
  },
});
