import { ThemeColors } from '../constants/colors';
import { hexToRgba } from '../hooks/useTheme';

export interface HomePalette {
  bg: string;
  surface: string;
  surfaceMuted: string;
  border: string;
  divider: string;
  accent: string;
  accentSoft: string;
  accentStrong: string;
  pos: string;
  posBg: string;
  neg: string;
  negBg: string;
  warn: string;
  warnBg: string;
  shadowColor: string;
  shadowOpacity: number;
}

export function getHomePalette(colors: ThemeColors, isDark: boolean): HomePalette {
  const accent = colors.accent.primary;
  return {
    bg: isDark ? colors.background.primary : colors.background.secondary,
    surface: colors.glass.card,
    surfaceMuted: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(15, 23, 42, 0.045)',
    border: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(15, 23, 42, 0.06)',
    divider: isDark ? 'rgba(255, 255, 255, 0.07)' : 'rgba(15, 23, 42, 0.06)',
    accent,
    accentSoft: colors.accent.alpha(isDark ? 0.14 : 0.1),
    accentStrong: colors.accent.alpha(isDark ? 0.24 : 0.16),
    pos: colors.accent.green,
    posBg: hexToRgba(colors.accent.green, isDark ? 0.14 : 0.11),
    neg: colors.accent.red,
    negBg: hexToRgba(colors.accent.red, isDark ? 0.14 : 0.1),
    warn: colors.accent.amber,
    warnBg: hexToRgba(colors.accent.amber, isDark ? 0.14 : 0.12),
    shadowColor: isDark ? '#000000' : '#0f172a',
    shadowOpacity: isDark ? 0.4 : 0.06,
  };
}

export function formatMonthSubtitle(date: Date = new Date(), compact = false): string {
  const monthYear = date.toLocaleDateString('en-IN', {
    month: 'long',
    year: 'numeric',
  });
  return compact ? monthYear : `${monthYear} · Offline Ledger`;
}

export function getContrastInk(hex: string): string {
  if (!hex || !hex.startsWith('#')) {
    return '#FFFFFF';
  }
  const clean = hex.slice(1);
  const full =
    clean.length === 3
      ? clean
          .split('')
          .map((c) => c + c)
          .join('')
      : clean;
  if (full.length !== 6) {
    return '#FFFFFF';
  }
  const r = parseInt(full.slice(0, 2), 16) / 255;
  const g = parseInt(full.slice(2, 4), 16) / 255;
  const b = parseInt(full.slice(4, 6), 16) / 255;
  const toLinear = (v: number) =>
    v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
  const lum = 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b);
  return lum > 0.36 ? '#0A0D12' : '#FFFFFF';
}

export function formatRelativeBackup(iso?: string): string {
  if (!iso) return 'On device';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return 'On device';
  const diffMs = Date.now() - date.getTime();
  const diffMins = Math.floor(diffMs / 60000);
  if (diffMins < 1) return 'Synced just now';
  if (diffMins < 60) return `Synced ${diffMins}m ago`;
  const diffHours = Math.floor(diffMins / 60);
  if (diffHours < 24) return `Synced ${diffHours}h ago`;
  return `Last sync ${date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}`;
}
