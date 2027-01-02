export const FLOATING_NAV_METRICS = {
  height: 62,
  borderRadius: 31,
  horizontalPadding: 6,
  fabSize: 58,
  fabOpenBorderRadius: 18,
  fabGap: 10,
  sideInset: 14,
  maxRowWidth: 520,
  compactWidthRatio: 0.78,
  compactMinWidth: 224,
  miniWidth: 62,
  capsuleHeight: 48,
  capsuleHorizontalInset: 2,
  bottomOffsetWithInsets: 10,
  bottomOffsetFallback: 18,
  speedDialGap: 14,
  speedDialStep: 56,
  compactThreshold: 40,
  miniThreshold: 220,
  downDeltaToCollapse: 10,
  upDeltaToExpand: 14,
  topResetOffset: 24,
  dockSpring: {
    damping: 22,
    stiffness: 250,
    mass: 0.78,
    overshootClamping: false,
  },
  slideSpring: {
    damping: 24,
    stiffness: 270,
    mass: 0.7,
    overshootClamping: false,
  },
  iconSpring: {
    damping: 20,
    stiffness: 290,
    mass: 0.6,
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
