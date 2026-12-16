import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity, StyleProp, ViewStyle } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../hooks/useTheme';
import { AccountTransaction, BankAccount } from '../hooks/useAccounts';
import { formatCurrency } from '../utils/dateHelpers';
import { BankLogo } from './banks/BankLogo';

interface BankTransactionCardProps {
  transaction: AccountTransaction;
  accounts: BankAccount[];
  fallbackCurrency: string;
  statementAccountId?: string;
  showInlineActions?: boolean;
  onPress?: () => void;
  onEdit?: () => void;
  onDelete?: () => void;
  style?: StyleProp<ViewStyle>;
}

export const BankTransactionCard: React.FC<BankTransactionCardProps> = ({
  transaction,
  accounts,
  fallbackCurrency,
  statementAccountId,
  showInlineActions = false,
  onPress,
  onEdit,
  onDelete,
  style,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);

  const primaryAccount = accounts.find((a) => a.id === (statementAccountId || transaction.accountId));
  const sourceAccount = accounts.find((a) => a.id === transaction.accountId);
  const targetAccount = transaction.toAccountId
    ? accounts.find((a) => a.id === transaction.toAccountId)
    : undefined;

  const isDeposit = transaction.type === 'deposit';
  const isTransfer = transaction.type === 'transfer';
  const isTransferIn = Boolean(
    statementAccountId && isTransfer && transaction.toAccountId === statementAccountId
  );

  const displayCurrency = primaryAccount?.currency || fallbackCurrency;
  const isPositive = isDeposit || isTransferIn;

  const runningBalance = isTransferIn
    ? transaction.toAccountBalanceAfter ?? transaction.balanceAfter
    : transaction.balanceAfter;

  const txDate = new Date(transaction.date).toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    ...(statementAccountId ? { year: 'numeric' as const } : {}),
  });

  const displayTitle = statementAccountId
    ? isTransferIn
      ? `Transfer from ${sourceAccount?.name || 'Account'}`
      : isTransfer && targetAccount
      ? `Transfer to ${targetAccount.name}`
      : transaction.category
    : transaction.category;

  const iconBgColor = isPositive
    ? 'rgba(16, 185, 129, 0.12)'
    : isTransfer && !statementAccountId
    ? `${colors.accent.blue}18`
    : 'rgba(239, 68, 68, 0.12)';

  const iconColor = isPositive
    ? colors.accent.green
    : isTransfer && !statementAccountId
    ? colors.accent.blue
    : colors.accent.red;

  const iconName: keyof typeof Ionicons.glyphMap = isDeposit
    ? 'arrow-down-outline'
    : isTransfer
    ? 'swap-horizontal-outline'
    : 'arrow-up-outline';

  const amountColor = statementAccountId
    ? isPositive
      ? colors.accent.green
      : colors.accent.red
    : isDeposit
    ? colors.accent.green
    : isTransfer
    ? colors.accent.blue
    : colors.text.primary;

  const amountPrefix = statementAccountId
    ? isPositive
      ? '+'
      : '-'
    : isDeposit
    ? '+'
    : isTransfer
    ? '⇄ '
    : '-';

  const Container = onPress ? TouchableOpacity : View;

  return (
    <Container
      style={[styles.card, style]}
      {...(onPress ? { onPress, activeOpacity: 0.78 } : {})}
    >
      <View style={styles.topRow}>
        <View style={[styles.iconWrap, { backgroundColor: iconBgColor }]}>
          <Ionicons name={iconName} size={16} color={iconColor} />
        </View>

        <View style={styles.metaCol}>
          <Text style={styles.titleText} numberOfLines={1}>
            {displayTitle}
          </Text>

          {statementAccountId ? (
            <Text style={styles.subText} numberOfLines={1}>
              {txDate} · Balance: {formatCurrency(runningBalance, displayCurrency)}
            </Text>
          ) : (
            <View style={styles.accountMetaRow}>
              <BankLogo name={sourceAccount?.name} fallbackColor={sourceAccount?.color} size={14} />
              <Text style={[styles.subText, styles.accountSubText]} numberOfLines={1}>
                {sourceAccount?.name || 'Account'}
                {isTransfer && targetAccount ? ` → ${targetAccount.name}` : ''}
              </Text>
            </View>
          )}
        </View>

        <View style={styles.rightCol}>
          <Text
            style={[styles.amountText, { color: amountColor }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.75}
          >
            {amountPrefix}
            {formatCurrency(transaction.amount, displayCurrency)}
          </Text>

          {showInlineActions ? (
            <View style={styles.inlineActions}>
              {onEdit && (
                <TouchableOpacity
                  style={styles.inlineActionBtn}
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    onEdit();
                  }}
                  hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
                >
                  <Ionicons name="pencil-outline" size={14} color={colors.accent.blue} />
                </TouchableOpacity>
              )}
              {onDelete && (
                <TouchableOpacity
                  style={styles.inlineActionBtn}
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
                    onDelete();
                  }}
                  hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
                >
                  <Ionicons name="trash-outline" size={14} color={colors.accent.red} />
                </TouchableOpacity>
              )}
            </View>
          ) : (
            <Text style={styles.dateText} numberOfLines={1}>
              {txDate}
            </Text>
          )}
        </View>
      </View>

      {transaction.reasonNotes ? (
        <View style={styles.noteContainer}>
          <Ionicons
            name="document-text-outline"
            size={13}
            color={isDark ? colors.text.muted : '#64748B'}
            style={styles.noteIcon}
          />
          <Text style={styles.noteText}>{transaction.reasonNotes}</Text>
        </View>
      ) : null}
    </Container>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      backgroundColor: colors.glass.card,
      paddingHorizontal: 14,
      paddingVertical: 12,
      borderRadius: 16,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    topRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
    },
    iconWrap: {
      width: 36,
      height: 36,
      borderRadius: 12,
      alignItems: 'center',
      justifyContent: 'center',
      flexShrink: 0,
    },
    metaCol: {
      flex: 1,
      minWidth: 0,
    },
    titleText: {
      color: colors.text.primary,
      fontSize: 13.5,
      fontWeight: '700',
    },
    accountMetaRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      marginTop: 2,
    },
    subText: {
      color: colors.text.muted,
      fontSize: 11.5,
      fontWeight: '500',
      flexShrink: 1,
      marginTop: 2,
    },
    accountSubText: {
      marginTop: 0,
    },
    rightCol: {
      alignItems: 'flex-end',
      justifyContent: 'center',
      flexShrink: 0,
      maxWidth: '42%',
      gap: 3,
    },
    amountText: {
      fontSize: 14,
      fontWeight: '800',
      letterSpacing: -0.2,
    },
    dateText: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '500',
    },
    inlineActions: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      marginTop: 2,
    },
    inlineActionBtn: {
      width: 26,
      height: 26,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.05)' : 'rgba(0, 0, 0, 0.04)',
      alignItems: 'center',
      justifyContent: 'center',
    },
    noteContainer: {
      flexDirection: 'row',
      alignItems: 'flex-start',
      gap: 6,
      marginTop: 10,
      paddingHorizontal: 10,
      paddingVertical: 8,
      borderRadius: 10,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.04)' : '#F8FAFC',
      borderWidth: 0.5,
      borderColor: isDark ? 'rgba(255, 255, 255, 0.07)' : '#E2E8F0',
    },
    noteIcon: {
      marginTop: 2,
      flexShrink: 0,
    },
    noteText: {
      flex: 1,
      flexShrink: 1,
      color: isDark ? colors.text.secondary : '#334155',
      fontSize: 12,
      lineHeight: 17,
    },
  });
