export const FLOATING_NAV_METRICS = {
  height: 64,
  borderRadius: 32,
  horizontalPadding: 6,
  capsuleHeight: 50,
  capsuleHorizontalInset: 3,
  capsuleBorderWidth: 1,
  indicatorWidth: 22,
  indicatorHeight: 3,
  slideSpring: {
    damping: 22,
    stiffness: 260,
    mass: 0.72,
    overshootClamping: false,
  },
  iconSpring: {
    damping: 18,
    stiffness: 280,
    mass: 0.6,
  },
  fadeDuration: 150,
} as const;
