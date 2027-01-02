import React from 'react';
import {
  ActivityIndicator,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette, getContrastInk } from '../../utils/homeFormat';

export const SETTINGS_METRICS = {
  cardRadius: 20,
  controlRadius: 10,
  pillRadius: 999,
  iconBoxSize: 32,
  iconBoxRadius: 9,
  controlHeight: 36,
  actionBtnHeight: 40,
  rowMinHeight: 48,
} as const;

interface SettingsSectionCardProps {
  title: string;
  subtitle?: string;
  rightSlot?: React.ReactNode;
  palette: HomePalette;
  isCompact: boolean;
  children: React.ReactNode;
}

export const SettingsSectionCard: React.FC<SettingsSectionCardProps> = ({
  title,
  subtitle,
  rightSlot,
  palette,
  isCompact,
  children,
}) => {
  const { colors } = useTheme();
  return (
    <View style={styles.sectionWrap}>
      <View style={styles.sectionHeader}>
        <View style={styles.sectionTitleWrap}>
          <Text style={[styles.sectionTitle, { color: colors.text.primary }]} numberOfLines={1}>
            {title}
          </Text>
          {subtitle ? (
            <Text style={[styles.sectionSubtitle, { color: colors.text.muted }]} numberOfLines={1}>
              {subtitle}
            </Text>
          ) : null}
        </View>
        {rightSlot ? <View style={styles.sectionRight}>{rightSlot}</View> : null}
      </View>
      <View
        style={[
          styles.card,
          {
            backgroundColor: palette.surface,
            borderColor: palette.border,
            paddingHorizontal: isCompact ? 14 : 16,
            paddingVertical: 4,
          },
        ]}
      >
        {children}
      </View>
    </View>
  );
};

interface SettingsBadgeProps {
  label: string;
  color: string;
  backgroundColor: string;
}

export const SettingsBadge: React.FC<SettingsBadgeProps> = ({
  label,
  color,
  backgroundColor,
}) => (
  <View style={[styles.badge, { backgroundColor }]}>
    <Text style={[styles.badgeText, { color }]} numberOfLines={1}>
      {label}
    </Text>
  </View>
);

interface SettingsRowProps {
  icon: keyof typeof Ionicons.glyphMap;
  title: string;
  subtitle?: string;
  palette: HomePalette;
  iconColor?: string;
  iconBg?: string;
  badge?: React.ReactNode;
  rightSlot?: React.ReactNode;
  showDivider?: boolean;
  disabledVisual?: boolean;
  onPress?: () => void;
  children?: React.ReactNode;
}

export const SettingsRow: React.FC<SettingsRowProps> = ({
  icon,
  title,
  subtitle,
  palette,
  iconColor,
  iconBg,
  badge,
  rightSlot,
  showDivider = true,
  disabledVisual = false,
  onPress,
  children,
}) => {
  const { colors } = useTheme();
  const resolvedIconColor = iconColor || palette.accent;
  const resolvedIconBg = iconBg || palette.accentSoft;

  const inner = (
    <View
      style={[
        styles.rowOuter,
        showDivider && { borderBottomWidth: 1, borderBottomColor: palette.divider },
        disabledVisual && styles.disabledOpacity,
      ]}
    >
      <View style={styles.rowMain}>
        <View style={[styles.iconBox, { backgroundColor: resolvedIconBg }]}>
          <Ionicons name={icon} size={18} color={resolvedIconColor} />
        </View>
        <View style={styles.rowMeta}>
          <View style={styles.rowTitleLine}>
            <Text
              style={[styles.rowTitle, { color: colors.text.primary }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.86}
            >
              {title}
            </Text>
            {badge}
          </View>
          {subtitle ? (
            <Text style={[styles.rowSubtitle, { color: colors.text.muted }]} numberOfLines={2}>
              {subtitle}
            </Text>
          ) : null}
        </View>
        {rightSlot ? <View style={styles.rowRight}>{rightSlot}</View> : null}
      </View>
      {children ? <View style={styles.rowBelow}>{children}</View> : null}
    </View>
  );

  if (!onPress) {
    return inner;
  }

  return (
    <TouchableOpacity
      onPress={() => {
        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
        onPress();
      }}
      activeOpacity={0.72}
      accessibilityRole="button"
      accessibilityLabel={title}
    >
      {inner}
    </TouchableOpacity>
  );
};

export interface SegmentedOption<T extends string> {
  value: T;
  label: string;
}

interface SettingsSegmentedControlProps<T extends string> {
  options: readonly SegmentedOption<T>[];
  value: T;
  palette: HomePalette;
  disabled?: boolean;
  onChange: (value: T) => void;
}

export function SettingsSegmentedControl<T extends string>({
  options,
  value,
  palette,
  disabled = false,
  onChange,
}: SettingsSegmentedControlProps<T>) {
  const { colors } = useTheme();
  const activeInk = getContrastInk(palette.accent);

  return (
    <View style={[styles.segTrack, { backgroundColor: palette.surfaceMuted }]}>
      {options.map((opt) => {
        const active = opt.value === value;
        return (
          <TouchableOpacity
            key={opt.value}
            style={[
              styles.segItem,
              active && { backgroundColor: palette.accent },
            ]}
            disabled={disabled}
            activeOpacity={0.78}
            onPress={() => {
              if (!active) {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                onChange(opt.value);
              }
            }}
            accessibilityRole="button"
            accessibilityState={{ selected: active, disabled }}
            accessibilityLabel={opt.label}
          >
            <Text
              style={[
                styles.segLabel,
                {
                  color: active ? activeInk : colors.text.secondary,
                  fontWeight: active ? '700' : '600',
                },
              ]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.82}
            >
              {opt.label}
            </Text>
          </TouchableOpacity>
        );
      })}
    </View>
  );
}

interface SettingsActionButtonProps {
  label: string;
  icon: keyof typeof Ionicons.glyphMap;
  palette: HomePalette;
  variant?: 'primary' | 'soft' | 'neutral' | 'danger';
  loading?: boolean;
  disabled?: boolean;
  flex?: boolean;
  onPress: () => void;
}

export const SettingsActionButton: React.FC<SettingsActionButtonProps> = ({
  label,
  icon,
  palette,
  variant = 'soft',
  loading = false,
  disabled = false,
  flex = false,
  onPress,
}) => {
  const { colors } = useTheme();

  const bgColor =
    variant === 'primary'
      ? palette.accent
      : variant === 'danger'
      ? palette.negBg
      : variant === 'neutral'
      ? palette.surfaceMuted
      : palette.accentSoft;

  const fgColor =
    variant === 'primary'
      ? getContrastInk(palette.accent)
      : variant === 'danger'
      ? palette.neg
      : variant === 'neutral'
      ? colors.text.primary
      : palette.accent;

  return (
    <TouchableOpacity
      style={[
        styles.actionBtn,
        flex && styles.actionBtnFlex,
        { backgroundColor: bgColor },
        (disabled || loading) && styles.disabledOpacity,
      ]}
      disabled={disabled || loading}
      activeOpacity={0.78}
      onPress={() => {
        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
        onPress();
      }}
      accessibilityRole="button"
      accessibilityLabel={label}
    >
      {loading ? (
        <ActivityIndicator size="small" color={fgColor} />
      ) : (
        <>
          <Ionicons name={icon} size={16} color={fgColor} />
          <Text
            style={[styles.actionBtnText, { color: fgColor }]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.82}
          >
            {label}
          </Text>
        </>
      )}
    </TouchableOpacity>
  );
};

const styles = StyleSheet.create({
  sectionWrap: {
    gap: 8,
  },
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
    paddingHorizontal: 6,
  },
  sectionTitleWrap: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  sectionSubtitle: {
    fontSize: 12,
    fontWeight: '500',
  },
  sectionRight: {
    flexShrink: 0,
  },
  card: {
    borderRadius: SETTINGS_METRICS.cardRadius,
    borderWidth: 1,
    overflow: 'hidden',
  },
  badge: {
    paddingHorizontal: 8,
    paddingVertical: 2.5,
    borderRadius: SETTINGS_METRICS.pillRadius,
    flexShrink: 0,
  },
  badgeText: {
    fontSize: 11,
    fontWeight: '700',
  },
  rowOuter: {
    paddingVertical: 9,
    minHeight: SETTINGS_METRICS.rowMinHeight,
    justifyContent: 'center',
  },
  rowMain: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  iconBox: {
    width: SETTINGS_METRICS.iconBoxSize,
    height: SETTINGS_METRICS.iconBoxSize,
    borderRadius: SETTINGS_METRICS.iconBoxRadius,
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  rowMeta: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  rowTitleLine: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    minWidth: 0,
  },
  rowTitle: {
    fontSize: 14,
    fontWeight: '600',
    flexShrink: 1,
  },
  rowSubtitle: {
    fontSize: 12,
    fontWeight: '500',
    lineHeight: 16,
  },
  rowRight: {
    flexShrink: 0,
    alignItems: 'flex-end',
    justifyContent: 'center',
  },
  rowBelow: {
    marginTop: 10,
  },
  disabledOpacity: {
    opacity: 0.52,
  },
  segTrack: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: SETTINGS_METRICS.controlRadius,
    padding: 3,
    gap: 3,
    height: SETTINGS_METRICS.controlHeight,
  },
  segItem: {
    flex: 1,
    minWidth: 0,
    height: '100%',
    borderRadius: SETTINGS_METRICS.controlRadius - 3,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 8,
  },
  segLabel: {
    fontSize: 12.5,
  },
  actionBtn: {
    height: SETTINGS_METRICS.actionBtnHeight,
    borderRadius: SETTINGS_METRICS.controlRadius,
    paddingHorizontal: 14,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 7,
  },
  actionBtnFlex: {
    flex: 1,
    minWidth: 0,
  },
  actionBtnText: {
    fontSize: 13,
    fontWeight: '700',
  },
});
