import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity, useWindowDimensions } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';

interface HomeSmartShortcutsProps {
  walletCount: number;
  cloudProviderLabel?: string;
  cloudAutoEnabled: boolean;
  localAutoEnabled: boolean;
  lastBackupIso?: string;
  onOpenWallet: () => void;
  onOpenSettings: () => void;
}

const formatRelativeBackup = (iso?: string): string => {
  if (!iso) return 'Preferences, Security & Sync';
  const date = new Date(iso);
  if (isNaN(date.getTime())) return 'Preferences, Security & Sync';
  const diffMs = Date.now() - date.getTime();
  const diffMins = Math.floor(diffMs / 60000);
  if (diffMins < 1) return 'Synced just now';
  if (diffMins < 60) return `Synced ${diffMins}m ago`;
  const diffHours = Math.floor(diffMins / 60);
  if (diffHours < 24) return `Synced ${diffHours}h ago`;
  return `Last sync ${date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}`;
};

export const HomeSmartShortcuts: React.FC<HomeSmartShortcutsProps> = ({
  walletCount,
  cloudProviderLabel,
  cloudAutoEnabled,
  localAutoEnabled,
  lastBackupIso,
  onOpenWallet,
  onOpenSettings,
}) => {
  const { colors, isDark } = useTheme();
  const { width } = useWindowDimensions();
  const isCompact = width < 365;
  const styles = getStyles(colors, isDark, isCompact);

  const hasAnyAutoProtection = Boolean(cloudProviderLabel && cloudAutoEnabled) || localAutoEnabled;
  const settingsBadgeText = cloudProviderLabel
    ? cloudAutoEnabled
      ? 'Cloud Synced'
      : 'Drive Linked'
    : localAutoEnabled
    ? 'Local Auto'
    : 'Setup Backup';

  const settingsTone = hasAnyAutoProtection ? colors.accent.green : colors.accent.amber;
  const settingsSub = cloudProviderLabel
    ? `${cloudProviderLabel} · ${formatRelativeBackup(lastBackupIso)}`
    : formatRelativeBackup(lastBackupIso);

  return (
    <View style={styles.row}>
      <TouchableOpacity
        style={styles.card}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          onOpenWallet();
        }}
        activeOpacity={0.82}
      >
        <View style={styles.cardTop}>
          <View style={[styles.iconBox, { backgroundColor: 'rgba(14, 165, 233, 0.14)' }]}>
            <Ionicons name="card-outline" size={isCompact ? 17 : 19} color="#0EA5E9" />
          </View>
          <View style={[styles.statusPill, { backgroundColor: 'rgba(14, 165, 233, 0.14)' }]}>
            <Text style={[styles.statusPillText, { color: '#0EA5E9' }]} numberOfLines={1}>
              {walletCount > 0 ? `${walletCount} Saved` : 'Add Card'}
            </Text>
          </View>
        </View>

        <View style={styles.textBlock}>
          <Text style={styles.title} numberOfLines={1} adjustsFontSizeToFit minimumFontScale={0.82}>
            Card & ID Wallet
          </Text>
          <Text style={styles.subtitle} numberOfLines={1}>
            {walletCount > 0 ? 'Cards, CVV, ATM PINs & IDs' : 'Store Debit, Credit & IDs offline'}
          </Text>
        </View>
      </TouchableOpacity>

      <TouchableOpacity
        style={styles.card}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          onOpenSettings();
        }}
        activeOpacity={0.82}
      >
        <View style={styles.cardTop}>
          <View style={[styles.iconBox, { backgroundColor: `${settingsTone}1F` }]}>
            <Ionicons name="settings-outline" size={isCompact ? 17 : 19} color={settingsTone} />
          </View>
          <View style={[styles.statusPill, { backgroundColor: `${settingsTone}1F` }]}>
            <Text style={[styles.statusPillText, { color: settingsTone }]} numberOfLines={1}>
              {settingsBadgeText}
            </Text>
          </View>
        </View>

        <View style={styles.textBlock}>
          <Text style={styles.title} numberOfLines={1} adjustsFontSizeToFit minimumFontScale={0.82}>
            Settings & Sync
          </Text>
          <Text style={styles.subtitle} numberOfLines={1}>
            {settingsSub}
          </Text>
        </View>
      </TouchableOpacity>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean, isCompact: boolean) =>
  StyleSheet.create({
    row: {
      flexDirection: 'row',
      gap: isCompact ? 8 : 10,
    },
    card: {
      flex: 1,
      minWidth: 0,
      padding: isCompact ? 11 : 13,
      borderRadius: 18,
      backgroundColor: colors.glass.card,
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      gap: 10,
    },
    cardTop: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 6,
    },
    iconBox: {
      width: isCompact ? 30 : 34,
      height: isCompact ? 30 : 34,
      borderRadius: isCompact ? 9 : 11,
      alignItems: 'center',
      justifyContent: 'center',
    },
    statusPill: {
      paddingHorizontal: 7,
      paddingVertical: 3,
      borderRadius: 8,
      maxWidth: '62%',
    },
    statusPillText: {
      fontSize: isCompact ? 9.5 : 10,
      fontWeight: '700',
    },
    textBlock: {
      gap: 2,
    },
    title: {
      color: colors.text.primary,
      fontSize: isCompact ? 12.5 : 13.5,
      fontWeight: '800',
    },
    subtitle: {
      color: colors.text.muted,
      fontSize: isCompact ? 10 : 10.5,
      fontWeight: '500',
    },
  });
