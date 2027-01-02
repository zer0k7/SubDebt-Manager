import React, { useState } from 'react';
import { Keyboard, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { useSettings } from '../../context/SettingsContext';
import { useCategoryManager } from '../../hooks/useCategoryManager';
import { getCategoryColor, getCategoryIcon } from '../../constants/categories';
import { dayKey, shiftDay } from '../../utils/calendar';
import { AppDatePicker } from '../AppDatePicker';
import { CategoryBadge, ui, useCategoryTheme } from '../categories/CategoryControls';
import { CategoryPicker } from '../categories/CategoryPicker';

interface SpendingDetailsProps {
  category: string;
  suggested?: boolean;
  entries: readonly { category: string }[];
  onCategory: (name: string) => void;
  spentAt: Date;
  onDate: (date: Date) => void;
}

export function SpendingDetailsFields({ category, suggested, entries, onCategory, spentAt, onDate }: SpendingDetailsProps) {
  const p = useCategoryTheme();
  const router = useRouter();
  const { allCategories } = useCategoryManager();
  const { formatDate } = useSettings();
  const [dialog, setDialog] = useState<'pick' | 'create' | 'date'>();
  const close = () => setDialog(undefined);
  const current = allCategories.find(item => item.name.toLowerCase() === category.toLowerCase());
  const today = new Date();
  const relative = dayKey(spentAt) === dayKey(today) ? 'Today' : dayKey(spentAt) === dayKey(shiftDay(today, -1)) ? 'Yesterday' : '';
  const open = (next: 'pick' | 'create' | 'date') => {
    Keyboard.dismiss();
    setDialog(next);
  };
  return (
    <View style={{ marginBottom: 12 }}>
      <View style={[ui.row, { minHeight: 40, flexWrap: 'wrap' }]}>
        <Text style={[ui.label, { color: p.secondary }]}>Category</Text>
        {suggested && <Text style={{ fontSize: 12, fontWeight: '600', color: p.action }}>Suggested</Text>}
        <TouchableOpacity accessibilityRole="button" style={[ui.row, { marginLeft: 'auto', paddingVertical: 9 }]}
          onPress={() => router.push('/modals/manage-categories')}>
          <Ionicons name="options-outline" size={16} color={p.action} />
          <Text style={[ui.label, { color: p.action }]}>Manage</Text>
        </TouchableOpacity>
      </View>
      <View style={{ backgroundColor: p.surface, borderWidth: 1, borderColor: p.border, borderRadius: 18, paddingHorizontal: 13 }}>
        <View style={ui.row}>
          <TouchableOpacity accessibilityRole="button" accessibilityLabel={'Change category, ' + category}
            style={[ui.row, { flex: 1, paddingVertical: 12 }]} onPress={() => open('pick')}>
            <CategoryBadge color={current?.color ?? getCategoryColor(category)} icon={current?.icon ?? getCategoryIcon(category)} size={38} />
            <View style={{ flex: 1 }}>
              <Text style={{ fontSize: 15, fontWeight: '700', color: p.text }}>{category}</Text>
              <Text style={{ fontSize: 12, color: p.secondary, marginTop: 2 }}>{current?.group || 'Saved category'}</Text>
            </View>
            <Ionicons name="chevron-down" color={p.secondary} size={17} />
          </TouchableOpacity>
          <TouchableOpacity accessibilityRole="button" accessibilityLabel="New category" onPress={() => open('create')}
            style={[ui.center, { width: 42, height: 42, borderRadius: 13, backgroundColor: p.accentSoft }]}>
            <Ionicons name="add" size={23} color={p.action} />
          </TouchableOpacity>
        </View>
        <TouchableOpacity accessibilityRole="button" onPress={() => open('date')}
          style={[ui.row, { paddingVertical: 14, borderTopWidth: 1, borderColor: p.divider, flexWrap: 'wrap' }]}>
          <View style={[ui.center, { width: 38 }]}><Ionicons name="calendar-outline" size={19} color={p.secondary} /></View>
          <Text style={[ui.label, { color: p.secondary }]}>Date</Text>
          <Text style={[ui.label, { color: p.text, marginLeft: 'auto', flexShrink: 1 }]}>
            {relative ? relative + ' · ' : ''}{formatDate(spentAt.toISOString())}
          </Text>
          <Ionicons name="chevron-forward" size={15} color={p.secondary} />
        </TouchableOpacity>
      </View>
      {(dialog === 'pick' || dialog === 'create') && (
        <CategoryPicker categories={allCategories} entries={entries} value={category} create={dialog === 'create'} close={close}
          select={name => { Haptics.selectionAsync(); onCategory(name); close(); }} />
      )}
      <AppDatePicker visible={dialog === 'date'} title="Spending date" date={spentAt} maximumDate={today}
        onCancel={close} onConfirm={date => { onDate(date); close(); }} />
    </View>
  );
}
