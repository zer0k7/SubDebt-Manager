import React from 'react';
import { KeyboardAvoidingView, Modal, Platform, Pressable, StyleSheet, Text, TextInput, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { overlayScrim } from '../../constants/colors';
import { useMotionConfig } from '../../hooks/useMotionConfig';
import { useTheme } from '../../hooks/useTheme';
import { getContrastInk, getHomePalette } from '../../utils/homeFormat';

export function useCategoryTheme() {
  const { colors, isDark } = useTheme();
  const palette = getHomePalette(colors, isDark);
  return {
    ...palette,
    text: colors.text.primary,
    secondary: colors.text.secondary,
    action: isDark ? colors.accent.primary : colors.accent.primaryDark,
    error: colors.status.expired.text,
  };
}

export function CategoryBadge({ icon, color, size = 34 }: { icon: string; color: string; size?: number }) {
  const { border } = useCategoryTheme();
  return (
    <View style={[ui.center, { width: size, height: size, backgroundColor: color, borderColor: border, borderWidth: 1, borderRadius: size * 0.33 }]}>
      <Ionicons name={icon as keyof typeof Ionicons.glyphMap} size={Math.round(size * 0.55)} color={getContrastInk(color)} />
    </View>
  );
}

export function CategorySheet({ children, close }: { children: React.ReactNode; close: () => void }) {
  const p = useCategoryTheme();
  const { reduceMotion } = useMotionConfig();
  const { width } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const wide = width >= 600;
  return (
    <Modal transparent visible statusBarTranslucent animationType={reduceMotion ? 'none' : 'fade'} onRequestClose={close}>
      <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined}
        style={{ flex: 1, backgroundColor: overlayScrim, paddingTop: insets.top + 10 }}>
        <Pressable style={StyleSheet.absoluteFill} onPress={close} accessibilityLabel="Dismiss categories" />
        <View pointerEvents="box-none" style={{ flex: 1, justifyContent: wide ? 'center' : 'flex-end', alignItems: 'center', paddingHorizontal: Math.max(insets.left, insets.right) }}>
          <View accessibilityViewIsModal style={{ width: '100%', maxWidth: 536, height: '100%', maxHeight: 690,
            paddingHorizontal: 16, paddingTop: 8, paddingBottom: Math.max(12, insets.bottom),
            borderTopLeftRadius: 26, borderTopRightRadius: 26, borderRadius: wide ? 26 : 0, backgroundColor: p.surface }}>
            {children}
          </View>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

export function SheetHeading({ title, close, back }: { title: string; close: () => void; back?: () => void }) {
  const p = useCategoryTheme();
  return (
    <View style={[ui.row, { minHeight: 52 }]}>
      {back && <TouchableOpacity onPress={back} accessibilityRole="button" accessibilityLabel="Back to categories" hitSlop={10}>
        <Ionicons name="arrow-back" color={p.text} size={22} />
      </TouchableOpacity>}
      <Text accessibilityRole="header" style={{ fontWeight: '700', fontSize: 20, color: p.text, flex: 1 }}>{title}</Text>
      <TouchableOpacity onPress={close} accessibilityRole="button" accessibilityLabel="Close" hitSlop={6} style={[ui.round, { backgroundColor: p.surfaceMuted }]}>
        <Ionicons name="close" color={p.secondary} size={19} />
      </TouchableOpacity>
    </View>
  );
}

export function CategorySearch({ placeholder, query, onChange }: { placeholder: string; query: string; onChange: (value: string) => void }) {
  const p = useCategoryTheme();
  return (
    <View style={[ui.row, ui.input, { backgroundColor: p.surfaceMuted }]}>
      <Ionicons name="search" size={18} color={p.secondary} />
      <TextInput placeholder={placeholder} accessibilityLabel={placeholder} value={query} onChangeText={onChange}
        autoCorrect={false} placeholderTextColor={p.secondary} style={{ flex: 1, color: p.text, fontSize: 14, paddingVertical: 8 }} />
      {!!query && <TouchableOpacity accessibilityLabel="Clear search" hitSlop={8} onPress={() => onChange('')}>
        <Ionicons name="close-circle" size={18} color={p.secondary} />
      </TouchableOpacity>}
    </View>
  );
}

export function SheetButton({ label, onPress, disabled, add }: { label: string; onPress: () => void; disabled?: boolean; add?: boolean }) {
  const p = useCategoryTheme();
  const ink = getContrastInk(p.action);
  return (
    <TouchableOpacity accessibilityRole="button" accessibilityState={{ disabled }} disabled={disabled} onPress={onPress}
      style={[ui.row, ui.center, { backgroundColor: p.action, opacity: disabled ? 0.45 : 1, marginTop: 10, padding: 13, borderRadius: 15 }]}>
      {add && <Ionicons name="add" color={ink} size={20} />}
      <Text style={{ color: ink, fontSize: 15, fontWeight: '700' }}>{label}</Text>
    </TouchableOpacity>
  );
}

export const ui = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: 9 },
  center: { justifyContent: 'center', alignItems: 'center' },
  input: { paddingHorizontal: 12, minHeight: 44, borderRadius: 14 },
  round: { width: 34, height: 34, borderRadius: 18, justifyContent: 'center', alignItems: 'center' },
  label: { fontSize: 13, fontWeight: '600' },
  section: { fontSize: 13, fontWeight: '700', marginTop: 12, marginBottom: 9 },
  empty: { textAlign: 'center', padding: 22, lineHeight: 21 },
});
