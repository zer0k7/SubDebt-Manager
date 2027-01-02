import React, { useState } from 'react';
import {
  FlatList, KeyboardAvoidingView, Modal, Platform, Pressable, ScrollView, StyleSheet,
  Text, TextInput, TouchableOpacity, useWindowDimensions, View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { avatarColors, overlayScrim } from '../constants/colors';
import { brandKeys, subscriptionBrands } from '../constants/subscriptionIconMap';
import { useTheme } from '../hooks/useTheme';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';
import { IconKey, searchBrands } from '../utils/subscriptionIcons';
import { SubscriptionIcon } from './SubscriptionIcon';

interface BrandIconPickerModalProps {
  visible: boolean;
  onClose: () => void;
  onSelectIcon: (iconKey?: IconKey, color?: string) => void;
  selectedIconKey?: string;
  selectedColor?: string;
}

export function BrandIconPickerModal(props: BrandIconPickerModalProps) {
  if (!props.visible) return null;
  return <BrandPicker {...props} />;
}

function BrandPicker({ onClose, onSelectIcon, selectedIconKey, selectedColor }: BrandIconPickerModalProps) {
  const { colors, isDark } = useTheme();
  const palette = getHomePalette(colors, isDark);
  const insets = useSafeAreaInsets();
  const { width, height, fontScale } = useWindowDimensions();
  const [search, setSearch] = useState('');
  const [showColors, setShowColors] = useState(false);
  const columns = Math.max(2, Math.min(6, Math.floor((width - 24) / (84 * Math.max(fontScale, 1)))));
  const filtered = searchBrands(search);
  const activeInk = isDark ? palette.accent : colors.accent.primaryDark;

  function choose(key?: IconKey, color?: string) {
    Haptics.selectionAsync();
    onSelectIcon(key, color);
    onClose();
  }

  return (
    <Modal visible transparent animationType="slide" statusBarTranslucent onRequestClose={onClose}>
      <KeyboardAvoidingView
        style={[styles.overlay, { backgroundColor: overlayScrim, paddingTop: insets.top }]}
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      >
        <Pressable style={StyleSheet.absoluteFill} onPress={onClose} accessibilityLabel="Close picker" />
        <View style={[styles.sheet, {
          height: Math.min(710, height * 0.85),
          paddingBottom: Math.max(12, insets.bottom),
          backgroundColor: palette.surface,
        }]}>
          <View style={styles.header}>
            <Text style={[styles.title, { color: colors.text.primary }]}>Subscription style</Text>
            <TouchableOpacity accessibilityLabel="Close" accessibilityRole="button" onPress={onClose} style={styles.control}>
              <Ionicons name="close" size={23} color={colors.text.secondary} />
            </TouchableOpacity>
          </View>
          <View style={[styles.tabs, { backgroundColor: palette.surfaceMuted }]}>
            {['Logos', 'Colors'].map((label, index) => {
              const selected = showColors === (index === 1);
              return (
                <TouchableOpacity key={label} onPress={() => setShowColors(index === 1)}
                  accessibilityRole="tab" accessibilityState={{ selected }}
                  style={[styles.tab, selected && { backgroundColor: palette.surface }]}>
                  <Text style={[styles.tabText, { color: selected ? activeInk : colors.text.secondary }]}>{label}</Text>
                </TouchableOpacity>
              );
            })}
          </View>
          {showColors ? (
            <ScrollView contentContainerStyle={styles.swatches}>
              {avatarColors.map(color => (
                <TouchableOpacity key={color} accessibilityRole="button" accessibilityLabel={color}
                  accessibilityState={{ selected: selectedColor === color }}
                  onPress={() => choose(undefined, color)} style={[styles.swatch, { backgroundColor: color }]}>
                  {selectedColor === color && <Ionicons name="checkmark" size={24} color={getContrastInk(color)} />}
                </TouchableOpacity>
              ))}
            </ScrollView>
          ) : (
            <>
              <View style={[styles.search, { borderColor: palette.border, backgroundColor: palette.surfaceMuted }]}>
                <Ionicons name="search-outline" size={18} color={colors.text.secondary} />
                <TextInput style={[styles.input, { color: colors.text.primary }]}
                  placeholder={`Search ${brandKeys.length} brands`} accessibilityLabel="Search brands"
                  placeholderTextColor={colors.text.secondary} autoCorrect={false}
                  value={search} onChangeText={setSearch} autoCapitalize="none" />
                {!!search && (
                  <TouchableOpacity onPress={() => setSearch('')} accessibilityLabel="Clear search" style={styles.control}>
                    <Ionicons name="close-circle" size={19} color={colors.text.secondary} />
                  </TouchableOpacity>
                )}
              </View>
              <FlatList
                key={columns}
                numColumns={columns}
                keyboardShouldPersistTaps="handled"
                keyboardDismissMode="on-drag"
                data={filtered}
                keyExtractor={key => key}
                contentContainerStyle={styles.grid}
                ListHeaderComponent={!search.trim() ? (
                  <TouchableOpacity style={styles.auto} accessibilityRole="button" onPress={() => choose()}>
                    <Ionicons name="sync-outline" size={16} color={activeInk} />
                    <Text style={[styles.tabText, { color: activeInk }]}>Match by name</Text>
                  </TouchableOpacity>
                ) : null}
                ListEmptyComponent={<Text style={[styles.empty, { color: colors.text.secondary }]}>No matching brands</Text>}
                renderItem={({ item }) => {
                  const selected = selectedIconKey === item;
                  const label = subscriptionBrands[item][0];
                  return (
                    <TouchableOpacity
                      accessibilityRole="button" accessibilityState={{ selected }} accessibilityLabel={label}
                      style={[styles.cell, { width: `${100 / columns}%` }]}
                      onPress={() => choose(item)}
                    >
                      <View style={[styles.tile, selected && { backgroundColor: palette.accentSoft, borderColor: palette.accent }]}>
                        <SubscriptionIcon name={item} size={44} />
                        <Text style={[styles.label, { color: selected ? activeInk : colors.text.primary }]} numberOfLines={2}>
                          {label}
                        </Text>
                        {selected && (
                          <View style={[styles.tick, { backgroundColor: palette.accent }]}>
                            <Ionicons name="checkmark" size={12} color={getContrastInk(palette.accent)} />
                          </View>
                        )}
                      </View>
                    </TouchableOpacity>
                  );
                }}
              />
            </>
          )}
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  overlay: { flex: 1, justifyContent: 'flex-end', alignItems: 'center' },
  sheet: { width: '100%', maxWidth: 620, maxHeight: '100%', borderTopLeftRadius: 26, borderTopRightRadius: 26 },
  header: { flexDirection: 'row', alignItems: 'center', paddingLeft: 20, paddingRight: 8, paddingVertical: 8 },
  title: { flex: 1, fontSize: 19, fontWeight: '700', letterSpacing: -0.4 },
  control: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
  tabs: { flexDirection: 'row', marginHorizontal: 16, borderRadius: 14, padding: 4 },
  tab: { flex: 1, minHeight: 38, alignItems: 'center', justifyContent: 'center', borderRadius: 11 },
  tabText: { fontSize: 14, fontWeight: '600' },
  search: { flexDirection: 'row', alignItems: 'center', minHeight: 46, gap: 8, marginHorizontal: 16, marginTop: 12, paddingLeft: 14, borderRadius: 13, borderWidth: 1 },
  input: { flex: 1, minHeight: 44, fontSize: 15, paddingVertical: 6 },
  grid: { paddingHorizontal: 12, paddingBottom: 16, paddingTop: 8 },
  auto: { minHeight: 42, flexDirection: 'row', gap: 6, alignItems: 'center', paddingHorizontal: 8 },
  cell: { padding: 2 },
  tile: { flex: 1, alignItems: 'center', borderRadius: 15, paddingVertical: 9, gap: 7, borderWidth: 1, borderColor: 'transparent' },
  label: { fontSize: 12, textAlign: 'center', fontWeight: '500' },
  tick: { position: 'absolute', top: 5, right: 5, padding: 2, borderRadius: 9 },
  empty: { textAlign: 'center', marginTop: 30 },
  swatches: { padding: 24, gap: 16, flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center' },
  swatch: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
});
