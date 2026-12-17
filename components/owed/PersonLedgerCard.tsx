import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { useSettings } from '../../context/SettingsContext';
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

  return (
    <TouchableOpacity
      style={[
        styles.card,
        ledger.hasOverdue && styles.cardOverdue,
        isSettled && styles.cardSettled,
      ]}
      onPress={onPress}
      activeOpacity={0.84}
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
              <View style={[styles.duePill, { backgroundColor: `${colors.accent.red}1E` }]}>
                <Text style={[styles.duePillText, { color: colors.accent.red }]}>Overdue</Text>
              </View>
            ) : dueDays !== null && dueDays >= 0 && dueDays <= 7 && !isSettled ? (
              <View style={[styles.duePill, { backgroundColor: `${colors.accent.amber}1E` }]}>
                <Text style={[styles.duePillText, { color: colors.accent.amber }]}>
                  {dueDays === 0 ? 'Due today' : `${dueDays}d left`}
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
            {formatCurrency(Math.abs(ledger.netBalance), currencyCode)}
          </Text>
          <View style={styles.balanceTagRow}>
            <Text style={[styles.balanceTag, { color: balanceColor }]}>{balanceTag}</Text>
            <Ionicons name="chevron-forward" size={13} color={colors.text.muted} />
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
          <View style={[styles.flowFillGave, { flex: gaveFlex, backgroundColor: colors.accent.red }]} />
          <View style={styles.flowGap} />
          <View style={[styles.flowFillGot, { flex: gotFlex, backgroundColor: colors.accent.green }]} />
        </View>
      </View>
    </TouchableOpacity>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      marginHorizontal: 16,
      marginBottom: 10,
      padding: 15,
      borderRadius: 20,
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : 'rgba(0,0,0,0.07)',
      gap: 11,
    },
    cardOverdue: {
      borderColor: 'rgba(244, 63, 94, 0.38)',
    },
    cardSettled: {
      opacity: 0.84,
    },
    topRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
    },
    avatar: {
      width: 44,
      height: 44,
      borderRadius: 15,
      borderWidth: 1,
      alignItems: 'center',
      justifyContent: 'center',
    },
    avatarText: {
      fontSize: 18,
      fontWeight: '800',
    },
    infoCol: {
      flex: 1,
      minWidth: 0,
      gap: 3,
    },
    personName: {
      color: colors.text.primary,
      fontSize: 15.5,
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
      fontSize: 11.5,
      fontWeight: '500',
    },
    duePill: {
      paddingHorizontal: 7,
      paddingVertical: 2,
      borderRadius: 6,
    },
    duePillText: {
      fontSize: 10,
      fontWeight: '700',
    },
    balanceCol: {
      alignItems: 'flex-end',
      maxWidth: '36%',
    },
    balanceAmount: {
      fontSize: 16.5,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    balanceTagRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 2,
      marginTop: 2,
    },
    balanceTag: {
      fontSize: 11,
      fontWeight: '700',
    },
    footerBarWrap: {
      gap: 5,
    },
    flowMetaRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
    },
    flowMiniText: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '600',
    },
    flowTrack: {
      height: 4,
      borderRadius: 2,
      flexDirection: 'row',
      overflow: 'hidden',
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.05)',
    },
    flowFillGave: {
      height: '100%',
      borderRadius: 2,
    },
    flowGap: {
      width: 2,
    },
    flowFillGot: {
      height: '100%',
      borderRadius: 2,
    },
  });
