import { NativeModules, Platform } from 'react-native';

export interface DynamicColorPalette {
  primaryLight: string;
  secondaryLight: string;
  containerLight: string;
  primaryDark: string;
  secondaryDark: string;
  containerDark: string;
  bgLight: string;
  cardLight: string;
  surfaceMutedLight: string;
  bgDark: string;
  cardDark: string;
  surfaceMutedDark: string;
}

interface NativeMaterialDynamicColor {
  isSupported?: () => Promise<boolean>;
  getDynamicColors?: () => Promise<DynamicColorPalette | null>;
}

const nativeModule: NativeMaterialDynamicColor | undefined =
  Platform.OS === 'android'
    ? (NativeModules.MaterialDynamicColor as NativeMaterialDynamicColor | undefined)
    : undefined;

const HEX_REGEX = /^#[0-9A-Fa-f]{6}$/;

function isValidPalette(raw: unknown): raw is DynamicColorPalette {
  if (!raw || typeof raw !== 'object') {
    return false;
  }
  const candidate = raw as Record<string, unknown>;
  const keys: (keyof DynamicColorPalette)[] = [
    'primaryLight',
    'secondaryLight',
    'containerLight',
    'primaryDark',
    'secondaryDark',
    'containerDark',
    'bgLight',
    'cardLight',
    'surfaceMutedLight',
    'bgDark',
    'cardDark',
    'surfaceMutedDark',
  ];
  return keys.every((key) => typeof candidate[key] === 'string' && HEX_REGEX.test(candidate[key] as string));
}

export async function isDynamicColorSupported(): Promise<boolean> {
  if (Platform.OS !== 'android' || !nativeModule?.isSupported) {
    return false;
  }
  try {
    return Boolean(await nativeModule.isSupported());
  } catch {
    return false;
  }
}

export async function getSystemDynamicPalette(): Promise<DynamicColorPalette | null> {
  if (Platform.OS !== 'android' || !nativeModule?.getDynamicColors) {
    return null;
  }
  try {
    const result = await nativeModule.getDynamicColors();
    return isValidPalette(result) ? result : null;
  } catch {
    return null;
  }
}
