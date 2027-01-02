import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HOME_QUICK_ACTIONS, HomeQuickActionId } from '../../constants/home';
import { HomePalette } from '../../utils/homeFormat';

interface HomeQuickActionsProps {
  palette: HomePalette;
  isCompact: boolean;
  horizontal: boolean;
  gap: number;
  onAction: (id: HomeQuickActionId) => void;
}

export const HomeQuickActions: React.FC<HomeQuickActionsProps> = ({
  palette,
  isCompact,
  horizontal,
  gap,
  onAction,
}) => {
  const { colors, isDark } = useTheme();

  return (
    <View style={[styles.row, { gap: isCompact ? 6 : gap }]}>
      {HOME_QUICK_ACTIONS.map((action) => {
        const isPrimary = Boolean(action.isPrimary);
        const iconWrapBg = isPrimary
          ? isDark
            ? 'rgba(0, 0, 0, 0.22)'
            : 'rgba(255, 255, 255, 0.78)'
          : palette.surfaceMuted;

        return (
          <TouchableOpacity
            key={action.id}
            style={[
              styles.tile,
              horizontal ? styles.tileHorizontal : styles.tileVertical,
              {
                backgroundColor: isPrimary ? palette.accentSoft : palette.surface,
                borderColor: isPrimary ? 'transparent' : palette.border,
                paddingVertical: horizontal ? 11 : isCompact ? 9 : 11,
                paddingHorizontal: horizontal ? 12 : isCompact ? 4 : 6,
                borderRadius: isCompact ? 18 : 20,
              },
            ]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onAction(action.id);
            }}
            activeOpacity={0.78}
            accessibilityRole="button"
            accessibilityLabel={action.label}
          >
            <View
              style={[
                styles.iconWrap,
                {
                  width: isCompact ? 32 : 36,
                  height: isCompact ? 32 : 36,
                  borderRadius: isCompact ? 11 : 12,
                  backgroundColor: iconWrapBg,
                },
              ]}
            >
              <Ionicons
                name={action.icon}
                size={isCompact ? 17 : 19}
                color={isPrimary ? palette.accent : colors.text.primary}
              />
            </View>
            <Text
              style={[
                styles.label,
                {
                  fontSize: isCompact ? 11 : horizontal ? 13 : 12,
                  color: isPrimary ? palette.accent : colors.text.secondary,
                },
              ]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.82}
            >
              {action.label}
            </Text>
          </TouchableOpacity>
        );
      })}
    </View>
  );
};

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
  },
  tile: {
    flex: 1,
    minWidth: 0,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
  },
  tileVertical: {
    flexDirection: 'column',
    gap: 6,
  },
  tileHorizontal: {
    flexDirection: 'row',
    gap: 10,
  },
  iconWrap: {
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  label: {
    fontWeight: '600',
    textAlign: 'center',
    flexShrink: 1,
  },
});
