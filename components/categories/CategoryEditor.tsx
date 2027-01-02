import React, { useMemo, useRef, useState } from 'react';
import { FlatList, Keyboard, Text, TextInput, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  CATEGORY_GROUPS, CATEGORY_ICON_EXCLUSIONS, CATEGORY_TABS, COLOR_PALETTE,
  CategoryDefinition, EXTENDED_CATEGORY_ICONS,
} from '../../constants/categories';
import { useCategoryManager } from '../../hooks/useCategoryManager';
import { iconLabel, matchesIcon, parseCategoryColor, suggestCategoryStyle } from '../../utils/categoryPicker';
import { getContrastInk } from '../../utils/homeFormat';
import { CategoryBadge, CategorySearch, SheetButton, SheetHeading, ui, useCategoryTheme } from './CategoryControls';

const library = Array.from(new Set([
  ...EXTENDED_CATEGORY_ICONS.map(item => item.name),
  ...Object.keys(Ionicons.glyphMap).filter(name => name.endsWith('-outline') || name.startsWith('logo-')),
])).filter(name => name in Ionicons.glyphMap && !CATEGORY_ICON_EXCLUSIONS.test(name));

interface EditorProps {
  initial?: CategoryDefinition;
  initialName?: string;
  close: () => void;
  back?: () => void;
  onSaved: (name: string) => void;
}

export function CategoryEditor({ initial, initialName, close, back, onSaved }: EditorProps) {
  const p = useCategoryTheme();
  const { width, fontScale } = useWindowDimensions();
  const { allCategories, updateCategory, addCategory } = useCategoryManager();
  const list = useRef<FlatList<string>>(null);
  const [name, setName] = useState(initial?.name ?? initialName ?? '');
  const [group, setGroup] = useState(initial?.group);
  const [icon, setIcon] = useState(initial?.icon);
  const [hex, setHex] = useState(initial?.color);
  const [query, setQuery] = useState('');
  const [tab, setTab] = useState<typeof CATEGORY_TABS[number]>('Icon');
  const [failed, setFailed] = useState(false);
  const suggestion = useMemo(() => suggestCategoryStyle(name, group), [name, group]);
  const activeIcon = icon ?? suggestion.icon;
  const color = parseCategoryColor(hex ?? suggestion.color);
  const trimmed = name.trim();
  const duplicate = allCategories.some(item => item.name !== initial?.name && item.name.trim().toLowerCase() === trimmed.toLowerCase());
  const error = duplicate ? 'A category with this name already exists.' :
    !color ? 'Enter six hex digits or choose a color.' : failed ? 'Could not save. Try another name.' : '';
  const icons = useMemo(() => [...new Set([...suggestion.recommendations, ...library])]
    .filter(item => item in Ionicons.glyphMap && matchesIcon(item, query)), [suggestion, query]);
  const choices = tab === 'Icon' ? icons : tab === 'Color' ? COLOR_PALETTE : Array.from(CATEGORY_GROUPS);
  const columns = tab === 'Group' ? (width / fontScale < 340 ? 1 : 2) :
    Math.max(4, Math.min(tab === 'Color' ? 8 : 9, Math.floor((Math.min(width, 536) - 32) / (tab === 'Color' ? 40 : 50))));
  const value = tab === 'Group' ? suggestion.group : tab === 'Icon' ? activeIcon : color;
  const select = (choice: string) => {
    Keyboard.dismiss();
    Haptics.selectionAsync();
    list.current?.scrollToOffset({ offset: 0, animated: false });
    if (tab === 'Group') setGroup(choice);
    else if (tab === 'Icon') setIcon(choice);
    else setHex(choice);
  };
  const save = () => {
    if (!trimmed || error || !color) return;
    const draft = { name: trimmed, icon: activeIcon, color, group: suggestion.group };
    const saved = initial ? updateCategory(initial.name, draft) : addCategory(draft);
    if (!saved) return setFailed(true);
    Keyboard.dismiss();
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    onSaved(trimmed);
  };
  const header = (
    <View style={{ gap: 12, paddingVertical: 6 }}>
      <View style={[ui.row, { borderRadius: 17, borderColor: p.border, borderWidth: 1, padding: 12, gap: 13 }]}>
        <CategoryBadge icon={activeIcon} color={color ?? suggestion.color} size={46} />
        <View style={{ flex: 1 }}>
          <TextInput value={name} onChangeText={text => { setName(text); setFailed(false); }}
            accessibilityLabel="Category name" placeholder="Category name" placeholderTextColor={p.secondary}
            style={{ fontSize: 17, fontWeight: '700', color: p.text, paddingVertical: 3 }} />
          <Text style={{ color: p.secondary, fontSize: 12 }}>{suggestion.group}</Text>
        </View>
        {(icon || group || hex !== undefined) && (
          <TouchableOpacity hitSlop={7} accessibilityRole="button" accessibilityLabel="Suggest icon, group and color from name"
            onPress={() => { setGroup(undefined); setIcon(undefined); setHex(undefined); setQuery(''); }}>
            <Text style={[ui.label, { color: p.action }]}>Auto</Text>
          </TouchableOpacity>
        )}
      </View>
      <View style={[ui.row, { padding: 4, gap: 3, borderRadius: 14, backgroundColor: p.surfaceMuted }]}>
        {CATEGORY_TABS.map(item => (
          <TouchableOpacity key={item} accessibilityRole="tab" accessibilityState={{ selected: tab === item }}
            onPress={() => { Keyboard.dismiss(); setTab(item); }}
            style={[ui.center, { flex: 1, paddingVertical: 10, borderRadius: 11, backgroundColor: tab === item ? p.surface : undefined }]}>
            <Text style={[ui.label, { color: tab === item ? p.action : p.secondary }]}>{item}</Text>
          </TouchableOpacity>
        ))}
      </View>
      {tab === 'Icon' ? (
        <CategorySearch placeholder="Search icons, like coffee or train" query={query} onChange={setQuery} />
      ) : tab === 'Color' ? (
        <View style={[ui.row, ui.input, { backgroundColor: p.surfaceMuted }]}>
          <View style={{ width: 22, height: 22, borderRadius: 11, backgroundColor: color ?? p.surface, borderWidth: 1, borderColor: p.border }} />
          <Text style={[ui.label, { color: p.secondary }]}>Custom hex</Text>
          <TextInput accessibilityLabel="Custom hex color" autoCapitalize="characters" autoCorrect={false}
            value={hex ?? suggestion.color} onChangeText={setHex} selectTextOnFocus
            style={{ color: p.text, flex: 1, fontSize: 15, fontWeight: '600', textAlign: 'right', paddingVertical: 8 }} />
        </View>
      ) : null}
      <Text style={[ui.label, { color: p.secondary }]}>
        {tab === 'Icon' ? (query ? icons.length + ' results' : 'Suggested first · ' + icons.length + ' icons') :
          tab === 'Color' ? 'Preset colors' : 'Choose a group'}
      </Text>
    </View>
  );

  return (
    <>
      <SheetHeading title={initial ? 'Edit category' : 'New category'} close={close} back={back} />
      <FlatList ref={list} key={columns} data={choices} numColumns={columns} keyExtractor={item => item}
        keyboardShouldPersistTaps="handled" keyboardDismissMode="on-drag" style={{ flex: 1 }}
        ListHeaderComponent={header} initialNumToRender={10} windowSize={4} showsVerticalScrollIndicator={false}
        ListEmptyComponent={<Text style={[ui.empty, { color: p.secondary }]}>Try another icon name.</Text>}
        renderItem={({ item }) => {
          const selected = item === value;
          return (
            <TouchableOpacity accessibilityRole="button" accessibilityLabel={tab === 'Icon' ? iconLabel(item) : item}
              accessibilityState={{ selected }} onPress={() => select(item)}
              style={{ width: `${100 / columns}%`, padding: 3 }}>
              {tab === 'Color' ? (
                <View style={[ui.center, { aspectRatio: 1, width: '100%', borderRadius: 30, borderWidth: selected ? 2 : 1,
                  borderColor: selected ? p.text : p.border, backgroundColor: item }]}>
                  {selected && <Ionicons name="checkmark" color={getContrastInk(item)} size={19} />}
                </View>
              ) : (
                <View style={[ui.center, { minHeight: 46, flex: 1, borderRadius: 13, padding: 6, borderWidth: 1,
                  borderColor: selected ? p.action : p.surfaceMuted, backgroundColor: selected ? p.accentSoft : p.surfaceMuted }]}>
                  {tab === 'Group' ? <Text style={[ui.label, { color: selected ? p.action : p.text, textAlign: 'center' }]}>{item}</Text> :
                    <Ionicons name={item as keyof typeof Ionicons.glyphMap} size={22} color={selected ? p.action : p.text} />}
                </View>
              )}
            </TouchableOpacity>
          );
        }} />
      {!!error && <Text accessibilityLiveRegion="polite" style={{ color: p.error, marginTop: 6 }}>{error}</Text>}
      <SheetButton label={initial ? 'Save changes' : back ? 'Create and select' : 'Create category'} disabled={!trimmed || !!error} onPress={save} />
    </>
  );
}
