import React, { useMemo, useState } from 'react';
import { Keyboard, ScrollView, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { CategoryDefinition } from '../../constants/categories';
import { matchesCategory, recentCategories } from '../../utils/categoryPicker';
import { ui, CategoryBadge, CategorySearch, CategorySheet, SheetButton, SheetHeading, useCategoryTheme } from './CategoryControls';
import { CategoryEditor } from './CategoryEditor';

interface PickerProps {
  categories: CategoryDefinition[];
  entries: readonly { category: string }[];
  value: string;
  select: (name: string) => void;
  close: () => void;
  create: boolean;
}

export function CategoryPicker({ categories, entries, value, select, close, create }: PickerProps) {
  const p = useCategoryTheme();
  const { width, fontScale } = useWindowDimensions();
  const [editing, setEditing] = useState(create);
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState('All');
  const recent = useMemo(() => recentCategories(entries, categories), [entries, categories]);
  const groups = useMemo(() => Array.from(new Set(categories.map(cat => cat.group))), [categories]);
  const results = categories.filter(cat => matchesCategory(cat, query));
  const sections = (query.trim() ? ['Results'] : filter === 'All' ? groups : [filter]).map(label => ({
    label,
    items: query.trim() ? results : results.filter(cat => label === 'Custom' ? cat.isCustom : cat.group === label),
  }));
  if (!query.trim() && filter === 'All' && recent.length) sections.unshift({ label: 'Recent', items: recent });
  const single = width / fontScale < 335;
  return (
    <CategorySheet close={editing && !create ? () => setEditing(false) : close}>
      {editing ? (
        <CategoryEditor close={close} back={create ? undefined : () => setEditing(false)}
          initialName={query.trim()} onSaved={select} />
      ) : (
        <>
          <SheetHeading title="Choose category" close={close} />
          <CategorySearch placeholder="Search categories or keywords" query={query} onChange={setQuery} />
          {!query.trim() && (
            <ScrollView horizontal showsHorizontalScrollIndicator={false} style={{ flexGrow: 0, flexShrink: 0 }}
              contentContainerStyle={{ gap: 7, paddingVertical: 10 }}>
              {['All', 'Custom', ...groups].map(item => (
                <TouchableOpacity key={item} accessibilityRole="button" accessibilityState={{ selected: filter === item }}
                  onPress={() => setFilter(item)} style={{ backgroundColor: filter === item ? p.accentStrong : p.surfaceMuted,
                    paddingHorizontal: 14, paddingVertical: 10, borderRadius: 20 }}>
                  <Text style={[ui.label, { color: filter === item ? p.action : p.secondary }]}>{item}</Text>
                </TouchableOpacity>
              ))}
            </ScrollView>
          )}
          <ScrollView key={query.trim() ? 'search' : filter} keyboardShouldPersistTaps="handled" keyboardDismissMode="on-drag"
            style={{ flex: 1 }} showsVerticalScrollIndicator={false}>
            {sections.every(section => !section.items.length) && (
              <Text style={[ui.empty, { color: p.secondary }]}>{query.trim() ? 'No match. Create a category with this name below.' : 'Your custom categories will appear here.'}</Text>
            )}
            {sections.map(({ label, items }) => items.length > 0 && (
              <View key={label}>
                <Text style={[ui.section, { color: p.secondary }]}>{label}</Text>
                <View style={{ flexDirection: 'row', flexWrap: 'wrap', marginHorizontal: -4 }}>
                  {items.map(item => {
                    const selected = item.name.toLowerCase() === value.toLowerCase();
                    return (
                      <View key={item.name} style={{ width: single ? '100%' : '50%', padding: 4 }}>
                        <TouchableOpacity accessibilityRole="button" accessibilityState={{ selected }} onPress={() => select(item.name)}
                          style={[ui.row, { flex: 1, padding: 9, borderRadius: 15, borderWidth: 1,
                            backgroundColor: selected ? p.accentSoft : p.surfaceMuted, borderColor: selected ? p.action : p.border }]}>
                          <CategoryBadge icon={item.icon} color={item.color} size={32} />
                          <Text style={[ui.label, { flex: 1, color: selected ? p.action : p.text }]}>{item.name}</Text>
                          {selected && <Ionicons name="checkmark" size={15} color={p.action} />}
                        </TouchableOpacity>
                      </View>
                    );
                  })}
                </View>
              </View>
            ))}
          </ScrollView>
          <SheetButton add label="New category" onPress={() => { Keyboard.dismiss(); setEditing(true); }} />
        </>
      )}
    </CategorySheet>
  );
}
