export const FLOATING_NAV_METRICS = {
  height: 60,
  borderRadius: 30,
  borderWidth: 1,
  innerPadding: 5,
  fabSize: 60,
  fabOpenBorderRadius: 18,
  fabGap: 10,
  sideInset: 14,
  maxRowWidth: 520,
  compactWidthRatio: 0.8,
  compactMinWidth: 204,
  miniWidth: 60,
  bottomOffsetWithInsets: 10,
  bottomOffsetFallback: 18,
  speedDialGap: 14,
  speedDialStep: 56,
  compactThreshold: 40,
  miniThreshold: 220,
  downDeltaToCollapse: 10,
  upDeltaToExpand: 14,
  topResetOffset: 24,
  collapseDuration: 220,
  slideSpring: {
    damping: 24,
    stiffness: 280,
    mass: 0.72,
    overshootClamping: false,
  },
  iconSpring: {
    damping: 22,
    stiffness: 300,
    mass: 0.65,
  },
  fadeDuration: 150,
} as const;

export function getFloatingNavBottom(bottomInset: number): number {
  return bottomInset > 0
    ? bottomInset + FLOATING_NAV_METRICS.bottomOffsetWithInsets
    : FLOATING_NAV_METRICS.bottomOffsetFallback;
}

export function getFloatingNavSideInset(
  windowWidth: number,
  leftInset: number,
  rightInset: number
): number {
  const safeSide = Math.max(FLOATING_NAV_METRICS.sideInset, Math.max(leftInset, rightInset) + 8);
  const available = Math.max(0, windowWidth - safeSide * 2);
  if (available <= FLOATING_NAV_METRICS.maxRowWidth) {
    return safeSide;
  }
  return Math.floor((windowWidth - FLOATING_NAV_METRICS.maxRowWidth) / 2);
}
