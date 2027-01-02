import React, { useState } from 'react';
import { StyleSheet, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { FloatingTopHeader } from '../FloatingTopHeader';
import { useTheme } from '../../hooks/useTheme';
import { SPENDING_HEADER_ACTIONS } from '../../constants/spendingList';
import { getHomePalette } from '../../utils/homeFormat';

export type SpendingView = 'overview' | 'entries';

interface Props {
  view: SpendingView;
  onChange: (mode: SpendingView) => void;
}

export function SpendingHeader({ view, onChange }: Props) {
  const { colors, isDark } = useTheme();
  const p = getHomePalette(colors, isDark);
  const { width, fontScale } = useWindowDimensions();
  const [open, setOpen] = useState(false);
  const router = useRouter();
  const compact = width < 310 + 175 * fontScale;
  const accent = isDark ? p.accent : colors.accent.primaryDark;
  const actions = SPENDING_HEADER_ACTIONS.map(item => (
    <TouchableOpacity key={item.route} accessibilityRole="button" accessibilityLabel={item.label}
      onPress={() => { setOpen(false); router.push(item.route); }}
      style={[styles.button, compact && styles.action, { backgroundColor: p.surfaceMuted }]}>
      <Ionicons name={item.icon} size={18} color={colors.text.primary} />
      {compact && <Text style={{ color: colors.text.primary, fontSize: 12, fontWeight: '600', textAlign: 'center' }}>{item.label}</Text>}
    </TouchableOpacity>
  ));
  return (
    <FloatingTopHeader
      title="Daily Spending"
      subtitle={view === 'entries' ? 'Entries' : 'Overview'}
      rightActions={
        <>
          <View style={[styles.switch, { backgroundColor: p.surfaceMuted }]}>
            {(['overview', 'entries'] as const).map(mode => (
              <TouchableOpacity key={mode} accessibilityRole="tab" accessibilityState={{ selected: view === mode }}
                accessibilityLabel={mode === 'entries' ? 'All entries' : 'Overview'}
                onPress={() => {
                  setOpen(false);
                  if (view !== mode) {
                    Haptics.selectionAsync();
                    onChange(mode);
                  }
                }}
                style={[styles.button, { backgroundColor: view === mode ? p.accentStrong : undefined }]}>
                <Ionicons name={mode === 'overview' ? 'stats-chart' : 'list'} size={18} color={view === mode ? accent : colors.text.secondary} />
              </TouchableOpacity>
            ))}
          </View>
          {compact ? (
            <TouchableOpacity accessibilityRole="button" accessibilityState={{ expanded: open }}
              accessibilityLabel="Spending tools" onPress={() => setOpen(!open)} style={[styles.button, { backgroundColor: p.surfaceMuted }]}>
              <Ionicons name={open ? 'close' : 'ellipsis-horizontal'} size={19} color={colors.text.primary} />
            </TouchableOpacity>
          ) : actions}
        </>
      }>
      {compact && open && <View style={styles.tools}>{actions}</View>}
    </FloatingTopHeader>
  );
}

const styles = StyleSheet.create({
  switch: { flexDirection: 'row', padding: 3, borderRadius: 16 },
  button: { width: 39, minHeight: 38, borderRadius: 13, alignItems: 'center', justifyContent: 'center' },
  tools: { flexDirection: 'row', gap: 6 },
  action: { flex: 1, gap: 5, paddingVertical: 9 },
});
