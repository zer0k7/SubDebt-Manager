export const ONBOARDING_SLIDES = [
  {
    id: 'overview',
    tag: 'Overview',
    title: 'Your money at\u00a0a\u00a0glance',
    description: 'See what you have, what you owe and how much you’ve spent this month.',
  },
  {
    id: 'calendar',
    tag: 'Subscriptions',
    title: 'Know what’s due next',
    description: 'Get a reminder before a plan renews, a free trial ends or a recharge runs out.',
  },
  {
    id: 'ledger',
    tag: 'People',
    title: 'Keep track of who owes what',
    description: 'Record money you lend or borrow. Each payment updates the balance for that person.',
  },
  {
    id: 'lock',
    tag: 'Privacy',
    title: 'Keep your records private',
    description: 'Your records stay on this device unless you share or back them up. Set a PIN or use biometrics in Settings.',
  },
] as const;

export type OnboardingSlide = (typeof ONBOARDING_SLIDES)[number];

export const ONBOARDING_LAYOUT = {
  shortHeight: 680,
  wideWidth: 620,
  transitionMs: 360,
  maxWidth: 440,
  wideMaxWidth: 760,
} as const;
