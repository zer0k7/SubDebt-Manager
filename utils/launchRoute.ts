import { STORAGE_KEYS } from '../storage/keys';

const tabRoutes = {
  home: '/(tabs)/home',
  accounts: '/(tabs)/accounts',
  subscriptions: '/(tabs)/subscriptions',
  owed: '/(tabs)/owed',
  spending: '/(tabs)/spending',
} as const;

export async function resolveLaunchRoute(store: { getString: (key: string) => Promise<string | null> }) {
  try {
    const [seen, tab] = await Promise.all([
      store.getString(STORAGE_KEYS.HAS_SEEN_ONBOARDING),
      store.getString(STORAGE_KEYS.DEFAULT_LAUNCH_TAB),
    ]);
    if (seen !== 'true') return '/onboarding' as const;
    if (tab && Object.prototype.hasOwnProperty.call(tabRoutes, tab)) {
      return tabRoutes[tab as keyof typeof tabRoutes];
    }
  } catch {}
  return tabRoutes.home;
}
