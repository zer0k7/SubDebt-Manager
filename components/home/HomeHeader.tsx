import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { TelegramChannelLink } from '../TelegramChannelLink';
import { HomePalette } from '../../utils/homeFormat';

interface HomeHeaderProps {
  subtitle: string;
  palette: HomePalette;
  privacyMode: boolean;
  needsBackupDot: boolean;
  isCompact: boolean;
  onTogglePrivacy: () => void;
  onOpenSettings: () => void;
}

export const HomeHeader: React.FC<HomeHeaderProps> = ({
  subtitle,
  palette,
  privacyMode,
  needsBackupDot,
  isCompact,
  onTogglePrivacy,
  onOpenSettings,
}) => {
  const { colors } = useTheme();
  const btnSize = isCompact ? 38 : 42;

  return (
    <View style={styles.row}>
      <View style={styles.titleBlock}>
        <Text
          style={[
            styles.title,
            { color: colors.text.primary, fontSize: isCompact ? 24 : 28 },
          ]}
          numberOfLines={1}
        >
          Home
        </Text>
        <Text
          style={[styles.subtitle, { color: colors.text.muted }]}
          numberOfLines={1}
        >
          {subtitle}
        </Text>
      </View>

      <View style={styles.actions}>
        <TelegramChannelLink iconSize={btnSize} />
        <TouchableOpacity
          style={[
            styles.iconBtn,
            {
              width: btnSize,
              height: btnSize,
              borderRadius: btnSize / 2,
              backgroundColor: palette.surface,
              borderColor: palette.border,
            },
          ]}
          onPress={onTogglePrivacy}
          activeOpacity={0.78}
          hitSlop={{ top: 6, bottom: 6, left: 4, right: 4 }}
          accessibilityRole="button"
          accessibilityLabel={privacyMode ? 'Show amounts' : 'Hide amounts'}
        >
          <Ionicons
            name={privacyMode ? 'eye-off-outline' : 'eye-outline'}
            size={19}
            color={privacyMode ? palette.accent : colors.text.secondary}
          />
        </TouchableOpacity>

        <TouchableOpacity
          style={[
            styles.iconBtn,
            {
              width: btnSize,
              height: btnSize,
              borderRadius: btnSize / 2,
              backgroundColor: palette.surface,
              borderColor: palette.border,
            },
          ]}
          onPress={onOpenSettings}
          activeOpacity={0.78}
          hitSlop={{ top: 6, bottom: 6, left: 4, right: 4 }}
          accessibilityRole="button"
          accessibilityLabel="Open settings"
        >
          <Ionicons name="settings-outline" size={19} color={colors.text.secondary} />
          {needsBackupDot && (
            <View
              style={[
                styles.statusDot,
                { backgroundColor: palette.warn, borderColor: palette.surface },
              ]}
            />
          )}
        </TouchableOpacity>
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
    paddingTop: 6,
    paddingBottom: 2,
  },
  titleBlock: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  title: {
    fontWeight: '800',
    letterSpacing: -0.6,
  },
  subtitle: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  actions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    flexShrink: 0,
  },
  iconBtn: {
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
  },
  statusDot: {
    position: 'absolute',
    top: 8,
    right: 8,
    width: 8,
    height: 8,
    borderRadius: 4,
    borderWidth: 1.5,
  },
});
