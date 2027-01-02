import React, { useState } from 'react';
import { StyleSheet, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../hooks/useTheme';
import type { SpendingEntry } from '../hooks/useDailySpending';
import { getCategoryIcon, getCategoryColor } from '../constants/categories';
import { useSettings } from '../context/SettingsContext';
import { DigitalReceiptModal } from './DigitalReceiptModal';
import { ReceiptVaultModal } from './ReceiptVaultModal';
import { CategoryBadge } from './categories/CategoryControls';
import { getHomePalette } from '../utils/homeFormat';

interface SpendingEntryCardProps {
  entry: SpendingEntry;
  onPress: (id: string) => void;
  onDelete: () => void;
  showDate?: boolean;
}

export function SpendingEntryCard({ entry, onPress, onDelete, showDate = true }: SpendingEntryCardProps) {
  const { colors, isDark } = useTheme();
  const p = getHomePalette(colors, isDark);
  const { width, fontScale } = useWindowDimensions();
  const { cardDensityMode, formatCurrency, formatDate } = useSettings();
  const compact = cardDensityMode === 'compact';
  const small = width < 355;
  const [expanded, setExpanded] = useState(false);
  const [modal, setModal] = useState<'receipt' | 'photo'>();
  const amount = formatCurrency(entry.amount, entry.currency);
  const notes = entry.notes?.trim();
  const action = (label: string, icon: keyof typeof Ionicons.glyphMap, run: () => void, destructive = false) => {
    const color = destructive ? colors.status.expired.text : colors.text.secondary;
    return (
      <TouchableOpacity accessibilityRole="button" accessibilityLabel={label}
        onPress={run} style={[styles.action, { backgroundColor: destructive ? p.negBg : p.surfaceMuted }]}>
        <Ionicons name={icon} size={16} color={color} />
        <Text style={[styles.actionText, { color }]}>{label}</Text>
      </TouchableOpacity>
    );
  };

  return (
    <View style={[styles.card, { backgroundColor: p.surface, borderColor: colors.glass.cardBorder,
      borderRadius: compact ? 14 : 18, paddingVertical: compact ? 7 : 12, paddingLeft: compact || small ? 10 : 13 }]}>
      <View style={styles.row}>
        <TouchableOpacity accessibilityRole="button" accessibilityHint="Edit spending" activeOpacity={0.75}
          onPress={() => onPress(entry.id)} style={[styles.main, { gap: small || compact ? 9 : 12 }]}>
          <CategoryBadge icon={getCategoryIcon(entry.category)} color={getCategoryColor(entry.category)}
            size={compact ? 32 : small ? 36 : 40} />
          <View style={styles.details}>
            <View style={styles.headline}>
              <Text numberOfLines={expanded ? undefined : 2} style={[styles.title, { color: colors.text.primary,
                fontSize: compact ? 14 : 15, flexBasis: (small ? 84 : 100) * fontScale }]}>
                {entry.title}
              </Text>
              <Text style={[styles.amount, { color: colors.text.primary, fontSize: compact ? 15 : 16 }]}>{amount}</Text>
            </View>
            <View style={styles.meta}>
              <Text numberOfLines={expanded ? undefined : 1} style={[styles.caption, { color: colors.text.secondary }]}>{entry.category}</Text>
              {showDate && <Text style={[styles.caption, { color: colors.text.secondary }]}>{formatDate(entry.spentAt)}</Text>}
              {!!entry.receiptImage && <Ionicons name="image-outline" accessibilityLabel="Photo attached" color={colors.text.secondary} size={14} />}
            </View>
          </View>
        </TouchableOpacity>
        <TouchableOpacity accessibilityRole="button" accessibilityLabel={'Actions for ' + entry.title}
          accessibilityState={{ expanded }} style={styles.more}
          onPress={() => { Haptics.selectionAsync(); setExpanded(value => !value); }}>
          <Ionicons name={expanded ? 'chevron-up' : 'ellipsis-horizontal'} size={18} color={colors.text.secondary} />
        </TouchableOpacity>
      </View>
      {!!notes && (
        <TouchableOpacity accessibilityRole="button" accessibilityLabel={expanded ? 'Collapse note' : 'Show full note'}
          onPress={() => setExpanded(value => !value)} style={[styles.note, { borderColor: p.divider }]}>
          <Ionicons name="document-text-outline" size={14} color={colors.text.secondary} />
          <Text numberOfLines={expanded ? undefined : compact ? 1 : 2} style={[styles.noteText, { color: colors.text.secondary }]}>{notes}</Text>
        </TouchableOpacity>
      )}
      {expanded && (
        <View style={styles.actions}>
          {action('Receipt', 'receipt-outline', () => setModal('receipt'))}
          {!!entry.receiptImage && action('Photo', 'image-outline', () => setModal('photo'))}
          {action('Delete', 'trash-outline', onDelete, true)}
        </View>
      )}
      {modal === 'receipt' && (
        <DigitalReceiptModal visible onClose={() => setModal(undefined)}
          title={entry.title} amount={entry.amount} currency={entry.currency} categoryOrPerson={entry.category}
          date={entry.spentAt} notes={entry.notes} type="spending" receiptImage={entry.receiptImage} />
      )}
      {modal === 'photo' && (
        <ReceiptVaultModal visible onClose={() => setModal(undefined)} imageUri={entry.receiptImage}
          title={entry.title} amount={entry.amount} currency={entry.currency} category={entry.category}
          date={entry.spentAt} notes={entry.notes} />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, paddingRight: 4 },
  row: { flexDirection: 'row', alignItems: 'center' },
  main: { flex: 1, flexDirection: 'row', alignItems: 'center', minHeight: 42 },
  details: { flex: 1, minWidth: 0, gap: 4 },
  headline: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'baseline', columnGap: 8, rowGap: 4 },
  title: { fontWeight: '600', flexGrow: 1, flexShrink: 1 },
  amount: { fontWeight: '700', fontVariant: ['tabular-nums'], maxWidth: '100%' },
  meta: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', columnGap: 8, rowGap: 2 },
  caption: { fontSize: 12, flexShrink: 1, maxWidth: '100%' },
  more: { width: 40, minHeight: 42, justifyContent: 'center', alignItems: 'center' },
  note: { flexDirection: 'row', alignItems: 'flex-start', gap: 7, marginRight: 9, marginTop: 9, paddingTop: 9, borderTopWidth: 1 },
  noteText: { flex: 1, fontSize: 12, lineHeight: 17 },
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginTop: 10, marginRight: 7 },
  action: { flexGrow: 1, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 5, paddingHorizontal: 7, minHeight: 42, borderRadius: 12 },
  actionText: { fontSize: 12, fontWeight: '600', flexShrink: 1 },
});
