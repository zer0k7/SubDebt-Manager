export const FLOATING_NAV_METRICS = {
  height: 64,
  borderRadius: 32,
  horizontalPadding: 4,
  capsuleHeight: 52,
  capsuleHorizontalInset: 2,
  capsuleBorderWidth: 1,
  slideSpring: {
    damping: 26,
    stiffness: 300,
    mass: 0.4,
    overshootClamping: true,
  },
  fadeDuration: 140,
} as const;
