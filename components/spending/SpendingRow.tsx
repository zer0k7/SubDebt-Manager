import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { SPENDING_LIST_WIDTH } from '../../constants/spendingList';
import { useSettings } from '../../context/SettingsContext';
import type { SpendingEntry } from '../../hooks/useDailySpending';
import { useTheme } from '../../hooks/useTheme';
import type { SpendingDay } from '../../utils/spendingList';
import { SpendingEntryCard } from '../SpendingEntryCard';
import { SwipeableRow } from '../SwipeableRow';

interface Props {
  entry: SpendingEntry;
  day?: SpendingDay;
  groupCurrency?: string;
  onEdit: (entry: SpendingEntry) => void;
  onDelete: (id: string) => void;
}

export function SpendingRow({ entry, day, groupCurrency, onEdit, onDelete }: Props) {
  const { colors } = useTheme();
  const { formatCurrency, cardDensityMode } = useSettings();
  const edit = () => onEdit(entry);
  const remove = () => onDelete(entry.id);
  return (
    <View style={[styles.row, { marginBottom: cardDensityMode === 'compact' ? 6 : 10 }]}>
      {day && (
        <View style={styles.day}>
          <Text accessibilityRole="header" style={[styles.label, { color: colors.text.secondary }]}>{day.label}</Text>
          <View style={[styles.rule, { backgroundColor: colors.glass.cardBorder }]} />
          {(day.count > 1 || entry.currency !== groupCurrency) && (
            <Text style={[styles.label, styles.total, { color: colors.text.secondary }]}>
              {formatCurrency(day.total, groupCurrency)}
            </Text>
          )}
        </View>
      )}
      <SwipeableRow onEdit={edit} onDelete={remove} actionsContainerStyle={styles.actions}>
        <SpendingEntryCard entry={entry} onPress={edit} onDelete={remove} showDate={!groupCurrency} />
      </SwipeableRow>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { width: '100%', maxWidth: SPENDING_LIST_WIDTH, alignSelf: 'center' },
  day: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: 10, paddingVertical: 10, paddingHorizontal: 2 },
  label: { fontSize: 13, fontWeight: '600', flexShrink: 1 },
  rule: { flexGrow: 1, height: 1 },
  total: { marginLeft: 'auto', fontVariant: ['tabular-nums'] },
  actions: { marginRight: 0, marginBottom: 0 },
});
