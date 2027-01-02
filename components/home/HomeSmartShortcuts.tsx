import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette, formatRelativeBackup } from '../../utils/homeFormat';

interface HomeSmartShortcutsProps {
  palette: HomePalette;
  walletCount: number;
  cloudProviderLabel?: string;
  cloudAutoEnabled: boolean;
  localAutoEnabled: boolean;
  lastBackupIso?: string;
  isCompact: boolean;
  gap: number;
  onOpenWallet: () => void;
  onOpenSettings: () => void;
}

export const HomeSmartShortcuts: React.FC<HomeSmartShortcutsProps> = ({
  palette,
  walletCount,
  cloudProviderLabel,
  cloudAutoEnabled,
  localAutoEnabled,
  lastBackupIso,
  isCompact,
  gap,
  onOpenWallet,
  onOpenSettings,
}) => {
  const { colors } = useTheme();
  const isProtected = Boolean(cloudProviderLabel && cloudAutoEnabled) || localAutoEnabled;
  const syncColor = isProtected ? palette.pos : palette.warn;
  const syncBg = isProtected ? palette.posBg : palette.warnBg;
  const syncLabel = cloudProviderLabel
    ? `${cloudProviderLabel} · ${formatRelativeBackup(lastBackupIso)}`
    : localAutoEnabled
    ? `Local auto · ${formatRelativeBackup(lastBackupIso)}`
    : 'Setup backup';

  return (
    <View style={[styles.row, { gap: isCompact ? 8 : gap }]}>
      <TouchableOpacity
        style={[
          styles.card,
          {
            backgroundColor: palette.surface,
            borderColor: palette.border,
            padding: isCompact ? 11 : 13,
          },
        ]}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          onOpenWallet();
        }}
        activeOpacity={0.78}
        accessibilityRole="button"
        accessibilityLabel="Open ID and Card Wallet"
      >
        <View
          style={[
            styles.iconBox,
            {
              width: isCompact ? 34 : 38,
              height: isCompact ? 34 : 38,
              borderRadius: isCompact ? 11 : 13,
              backgroundColor: palette.accentSoft,
            },
          ]}
        >
          <Ionicons name="wallet-outline" size={isCompact ? 17 : 19} color={palette.accent} />
        </View>
        <View style={styles.textBlock}>
          <Text
            style={[styles.title, { color: colors.text.primary, fontSize: isCompact ? 12.5 : 13.5 }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.8}
          >
            {isCompact ? 'Card Wallet' : 'ID & Card Wallet'}
          </Text>
          <Text
            style={[styles.subtitle, { color: colors.text.muted }]}
            numberOfLines={1}
          >
            {walletCount > 0 ? `${walletCount} saved offline` : 'Add cards or IDs'}
          </Text>
        </View>
      </TouchableOpacity>

      <TouchableOpacity
        style={[
          styles.card,
          {
            backgroundColor: palette.surface,
            borderColor: palette.border,
            padding: isCompact ? 11 : 13,
          },
        ]}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          onOpenSettings();
        }}
        activeOpacity={0.78}
        accessibilityRole="button"
        accessibilityLabel="Open Backup and Sync settings"
      >
        <View
          style={[
            styles.iconBox,
            {
              width: isCompact ? 34 : 38,
              height: isCompact ? 34 : 38,
              borderRadius: isCompact ? 11 : 13,
              backgroundColor: syncBg,
            },
          ]}
        >
          <Ionicons
            name={isProtected ? 'cloud-done-outline' : 'cloud-offline-outline'}
            size={isCompact ? 17 : 19}
            color={syncColor}
          />
        </View>
        <View style={styles.textBlock}>
          <Text
            style={[styles.title, { color: colors.text.primary, fontSize: isCompact ? 12.5 : 13.5 }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.8}
          >
            Backup & Sync
          </Text>
          <View style={styles.statusLine}>
            <View style={[styles.dot, { backgroundColor: syncColor }]} />
            <Text style={[styles.subtitle, { color: colors.text.muted }]} numberOfLines={1}>
              {syncLabel}
            </Text>
          </View>
        </View>
      </TouchableOpacity>
    </View>
  );
};

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
  },
  card: {
    flex: 1,
    minWidth: 0,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    borderRadius: 22,
    borderWidth: 1,
  },
  iconBox: {
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  textBlock: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  title: {
    fontWeight: '700',
  },
  statusLine: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    minWidth: 0,
  },
  dot: {
    width: 6,
    height: 6,
    borderRadius: 3,
    flexShrink: 0,
  },
  subtitle: {
    fontSize: 11.5,
    fontWeight: '500',
    flexShrink: 1,
  },
});
