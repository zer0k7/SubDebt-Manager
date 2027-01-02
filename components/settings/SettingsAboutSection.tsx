import React from 'react';
import { Image, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { TelegramChannelLink } from '../TelegramChannelLink';
import { HomePalette } from '../../utils/homeFormat';
import {
  SETTINGS_METRICS,
  SettingsActionButton,
  SettingsBadge,
} from './SettingsPrimitives';

const APP_FACTS: readonly { icon: keyof typeof Ionicons.glyphMap; label: string }[] = [
  { icon: 'shield-checkmark-outline', label: '100% Offline' },
  { icon: 'lock-closed-outline', label: 'On-Device Vault' },
  { icon: 'logo-github', label: 'Open Source' },
  { icon: 'ban-outline', label: 'Zero Ads' },
];

interface SettingsAboutSectionProps {
  palette: HomePalette;
  version: string;
  checkingUpdate: boolean;
  isCompact: boolean;
  onOpenWhatsNew: () => void;
  onCheckUpdates: () => void;
  onOpenWebsite: () => void;
}

export const SettingsAboutSection: React.FC<SettingsAboutSectionProps> = ({
  palette,
  version,
  checkingUpdate,
  isCompact,
  onOpenWhatsNew,
  onCheckUpdates,
  onOpenWebsite,
}) => {
  const { colors } = useTheme();

  return (
    <View style={styles.wrap}>
      <View
        style={[
          styles.card,
          {
            backgroundColor: palette.surface,
            borderColor: palette.border,
            padding: isCompact ? 16 : 20,
          },
        ]}
      >
        <View style={styles.identityRow}>
          <Image source={require('../../assets/icon.png')} style={styles.logo} />
          <View style={styles.identityMeta}>
            <Text style={[styles.appName, { color: colors.text.primary }]} numberOfLines={1}>
              SubDebt Manager
            </Text>
            <View style={styles.versionLine}>
              <Text style={[styles.versionText, { color: colors.text.muted }]}>
                Version {version}
              </Text>
              <SettingsBadge
                label="Offline"
                color={palette.accent}
                backgroundColor={palette.accentSoft}
              />
            </View>
          </View>
        </View>

        <View style={styles.factsRow}>
          {APP_FACTS.map((fact) => (
            <View
              key={fact.label}
              style={[styles.factChip, { backgroundColor: palette.surfaceMuted }]}
            >
              <Ionicons name={fact.icon} size={13} color={colors.text.secondary} />
              <Text style={[styles.factText, { color: colors.text.secondary }]} numberOfLines={1}>
                {fact.label}
              </Text>
            </View>
          ))}
        </View>

        <View style={[styles.buttonRow, isCompact && styles.compactButtons]}>
          <SettingsActionButton
            label="What's new"
            icon="newspaper-outline"
            palette={palette}
            variant="neutral"
            flex={!isCompact}
            onPress={onOpenWhatsNew}
          />
          <SettingsActionButton
            label="Check updates"
            icon="refresh-outline"
            palette={palette}
            variant="primary"
            flex={!isCompact}
            loading={checkingUpdate}
            onPress={onCheckUpdates}
          />
        </View>

        <TelegramChannelLink />

        <View style={[styles.privacyNote, { backgroundColor: palette.surfaceMuted }]}>
          <View style={styles.privacyHeader}>
            <Ionicons name="shield-checkmark-outline" size={14} color={palette.pos} />
            <Text style={[styles.privacyTitle, { color: colors.text.primary }]}>
              Privacy & anonymous diagnostics
            </Text>
          </View>
          <Text style={[styles.privacyBody, { color: colors.text.muted }]}>
            Only minimal anonymous app version and device stats are used to verify stability.
            Financial records, names, and balances never leave your device.
          </Text>
        </View>

        <TouchableOpacity
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            onOpenWebsite();
          }}
          activeOpacity={0.72}
          style={styles.creditBtn}
        >
          <Text style={[styles.creditText, { color: colors.text.muted }]}>
            Built by zer0k7 Lab · subdebt.zer0k7lab.tech
          </Text>
        </TouchableOpacity>
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  wrap: {
    gap: 8,
  },
  card: {
    borderRadius: SETTINGS_METRICS.cardRadius,
    borderWidth: 1,
    gap: 14,
  },
  identityRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  logo: {
    width: 52,
    height: 52,
    borderRadius: 15,
    flexShrink: 0,
  },
  identityMeta: {
    flex: 1,
    minWidth: 0,
    gap: 4,
  },
  appName: {
    fontSize: 17,
    fontWeight: '800',
    letterSpacing: -0.3,
  },
  versionLine: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  versionText: {
    fontSize: 12.5,
    fontWeight: '600',
  },
  factsRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  factChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 10,
  },
  factText: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  buttonRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  compactButtons: { flexDirection: 'column', alignItems: 'stretch' },
  privacyNote: {
    borderRadius: 14,
    padding: 12,
    gap: 5,
  },
  privacyHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  privacyTitle: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  privacyBody: {
    fontSize: 11.5,
    lineHeight: 16,
    fontWeight: '500',
  },
  creditBtn: {
    alignItems: 'center',
    paddingVertical: 2,
  },
  creditText: {
    fontSize: 11.5,
    fontWeight: '600',
  },
});
