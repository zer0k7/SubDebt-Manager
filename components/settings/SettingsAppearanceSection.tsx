import React from 'react';
import { StyleSheet, Switch, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  ACCENT_PALETTE,
  AccentColor,
  ThemeMode,
  useTheme,
} from '../../hooks/useTheme';
import { HomePalette, getContrastInk } from '../../utils/homeFormat';
import {
  SettingsBadge,
  SettingsRow,
  SettingsSectionCard,
  SettingsSegmentedControl,
} from './SettingsPrimitives';

const ACCENT_OPTIONS: readonly AccentColor[] = [
  'blue',
  'green',
  'purple',
  'amber',
  'red',
];

const THEME_OPTIONS = [
  { value: 'system' as ThemeMode, label: 'System' },
  { value: 'light' as ThemeMode, label: 'Light' },
  { value: 'dark' as ThemeMode, label: 'Dark' },
];

const DENSITY_OPTIONS = [
  { value: 'comfortable' as const, label: 'Comfort' },
  { value: 'compact' as const, label: 'Compact' },
];

const NUMBER_FORMAT_OPTIONS = [
  { value: 'standard' as const, label: '1,234' },
  { value: 'european' as const, label: '1.234' },
  { value: 'space' as const, label: '1 234' },
];

const WEEK_START_OPTIONS = [
  { value: 'monday' as const, label: 'Mon' },
  { value: 'sunday' as const, label: 'Sun' },
  { value: 'saturday' as const, label: 'Sat' },
];

interface SettingsAppearanceSectionProps {
  palette: HomePalette;
  isCompact: boolean;
  currencyCode: string;
  currencySymbol: string;
  currencyName: string;
  mode: ThemeMode;
  accentColor: AccentColor;
  dynamicColorEnabled: boolean;
  dynamicColorSupported: boolean;
  cardDensityMode: 'comfortable' | 'compact';
  numberFormat: 'standard' | 'european' | 'space';
  weekStartDay: 'monday' | 'sunday' | 'saturday';
  onOpenCurrencyPicker: () => void;
  onChangeMode: (mode: ThemeMode) => void;
  onChangeAccent: (accent: AccentColor) => void;
  onToggleDynamicColor: (enabled: boolean) => void;
  onChangeDensity: (density: 'comfortable' | 'compact') => void;
  onChangeNumberFormat: (fmt: 'standard' | 'european' | 'space') => void;
  onChangeWeekStart: (day: 'monday' | 'sunday' | 'saturday') => void;
}

export const SettingsAppearanceSection: React.FC<SettingsAppearanceSectionProps> = ({
  palette,
  isCompact,
  currencyCode,
  currencySymbol,
  currencyName,
  mode,
  accentColor,
  dynamicColorEnabled,
  dynamicColorSupported,
  cardDensityMode,
  numberFormat,
  weekStartDay,
  onOpenCurrencyPicker,
  onChangeMode,
  onChangeAccent,
  onToggleDynamicColor,
  onChangeDensity,
  onChangeNumberFormat,
  onChangeWeekStart,
}) => {
  const { colors, isDark } = useTheme();
  const trackOff = isDark ? 'rgba(255, 255, 255, 0.14)' : 'rgba(15, 23, 42, 0.14)';
  const usingWallpaper = dynamicColorEnabled && dynamicColorSupported;

  return (
    <SettingsSectionCard
      title="Appearance & Region"
      subtitle="Theme, accent & number format"
      palette={palette}
      isCompact={isCompact}
    >
      <SettingsRow
        icon="cash-outline"
        title="Base currency"
        subtitle={`${currencySymbol} · ${currencyName}`}
        palette={palette}
        onPress={onOpenCurrencyPicker}
        rightSlot={
          <View style={[styles.currencyPill, { backgroundColor: palette.surfaceMuted }]}>
            <Text style={[styles.currencyCode, { color: colors.text.primary }]}>
              {currencyCode}
            </Text>
            <Ionicons name="chevron-forward" size={14} color={colors.text.muted} />
          </View>
        }
      />

      <SettingsRow
        icon="contrast-outline"
        title="Theme"
        subtitle="Match system, light, or dark AMOLED"
        palette={palette}
      >
        <SettingsSegmentedControl
          options={THEME_OPTIONS}
          value={mode}
          palette={palette}
          onChange={onChangeMode}
        />
      </SettingsRow>

      <SettingsRow
        icon="image-outline"
        title="Dynamic color"
        subtitle={
          dynamicColorSupported
            ? 'Match app colors to your wallpaper'
            : 'Available on Android 12 or newer'
        }
        palette={palette}
        disabledVisual={!dynamicColorSupported}
        badge={
          <SettingsBadge
            label={usingWallpaper ? 'Wallpaper' : dynamicColorSupported ? 'Material You' : 'Android 12+'}
            color={usingWallpaper ? palette.accent : colors.text.muted}
            backgroundColor={usingWallpaper ? palette.accentSoft : palette.surfaceMuted}
          />
        }
        rightSlot={
          <Switch
            value={usingWallpaper}
            disabled={!dynamicColorSupported}
            onValueChange={(val) => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onToggleDynamicColor(val);
            }}
            trackColor={{ false: trackOff, true: palette.accent }}
            thumbColor="#FFFFFF"
          />
        }
      />

      <SettingsRow
        icon="color-palette-outline"
        title="Accent color"
        subtitle={
          usingWallpaper
            ? 'Using wallpaper palette · turn off Dynamic color to pick manually'
            : 'Applied across navigation and controls'
        }
        palette={palette}
        disabledVisual={usingWallpaper}
      >
        <View style={styles.swatchRow}>
          {ACCENT_OPTIONS.map((key) => {
            const swatchHex = isDark
              ? ACCENT_PALETTE[key].dark.primary
              : ACCENT_PALETTE[key].light.primary;
            const selected = !usingWallpaper && accentColor === key;
            return (
              <TouchableOpacity
                key={key}
                style={[
                  styles.swatchOuter,
                  {
                    borderColor: selected ? colors.text.primary : 'transparent',
                  },
                ]}
                disabled={usingWallpaper}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  onChangeAccent(key);
                }}
                activeOpacity={0.78}
                accessibilityRole="button"
                accessibilityState={{ selected, disabled: usingWallpaper }}
                accessibilityLabel={`${key} accent color`}
              >
                <View style={[styles.swatchDot, { backgroundColor: swatchHex }]}>
                  {selected ? (
                    <Ionicons
                      name="checkmark"
                      size={16}
                      color={getContrastInk(swatchHex)}
                    />
                  ) : null}
                </View>
              </TouchableOpacity>
            );
          })}
        </View>
      </SettingsRow>

      <SettingsRow
        icon="layers-outline"
        title="Card density"
        subtitle="Spacing for list cards across tabs"
        palette={palette}
      >
        <SettingsSegmentedControl
          options={DENSITY_OPTIONS}
          value={cardDensityMode}
          palette={palette}
          onChange={onChangeDensity}
        />
      </SettingsRow>

      <SettingsRow
        icon="calculator-outline"
        title="Number format"
        subtitle="Separators used for money values"
        palette={palette}
      >
        <SettingsSegmentedControl
          options={NUMBER_FORMAT_OPTIONS}
          value={numberFormat}
          palette={palette}
          onChange={onChangeNumberFormat}
        />
      </SettingsRow>

      <SettingsRow
        icon="calendar-outline"
        title="Week starts on"
        subtitle="First column in calendar views"
        palette={palette}
        showDivider={false}
      >
        <SettingsSegmentedControl
          options={WEEK_START_OPTIONS}
          value={weekStartDay}
          palette={palette}
          onChange={onChangeWeekStart}
        />
      </SettingsRow>
    </SettingsSectionCard>
  );
};

const styles = StyleSheet.create({
  currencyPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 10,
  },
  currencyCode: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  swatchRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  swatchOuter: {
    flex: 1,
    height: 40,
    borderRadius: 12,
    borderWidth: 2,
    padding: 3,
    alignItems: 'center',
    justifyContent: 'center',
  },
  swatchDot: {
    width: '100%',
    height: '100%',
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
