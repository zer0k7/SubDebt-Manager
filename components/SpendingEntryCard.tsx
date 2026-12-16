import { useTheme } from '../hooks/useTheme';
import React, { useState } from 'react';
import { View, Text, StyleSheet, TouchableOpacity, Image } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { SpendingEntry } from '../hooks/useDailySpending';
import { getCategoryIcon, getCategoryColor } from '../constants/categories';
import { useSettings } from '../context/SettingsContext';
import { DigitalReceiptModal } from './DigitalReceiptModal';
import { ReceiptVaultModal } from './ReceiptVaultModal';

interface SpendingEntryCardProps {
  entry: SpendingEntry;
  onPress?: (id: string) => void;
  onDelete?: () => void;
}

export const SpendingEntryCard: React.FC<SpendingEntryCardProps> = ({ entry, onPress, onDelete }) => {
  const { colors, isDark } = useTheme();
  const { cardDensityMode, formatCurrency, formatDate } = useSettings();
  const isCompact = cardDensityMode === 'compact';
  const [showReceipt, setShowReceipt] = useState(false);
  const [showPhotoVault, setShowPhotoVault] = useState(false);

  const styles = getStyles(colors, isCompact, isDark);
  const icon = getCategoryIcon(entry.category);
  const color = getCategoryColor(entry.category);

  return (
    <>
      <TouchableOpacity onPress={() => onPress?.(entry.id)} activeOpacity={0.85} style={styles.card}>
        <View style={styles.topRow}>
          <View style={[styles.iconWrap, { backgroundColor: `${color}18`, borderColor: `${color}35` }]}>
            <Ionicons name={icon as any} size={isCompact ? 16 : 22} color={color} />
          </View>
          <View style={styles.info}>
            <View style={styles.titleRow}>
              <Text style={styles.title} numberOfLines={1}>{entry.title}</Text>
              {entry.receiptImage && (
                <TouchableOpacity
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    setShowPhotoVault(true);
                  }}
                  style={styles.receiptBadge}
                  hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
                >
                  <Ionicons name="image" size={10} color={colors.accent.blue} />
                  <Text style={styles.receiptBadgeText}>PHOTO</Text>
                </TouchableOpacity>
              )}
            </View>
            <Text style={styles.meta} numberOfLines={1}>{entry.category} • {formatDate(entry.spentAt)}</Text>
          </View>
          <View style={styles.amountWrap}>
            <Text
              style={[styles.amount, { color }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.7}
            >
              {formatCurrency(entry.amount, entry.currency)}
            </Text>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
              <TouchableOpacity
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setShowReceipt(true);
                }}
                hitSlop={{ top: 10, bottom: 10, left: 10, right: 10 }}
              >
                <Ionicons
                  name="receipt-outline"
                  size={isCompact ? 14 : 16}
                  color={colors.text.secondary}
                />
              </TouchableOpacity>
              {onDelete && (
                <TouchableOpacity
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
                    onDelete();
                  }}
                  hitSlop={{ top: 10, bottom: 10, left: 10, right: 10 }}
                >
                  <Ionicons name="trash-outline" size={isCompact ? 14 : 16} color={colors.accent.red} />
                </TouchableOpacity>
              )}
            </View>
          </View>
        </View>

        {entry.notes ? (
          <View style={styles.notesContainer}>
            <Ionicons
              name="document-text-outline"
              size={12}
              color={isDark ? colors.text.muted : '#64748B'}
              style={styles.notesIcon}
            />
            <Text style={styles.notes}>{entry.notes}</Text>
          </View>
        ) : null}
      </TouchableOpacity>

      <DigitalReceiptModal
        visible={showReceipt}
        onClose={() => setShowReceipt(false)}
        title={entry.title}
        amount={entry.amount}
        currency={entry.currency}
        categoryOrPerson={entry.category}
        date={entry.spentAt}
        notes={entry.notes}
        type="spending"
        receiptImage={entry.receiptImage}
      />

      <ReceiptVaultModal
        visible={showPhotoVault}
        onClose={() => setShowPhotoVault(false)}
        imageUri={entry.receiptImage}
        title={entry.title}
        amount={entry.amount}
        currency={entry.currency}
        category={entry.category}
        date={entry.spentAt}
        notes={entry.notes}
      />
    </>
  );
};

const getStyles = (colors: any, isCompact: boolean = false, isDark: boolean = true) => StyleSheet.create({
  card: {
    marginHorizontal: 20,
    marginBottom: isCompact ? 6 : 12,
    padding: isCompact ? 10 : 14,
    borderRadius: isCompact ? 14 : 18,
    backgroundColor: colors.glass.card,
    borderWidth: 0.5,
    borderColor: colors.glass.cardBorder,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  iconWrap: {
    width: isCompact ? 34 : 44,
    height: isCompact ? 34 : 44,
    borderRadius: isCompact ? 17 : 22,
    backgroundColor: colors.accent.alpha(0.12),
    borderWidth: 1,
    borderColor: colors.accent.alpha(0.25),
    alignItems: 'center',
    justifyContent: 'center',
    marginRight: isCompact ? 10 : 12,
  },
  info: { flex: 1, minWidth: 0, marginRight: 10 },
  titleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  title: { color: colors.text.primary, fontSize: isCompact ? 14 : 15, fontWeight: '700', flexShrink: 1 },
  receiptBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
    backgroundColor: isDark ? 'rgba(79, 195, 247, 0.15)' : 'rgba(2, 132, 199, 0.1)',
    paddingHorizontal: 5,
    paddingVertical: 2,
    borderRadius: 6,
    borderWidth: 0.5,
    borderColor: isDark ? 'rgba(79, 195, 247, 0.3)' : 'rgba(2, 132, 199, 0.2)',
  },
  receiptBadgeText: {
    color: colors.accent.blue,
    fontSize: 8.5,
    fontWeight: '800',
    letterSpacing: 0.4,
  },
  meta: { color: colors.text.secondary, fontSize: isCompact ? 11 : 12, marginTop: isCompact ? 1 : 3 },
  notesContainer: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 6,
    marginTop: isCompact ? 7 : 10,
    paddingHorizontal: 10,
    paddingVertical: isCompact ? 6 : 8,
    borderRadius: 10,
    backgroundColor: isDark ? 'rgba(255, 255, 255, 0.04)' : '#F8FAFC',
    borderWidth: 0.5,
    borderColor: isDark ? 'rgba(255, 255, 255, 0.07)' : '#E2E8F0',
  },
  notesIcon: {
    marginTop: 2,
    flexShrink: 0,
  },
  notes: {
    flex: 1,
    flexShrink: 1,
    color: isDark ? colors.text.secondary : '#334155',
    fontSize: 12,
    lineHeight: 17,
  },
  amountWrap: { alignItems: 'flex-end', gap: isCompact ? 4 : 8, maxWidth: '44%', flexShrink: 0, paddingRight: 2 },
  amount: { color: colors.accent.purple, fontSize: isCompact ? 15 : 17, fontWeight: '800', paddingRight: 3, letterSpacing: -0.2 },
});
