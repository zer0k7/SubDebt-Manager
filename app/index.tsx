import { useEffect, useState } from 'react';
import { Redirect } from 'expo-router';
import { storage } from '../storage/mmkv';
import { resolveLaunchRoute } from '../utils/launchRoute';

export default function Index() {
  const [route, setRoute] = useState<Awaited<ReturnType<typeof resolveLaunchRoute>> | null>(null);

  useEffect(() => {
    resolveLaunchRoute(storage).then(setRoute);
  }, []);

  return route ? <Redirect href={route} /> : null;
}
