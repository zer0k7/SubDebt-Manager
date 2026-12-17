import { matchBank } from '../components/banks/bankRegistry';
import { WALLET_CARD_THEMES } from './wallet';

export type WalletCardPattern =
  | 'split_band'
  | 'orbital_arc'
  | 'diagonal_sheen'
  | 'metallic_brush'
  | 'satin_glow';

export type EmvChipFinish = 'gold' | 'silver' | 'platinum';

export interface ResolvedCardDesign {
  gradient: [string, string, string];
  pattern: WalletCardPattern;
  textColor: string;
  secondaryTextColor: string;
  mutedTextColor: string;
  accentColor: string;
  bandGradient?: [string, string];
  bandTextColor?: string;
  chipFinish: EmvChipFinish;
  borderColor: string;
  isLightSurface: boolean;
}

const BANK_CARD_SPECS: Record<string, ResolvedCardDesign> = {
  kotak: {
    gradient: ['#FFFFFF', '#F8FAFC', '#E2E8F0'],
    pattern: 'split_band',
    textColor: '#0F172A',
    secondaryTextColor: '#334155',
    mutedTextColor: '#64748B',
    accentColor: '#ED1C24',
    bandGradient: ['#6F081D', '#D91424'],
    bandTextColor: '#FFFFFF',
    chipFinish: 'silver',
    borderColor: 'rgba(15, 23, 42, 0.14)',
    isLightSurface: true,
  },
  sbi: {
    gradient: ['#141D2E', '#0D1524', '#070B14'],
    pattern: 'orbital_arc',
    textColor: '#FFFFFF',
    secondaryTextColor: '#E2E8F0',
    mutedTextColor: 'rgba(226, 232, 240, 0.62)',
    accentColor: '#00A3E0',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 255, 255, 0.14)',
    isLightSurface: false,
  },
  hdfc: {
    gradient: ['#0A254B', '#0D366E', '#05152C'],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#E2E8F0',
    mutedTextColor: 'rgba(226, 232, 240, 0.66)',
    accentColor: '#ED232A',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
  icici: {
    gradient: ['#3A1811', '#5D2315', '#1F0C08'],
    pattern: 'satin_glow',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FDE6D8',
    mutedTextColor: 'rgba(253, 230, 216, 0.66)',
    accentColor: '#F58220',
    chipFinish: 'gold',
    borderColor: 'rgba(245, 130, 32, 0.28)',
    isLightSurface: false,
  },
  axis: {
    gradient: ['#591229', '#861F41', '#310715'],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FCE7F3',
    mutedTextColor: 'rgba(252, 231, 243, 0.66)',
    accentColor: '#F472B6',
    chipFinish: 'platinum',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
  idfc: {
    gradient: ['#6A1021', '#9E1B32', '#3A0711'],
    pattern: 'metallic_brush',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FEE2E2',
    mutedTextColor: 'rgba(254, 226, 226, 0.65)',
    accentColor: '#F97316',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
  indusind: {
    gradient: ['#52101A', '#7A1A28', '#29060B'],
    pattern: 'orbital_arc',
    textColor: '#FFFFFF',
    secondaryTextColor: '#F8FAFC',
    mutedTextColor: 'rgba(248, 250, 252, 0.62)',
    accentColor: '#D97706',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 255, 255, 0.15)',
    isLightSurface: false,
  },
  pnb: {
    gradient: ['#610C1B', '#881327', '#35050D'],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FEF3C7',
    mutedTextColor: 'rgba(254, 243, 199, 0.66)',
    accentColor: '#F8B11B',
    chipFinish: 'gold',
    borderColor: 'rgba(248, 177, 27, 0.25)',
    isLightSurface: false,
  },
  bob: {
    gradient: ['#9A3412', '#C2410C', '#431407'],
    pattern: 'satin_glow',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FFEDD5',
    mutedTextColor: 'rgba(255, 237, 213, 0.68)',
    accentColor: '#FB923C',
    chipFinish: 'silver',
    borderColor: 'rgba(255, 255, 255, 0.18)',
    isLightSurface: false,
  },
  yes: {
    gradient: ['#0B387A', '#0F4C9E', '#061D42'],
    pattern: 'orbital_arc',
    textColor: '#FFFFFF',
    secondaryTextColor: '#E0F2FE',
    mutedTextColor: 'rgba(224, 242, 254, 0.64)',
    accentColor: '#ED1C24',
    chipFinish: 'silver',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
  federal: {
    gradient: ['#002D6B', '#004199', '#00183B'],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FEF9C3',
    mutedTextColor: 'rgba(226, 232, 240, 0.66)',
    accentColor: '#FFB81C',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 184, 28, 0.26)',
    isLightSurface: false,
  },
  jk_bank: {
    gradient: ['#083E6B', '#0B5A99', '#04213B'],
    pattern: 'orbital_arc',
    textColor: '#FFFFFF',
    secondaryTextColor: '#E0F2FE',
    mutedTextColor: 'rgba(224, 242, 254, 0.65)',
    accentColor: '#ED3823',
    chipFinish: 'silver',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
  canara: {
    gradient: ['#074C7D', '#0072BB', '#032B47'],
    pattern: 'satin_glow',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FEF08A',
    mutedTextColor: 'rgba(241, 245, 249, 0.66)',
    accentColor: '#FFCC00',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 204, 0, 0.25)',
    isLightSurface: false,
  },
  union: {
    gradient: ['#0A396E', '#0D509B', '#051E3B'],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#F1F5F9',
    mutedTextColor: 'rgba(241, 245, 249, 0.65)',
    accentColor: '#E31E24',
    chipFinish: 'silver',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
  slice: {
    gradient: ['#4C1D95', '#7C3AED', '#2E1065'],
    pattern: 'satin_glow',
    textColor: '#FFFFFF',
    secondaryTextColor: '#F3E8FF',
    mutedTextColor: 'rgba(243, 232, 255, 0.68)',
    accentColor: '#C084FC',
    chipFinish: 'platinum',
    borderColor: 'rgba(255, 255, 255, 0.18)',
    isLightSurface: false,
  },
  paytm: {
    gradient: ['#002970', '#004299', '#00153D'],
    pattern: 'orbital_arc',
    textColor: '#FFFFFF',
    secondaryTextColor: '#E0F2FE',
    mutedTextColor: 'rgba(224, 242, 254, 0.66)',
    accentColor: '#00BAF2',
    chipFinish: 'silver',
    borderColor: 'rgba(0, 186, 242, 0.28)',
    isLightSurface: false,
  },
  airtel: {
    gradient: ['#880808', '#C81414', '#420303'],
    pattern: 'satin_glow',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FEE2E2',
    mutedTextColor: 'rgba(254, 226, 226, 0.66)',
    accentColor: '#EF4444',
    chipFinish: 'silver',
    borderColor: 'rgba(255, 255, 255, 0.18)',
    isLightSurface: false,
  },
  ippb: {
    gradient: ['#5A1421', '#8C1D2D', '#2E0910'],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#FEE2E2',
    mutedTextColor: 'rgba(254, 226, 226, 0.66)',
    accentColor: '#F59E0B',
    chipFinish: 'gold',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  },
};

const SWATCH_DESIGNS: Record<string, ResolvedCardDesign> = {
  pearl: {
    gradient: ['#FFFFFF', '#F1F5F9', '#E2E8F0'],
    pattern: 'metallic_brush',
    textColor: '#0F172A',
    secondaryTextColor: '#334155',
    mutedTextColor: '#64748B',
    accentColor: '#0EA5E9',
    chipFinish: 'silver',
    borderColor: 'rgba(15, 23, 42, 0.14)',
    isLightSurface: true,
  },
};

export const resolveWalletCardDesign = (
  issuerName: string,
  cardThemeColor?: string,
  isPaymentCard: boolean = true
): ResolvedCardDesign => {
  const bankMatch = isPaymentCard ? matchBank(issuerName) : null;
  const normalizedTheme = (cardThemeColor || 'auto').toLowerCase();

  if (bankMatch && (normalizedTheme === 'auto' || normalizedTheme === 'obsidian')) {
    const spec = BANK_CARD_SPECS[bankMatch.id];
    if (spec) return spec;
  }

  if (SWATCH_DESIGNS[normalizedTheme]) {
    return SWATCH_DESIGNS[normalizedTheme];
  }

  if (normalizedTheme === 'auto' && bankMatch && BANK_CARD_SPECS[bankMatch.id]) {
    return BANK_CARD_SPECS[bankMatch.id];
  }

  const swatch =
    WALLET_CARD_THEMES.find(
      (t) => t.id === cardThemeColor || t.primary === cardThemeColor
    ) ||
    WALLET_CARD_THEMES.find((t) => t.id === 'obsidian') ||
    WALLET_CARD_THEMES[0];

  if (swatch.id === 'auto') {
    return {
      gradient: ['#1B2436', '#101726', '#070B14'],
      pattern: 'orbital_arc',
      textColor: '#FFFFFF',
      secondaryTextColor: '#E2E8F0',
      mutedTextColor: 'rgba(226, 232, 240, 0.62)',
      accentColor: '#38BDF8',
      chipFinish: 'gold',
      borderColor: 'rgba(255, 255, 255, 0.16)',
      isLightSurface: false,
    };
  }

  return {
    gradient: [swatch.primary, swatch.secondary, swatch.secondary],
    pattern: 'diagonal_sheen',
    textColor: '#FFFFFF',
    secondaryTextColor: '#F1F5F9',
    mutedTextColor: 'rgba(241, 245, 249, 0.66)',
    accentColor: swatch.primary,
    chipFinish: swatch.id === 'amber' ? 'gold' : 'platinum',
    borderColor: 'rgba(255, 255, 255, 0.16)',
    isLightSurface: false,
  };
};
