import { EdgeInsets } from 'react-native-safe-area-context';
import { HOME_LAYOUT_BREAKPOINTS } from '../constants/home';
import { getFloatingNavBottom, FLOATING_NAV_METRICS } from '../constants/navigation';

export type HomeLayoutMode =
  | 'compact-phone'
  | 'phone'
  | 'phone-landscape'
  | 'tablet-portrait'
  | 'tablet-landscape';

export interface HomeLayoutMetrics {
  mode: HomeLayoutMode;
  isCompactPhone: boolean;
  isLandscape: boolean;
  isTablet: boolean;
  isTabletPortrait: boolean;
  isTabletLandscape: boolean;
  isPhoneLandscape: boolean;
  horizontalPadding: number;
  leftSafePadding: number;
  rightSafePadding: number;
  bottomScrollPadding: number;
  sectionGap: number;
  gridGap: number;
  maxContentWidth?: number;
  effectiveWidth: number;
  toolsColumns: number;
  toolCardWidth: number;
  quickActionHorizontal: boolean;
  heroAmountSize: number;
}

export function getHomeLayout(
  windowWidth: number,
  windowHeight: number,
  insets: EdgeInsets
): HomeLayoutMetrics {
  const isLandscape = windowWidth > windowHeight;
  const isCompactPhone = !isLandscape && windowWidth <= HOME_LAYOUT_BREAKPOINTS.compactPhoneMax;
  const isTabletLandscape =
    isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletLandscapeMin;
  const isTabletPortrait =
    !isLandscape && windowWidth >= HOME_LAYOUT_BREAKPOINTS.tabletPortraitMin;
  const isPhoneLandscape =
    isLandscape &&
    windowWidth >= HOME_LAYOUT_BREAKPOINTS.phoneLandscapeMin &&
    windowWidth < HOME_LAYOUT_BREAKPOINTS.tabletLandscapeMin;
  const isTablet = isTabletPortrait || isTabletLandscape;

  let mode: HomeLayoutMode = 'phone';
  if (isTabletLandscape) mode = 'tablet-landscape';
  else if (isTabletPortrait) mode = 'tablet-portrait';
  else if (isPhoneLandscape) mode = 'phone-landscape';
  else if (isCompactPhone) mode = 'compact-phone';

  const horizontalPadding = isTabletLandscape
    ? 28
    : isTabletPortrait
    ? 24
    : isPhoneLandscape
    ? 20
    : isCompactPhone
    ? 14
    : 16;

  const leftSafePadding = Math.max(horizontalPadding, insets.left + 12);
  const rightSafePadding = Math.max(horizontalPadding, insets.right + 12);

  const maxContentWidth = isTabletLandscape
    ? HOME_LAYOUT_BREAKPOINTS.tabletWideMax
    : isTabletPortrait
    ? HOME_LAYOUT_BREAKPOINTS.tabletPortraitMax
    : isPhoneLandscape
    ? HOME_LAYOUT_BREAKPOINTS.phoneLandscapeMax
    : undefined;

  const rawInnerWidth = Math.max(260, windowWidth - leftSafePadding - rightSafePadding);
  const effectiveWidth = maxContentWidth ? Math.min(rawInnerWidth, maxContentWidth) : rawInnerWidth;

  const sectionGap = isTabletLandscape ? 18 : isTabletPortrait ? 16 : isCompactPhone ? 12 : 14;
  const gridGap = isCompactPhone ? 8 : isTablet ? 12 : 10;

  const toolsContainerWidth = isTabletLandscape
    ? (effectiveWidth - sectionGap) * (7 / 12)
    : effectiveWidth;

  const toolsColumns = toolsContainerWidth >= 520 ? 3 : 2;
  const toolCardWidth = Math.floor(
    (toolsContainerWidth - gridGap * (toolsColumns - 1)) / toolsColumns
  );

  const bottomScrollPadding =
    getFloatingNavBottom(insets.bottom) + FLOATING_NAV_METRICS.height + 34;

  const heroAmountSize = isTabletLandscape
    ? 42
    : isTabletPortrait
    ? 40
    : isPhoneLandscape
    ? 34
    : isCompactPhone
    ? 30
    : 36;

  const quickActionHorizontal = isTabletPortrait || isPhoneLandscape;

  return {
    mode,
    isCompactPhone,
    isLandscape,
    isTablet,
    isTabletPortrait,
    isTabletLandscape,
    isPhoneLandscape,
    horizontalPadding,
    leftSafePadding,
    rightSafePadding,
    bottomScrollPadding,
    sectionGap,
    gridGap,
    maxContentWidth,
    effectiveWidth,
    toolsColumns,
    toolCardWidth,
    quickActionHorizontal,
    heroAmountSize,
  };
}
