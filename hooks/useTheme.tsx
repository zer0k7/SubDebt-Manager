import React, { createContext, useContext, useEffect, useState, useMemo, useCallback } from 'react';
import { AppState, useColorScheme, LayoutAnimation, Platform, UIManager } from 'react-native';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { lightColors, darkColors, ThemeColors } from '../constants/colors';
import { subscribeVaultRestored } from '../utils/vaultEvents';
import {
  DynamicColorPalette,
  getSystemDynamicPalette,
  isDynamicColorSupported,
} from '../services/materialDynamicColor';

if (Platform.OS === 'android' && UIManager.setLayoutAnimationEnabledExperimental) {
  UIManager.setLayoutAnimationEnabledExperimental(true);
}

export type ThemeMode = 'light' | 'dark' | 'system';
export type AccentColor = 'blue' | 'green' | 'purple' | 'amber' | 'red';

interface ThemeContextType {
  mode: ThemeMode;
  isDark: boolean;
  accentColor: AccentColor;
  dynamicColorEnabled: boolean;
  dynamicColorSupported: boolean;
  colors: ThemeColors;
  setMode: (mode: ThemeMode) => void;
  setAccentColor: (color: AccentColor) => void;
  setDynamicColorEnabled: (enabled: boolean) => void;
}

export function hexToRgba(hex: string, alpha: number): string {
  if (!hex || typeof hex !== 'string' || !hex.startsWith('#')) {
    return `rgba(79, 195, 247, ${alpha})`;
  }
  let c = hex.substring(1);
  if (c.length === 3) {
    c = c
      .split('')
      .map((x) => x + x)
      .join('');
  }
  const num = parseInt(c, 16);
  return `rgba(${(num >> 16) & 255}, ${(num >> 8) & 255}, ${num & 255}, ${alpha})`;
}

export const ACCENT_PALETTE: Record<
  AccentColor,
  {
    dark: { primary: string; secondary: string; gradient: readonly [string, string]; glow: string };
    light: { primary: string; secondary: string; gradient: readonly [string, string]; glow: string };
  }
> = {
  blue: {
    dark: {
      primary: '#38bdf8',
      secondary: '#0284c7',
      gradient: ['#38bdf8', '#0284c7'],
      glow: 'rgba(56, 189, 248, 0.35)',
    },
    light: {
      primary: '#0284c7',
      secondary: '#0369a1',
      gradient: ['#0284c7', '#0369a1'],
      glow: 'rgba(2, 132, 199, 0.3)',
    },
  },
  green: {
    dark: {
      primary: '#66BB6A',
      secondary: '#2E7D32',
      gradient: ['#66BB6A', '#2E7D32'],
      glow: 'rgba(102, 187, 106, 0.4)',
    },
    light: {
      primary: '#16a34a',
      secondary: '#15803d',
      gradient: ['#16a34a', '#15803d'],
      glow: 'rgba(22, 163, 74, 0.3)',
    },
  },
  purple: {
    dark: {
      primary: '#A78BFA',
      secondary: '#7C3AED',
      gradient: ['#A78BFA', '#7C3AED'],
      glow: 'rgba(167, 139, 250, 0.4)',
    },
    light: {
      primary: '#7c3aed',
      secondary: '#6d28d9',
      gradient: ['#7c3aed', '#6d28d9'],
      glow: 'rgba(124, 58, 237, 0.3)',
    },
  },
  amber: {
    dark: {
      primary: '#FFB74D',
      secondary: '#F57C00',
      gradient: ['#FFB74D', '#F57C00'],
      glow: 'rgba(255, 183, 77, 0.4)',
    },
    light: {
      primary: '#d97706',
      secondary: '#b45309',
      gradient: ['#d97706', '#b45309'],
      glow: 'rgba(217, 119, 6, 0.3)',
    },
  },
  red: {
    dark: {
      primary: '#EF5350',
      secondary: '#D32F2F',
      gradient: ['#EF5350', '#D32F2F'],
      glow: 'rgba(239, 83, 80, 0.4)',
    },
    light: {
      primary: '#dc2626',
      secondary: '#b91c1c',
      gradient: ['#dc2626', '#b91c1c'],
      glow: 'rgba(220, 38, 38, 0.3)',
    },
  },
};

const defaultAlpha = (alpha: number) => hexToRgba('#0284c7', alpha);
const defaultThemeColors: ThemeColors = {
  ...lightColors,
  accent: {
    ...lightColors.accent,
    primary: '#0284c7',
    primaryDark: '#0369a1',
    gradient: ['#0284c7', '#0369a1'],
    glow: 'rgba(2, 132, 199, 0.3)',
    alpha: defaultAlpha,
  },
};

const ThemeContext = createContext<ThemeContextType>({
  mode: 'light',
  isDark: false,
  accentColor: 'blue',
  dynamicColorEnabled: false,
  dynamicColorSupported: false,
  colors: defaultThemeColors,
  setMode: () => {},
  setAccentColor: () => {},
  setDynamicColorEnabled: () => {},
});

export const ThemeProvider = ({ children }: { children: React.ReactNode }) => {
  const systemColorScheme = useColorScheme();
  const [mode, setModeState] = useState<ThemeMode>('light');
  const [accentColor, setAccentColorState] = useState<AccentColor>('blue');
  const [dynamicColorEnabled, setDynamicColorEnabledState] = useState(false);
  const [dynamicColorSupported, setDynamicColorSupported] = useState(false);
  const [dynamicPalette, setDynamicPalette] = useState<DynamicColorPalette | null>(null);
  const [isReady, setIsReady] = useState(false);

  const refreshDynamicPalette = useCallback(async () => {
    const supported = await isDynamicColorSupported();
    setDynamicColorSupported(supported);
    if (!supported) {
      setDynamicPalette(null);
      return;
    }
    const palette = await getSystemDynamicPalette();
    setDynamicPalette(palette);
  }, []);

  const loadTheme = useCallback(async () => {
    try {
      const [savedMode, savedAccent, savedDynamic] = await Promise.all([
        storage.getString(STORAGE_KEYS.APP_THEME),
        storage.getString(STORAGE_KEYS.APP_ACCENT_COLOR),
        storage.getString(STORAGE_KEYS.DYNAMIC_COLOR_ENABLED),
      ]);

      if (savedMode === 'light' || savedMode === 'dark' || savedMode === 'system') {
        setModeState(savedMode as ThemeMode);
      } else {
        setModeState('light');
      }

      if (savedAccent && ['blue', 'green', 'purple', 'amber', 'red'].includes(savedAccent)) {
        setAccentColorState(savedAccent as AccentColor);
      }

      setDynamicColorEnabledState(savedDynamic === 'true');
      await refreshDynamicPalette();
    } catch {
      setModeState('light');
    } finally {
      setIsReady(true);
    }
  }, [refreshDynamicPalette]);

  useEffect(() => {
    loadTheme();
    return subscribeVaultRestored(() => {
      loadTheme();
    });
  }, [loadTheme]);

  useEffect(() => {
    const sub = AppState.addEventListener('change', (nextState) => {
      if (nextState === 'active') {
        refreshDynamicPalette();
      }
    });
    return () => sub.remove();
  }, [refreshDynamicPalette]);

  const setMode = async (newMode: ThemeMode) => {
    LayoutAnimation.configureNext(LayoutAnimation.Presets.easeInEaseOut);
    setModeState(newMode);
    await storage.set(STORAGE_KEYS.APP_THEME, newMode);
  };

  const setAccentColor = async (newAccent: AccentColor) => {
    LayoutAnimation.configureNext(LayoutAnimation.Presets.easeInEaseOut);
    setAccentColorState(newAccent);
    await storage.set(STORAGE_KEYS.APP_ACCENT_COLOR, newAccent);
  };

  const setDynamicColorEnabled = async (enabled: boolean) => {
    LayoutAnimation.configureNext(LayoutAnimation.Presets.easeInEaseOut);
    setDynamicColorEnabledState(enabled);
    await storage.set(STORAGE_KEYS.DYNAMIC_COLOR_ENABLED, enabled ? 'true' : 'false');
    if (enabled) {
      await refreshDynamicPalette();
    }
  };

  const isDark = useMemo(() => {
    if (mode === 'system') {
      return systemColorScheme === 'dark';
    }
    return mode === 'dark';
  }, [mode, systemColorScheme]);

  const colors = useMemo(() => {
    const baseColors = isDark ? { ...darkColors } : { ...lightColors };
    const useDynamic = dynamicColorEnabled && dynamicColorSupported && dynamicPalette !== null;

    if (useDynamic && dynamicPalette) {
      const primaryHex = isDark ? dynamicPalette.primaryDark : dynamicPalette.primaryLight;
      const secondaryHex = isDark ? dynamicPalette.secondaryDark : dynamicPalette.secondaryLight;
      const bgPrimary = isDark ? dynamicPalette.bgDark : dynamicPalette.bgLight;
      const cardBg = isDark ? dynamicPalette.cardDark : dynamicPalette.cardLight;
      const surfaceMuted = isDark
        ? dynamicPalette.surfaceMutedDark
        : dynamicPalette.surfaceMutedLight;
      const containerTint = isDark
        ? dynamicPalette.containerDark
        : dynamicPalette.containerLight;
      const alphaFn = (opacity: number) => hexToRgba(primaryHex, opacity);

      return {
        ...baseColors,
        background: {
          primary: bgPrimary,
          secondary: bgPrimary,
          mesh: [bgPrimary, isDark ? cardBg : surfaceMuted, bgPrimary] as const,
        },
        glass: {
          ...baseColors.glass,
          card: cardBg,
          input: surfaceMuted,
          inputBorderFocused: alphaFn(0.6),
          nav: hexToRgba(cardBg, isDark ? 0.96 : 0.94),
        },
        accent: {
          ...baseColors.accent,
          purple: primaryHex,
          blue: primaryHex,
          blueDark: secondaryHex,
          primary: primaryHex,
          primaryDark: secondaryHex,
          gradient: [primaryHex, secondaryHex] as const,
          glow: alphaFn(0.35),
          alpha: alphaFn,
        },
        shadows: {
          ...baseColors.shadows,
          purpleGlow: primaryHex,
          blueGlow: primaryHex,
        },
        orb: {
          indigo: secondaryHex,
          violet: primaryHex,
          blue: containerTint,
        },
      };
    }

    const palette = isDark ? ACCENT_PALETTE[accentColor].dark : ACCENT_PALETTE[accentColor].light;
    const primaryHex = palette.primary;
    const secondaryHex = palette.secondary;
    const alphaFn = (opacity: number) => hexToRgba(primaryHex, opacity);

    return {
      ...baseColors,
      glass: {
        ...baseColors.glass,
        inputBorderFocused: alphaFn(0.6),
      },
      accent: {
        ...baseColors.accent,
        purple: primaryHex,
        blue: primaryHex,
        blueDark: secondaryHex,
        primary: primaryHex,
        primaryDark: secondaryHex,
        gradient: palette.gradient,
        glow: palette.glow,
        alpha: alphaFn,
      },
      shadows: {
        ...baseColors.shadows,
        purpleGlow: primaryHex,
      },
      orb: {
        ...baseColors.orb,
        violet: primaryHex,
        indigo: secondaryHex,
      },
    };
  }, [isDark, accentColor, dynamicColorEnabled, dynamicColorSupported, dynamicPalette]);

  if (!isReady) return null;

  return (
    <ThemeContext.Provider
      value={{
        mode,
        isDark,
        accentColor,
        dynamicColorEnabled,
        dynamicColorSupported,
        colors,
        setMode,
        setAccentColor,
        setDynamicColorEnabled,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
};

export const useTheme = () => useContext(ThemeContext);
