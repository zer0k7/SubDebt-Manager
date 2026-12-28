export const MOTION_SPRINGS = {
  press: {
    damping: 22,
    stiffness: 320,
    mass: 0.6,
    overshootClamping: true,
  },
  sheet: {
    damping: 26,
    stiffness: 280,
    mass: 0.78,
    overshootClamping: true,
  },
  sheetSnapBack: {
    damping: 24,
    stiffness: 300,
    mass: 0.7,
    overshootClamping: true,
  },
  dialog: {
    damping: 24,
    stiffness: 300,
    mass: 0.72,
    overshootClamping: true,
  },
  menuItem: {
    damping: 18,
    stiffness: 250,
    mass: 0.65,
    overshootClamping: false,
  },
  fab: {
    damping: 20,
    stiffness: 260,
    mass: 0.68,
    overshootClamping: false,
  },
  pill: {
    damping: 24,
    stiffness: 300,
    mass: 0.68,
    overshootClamping: true,
  },
  scrubber: {
    damping: 26,
    stiffness: 340,
    mass: 0.55,
    overshootClamping: true,
  },
} as const;

export const MOTION_DURATIONS = {
  pressIn: 80,
  focus: 150,
  fadeIn: 180,
  fadeOut: 140,
  sheetClose: 180,
  menuClose: 130,
  menuStagger: 28,
  scrubIn: 110,
  scrubOut: 160,
  reducedFade: 90,
} as const;

export const MOTION_DISTANCES = {
  sheetDismissThreshold: 92,
  sheetDismissVelocity: 650,
  sheetHiddenOffset: 420,
  sheetUpwardResistance: 0.16,
  menuTranslateY: 22,
  dialogInitialScale: 0.94,
  buttonPressScale: 0.96,
  fabPressScale: 0.88,
  menuItemInitialScale: 0.5,
  swipeEditOffsetLong: 120,
  swipeActionOffsetShort: 64,
} as const;

export const MOTION_TOKENS = {
  springs: MOTION_SPRINGS,
  durations: MOTION_DURATIONS,
  distances: MOTION_DISTANCES,
} as const;
