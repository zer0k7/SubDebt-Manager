import React from 'react';
import { StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useSettings } from '../../context/SettingsContext';
import { useTheme } from '../../hooks/useTheme';
import { getAvatarColor, hexToRgba } from '../../utils/colorHelpers';
import { getDaysRemaining } from '../../utils/dateHelpers';
import { PersonLedgerSummary } from '../../utils/personLedger';

interface PersonLedgerCardProps {
  ledger: PersonLedgerSummary;
  currencyCode: string;
  onPress: () => void;
}

export const PersonLedgerCard: React.FC<PersonLedgerCardProps> = ({
  ledger,
  currencyCode,
  onPress,
}) => {
  const { colors, isDark } = useTheme();
  const { formatCurrency, formatDate } = useSettings();
  const styles = getStyles(colors, isDark);

  const avatarColor = getAvatarColor(ledger.displayName);
  const isReceivable = ledger.netBalance > 0;
  const isPayable = ledger.netBalance < 0;
  const isSettled = ledger.netBalance === 0;

  const balanceColor = isReceivable
    ? colors.accent.green
    : isPayable
    ? colors.accent.red
    : colors.text.muted;

  const balanceTag = isReceivable
    ? "You'll get"
    : isPayable
    ? "You'll give"
    : 'Settled';

  const totalFlow = ledger.totalYouGave + ledger.totalYouGot;
  const gaveFlex = totalFlow > 0 ? Math.max(8, Math.round((ledger.totalYouGave / totalFlow) * 100)) : 50;
  const gotFlex = totalFlow > 0 ? Math.max(8, 100 - gaveFlex) : 50;

  const dueDays = ledger.nextDueDate ? getDaysRemaining(ledger.nextDueDate) : null;
  const balanceText = formatCurrency(Math.abs(ledger.netBalance), currencyCode);

  return (
    <TouchableOpacity
      style={[
        styles.card,
        ledger.hasOverdue && { borderColor: colors.status.expired.border },
        isSettled && styles.cardSettled,
      ]}
      onPress={onPress}
      activeOpacity={0.82}
      accessibilityRole="button"
      accessibilityLabel={`${ledger.displayName}, ${balanceTag} ${balanceText}, ${ledger.entriesCount} entries`}
    >
      <View style={styles.topRow}>
        <View
          style={[
            styles.avatar,
            {
              backgroundColor: hexToRgba(avatarColor, isDark ? 0.2 : 0.12),
              borderColor: hexToRgba(avatarColor, isDark ? 0.36 : 0.26),
            },
          ]}
        >
          <Text style={[styles.avatarText, { color: avatarColor }]}>
            {ledger.displayName.charAt(0).toUpperCase()}
          </Text>
        </View>

        <View style={styles.infoCol}>
          <Text style={styles.personName} numberOfLines={1}>
            {ledger.displayName}
          </Text>
          <View style={styles.metaRow}>
            <Text style={styles.metaText} numberOfLines={1}>
              {ledger.entriesCount} {ledger.entriesCount === 1 ? 'entry' : 'entries'} ·{' '}
              {formatDate(ledger.lastActivityAt)}
            </Text>
            {ledger.hasOverdue ? (
              <View style={[styles.duePill, { backgroundColor: colors.status.expired.bg }]}>
                <Text style={[styles.duePillText, { color: colors.accent.red }]}>Overdue</Text>
              </View>
            ) : dueDays !== null && dueDays >= 0 && dueDays <= 7 && !isSettled ? (
              <View style={[styles.duePill, { backgroundColor: colors.status.expiring.bg }]}>
                <Text style={[styles.duePillText, { color: colors.accent.amber }]}>
                  {dueDays === 0 ? 'Due today' : `${dueDays}d`}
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
            minimumFontScale={0.7}
          >
            {balanceText}
          </Text>
          <View style={styles.balanceTagRow}>
            <Text style={[styles.balanceTag, { color: balanceColor }]}>{balanceTag}</Text>
            <Ionicons name="chevron-forward" size={12} color={colors.text.muted} />
          </View>
        </View>
      </View>

      <View style={styles.footerBarWrap}>
        <View style={styles.flowMetaRow}>
          <Text style={styles.flowMiniText}>
            Gave {formatCurrency(ledger.totalYouGave, currencyCode)}
          </Text>
          <Text style={styles.flowMiniText}>
            Got {formatCurrency(ledger.totalYouGot, currencyCode)}
          </Text>
        </View>
        <View style={styles.flowTrack}>
          <View style={[styles.flowFill, { flex: gaveFlex, backgroundColor: colors.accent.red }]} />
          <View style={styles.flowGap} />
          <View style={[styles.flowFill, { flex: gotFlex, backgroundColor: colors.accent.green }]} />
        </View>
      </View>
    </TouchableOpacity>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      marginHorizontal: 16,
      marginBottom: 8,
      paddingHorizontal: 12,
      paddingVertical: 11,
      borderRadius: 16,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 8,
    },
    cardSettled: {
      opacity: 0.85,
    },
    topRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
    },
    avatar: {
      width: 38,
      height: 38,
      borderRadius: 12,
      borderWidth: 1,
      alignItems: 'center',
      justifyContent: 'center',
    },
    avatarText: {
      fontSize: 15,
      fontWeight: '800',
    },
    infoCol: {
      flex: 1,
      minWidth: 0,
      gap: 2,
    },
    personName: {
      color: colors.text.primary,
      fontSize: 14.5,
      fontWeight: '700',
    },
    metaRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      flexWrap: 'wrap',
    },
    metaText: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '500',
    },
    duePill: {
      paddingHorizontal: 6,
      paddingVertical: 1,
      borderRadius: 5,
    },
    duePillText: {
      fontSize: 9.5,
      fontWeight: '700',
    },
    balanceCol: {
      alignItems: 'flex-end',
      maxWidth: '36%',
    },
    balanceAmount: {
      fontSize: 15,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    balanceTagRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 1,
      marginTop: 1,
    },
    balanceTag: {
      fontSize: 10,
      fontWeight: '700',
    },
    footerBarWrap: {
      gap: 4,
    },
    flowMetaRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
    },
    flowMiniText: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '600',
      fontVariant: ['tabular-nums'],
    },
    flowTrack: {
      height: 3,
      borderRadius: 2,
      flexDirection: 'row',
      overflow: 'hidden',
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
    },
    flowFill: {
      height: '100%',
      borderRadius: 2,
    },
    flowGap: {
      width: 2,
    },
  });
