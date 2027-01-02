import { useEffect, useState } from 'react';
import { STORAGE_KEYS } from '../storage/keys';
import { storage } from '../storage/mmkv';
import { getCurrentVersion } from '../utils/updateChecker';

export function useReleaseHighlights(ready: boolean) {
  const version = getCurrentVersion();
  const [seen, setSeen] = useState<boolean>();

  useEffect(() => {
    if (!ready || seen !== undefined) return;
    let active = true;
    storage.getString(STORAGE_KEYS.WHATS_NEW_SEEN)
      .then(value => { if (active) setSeen(value === version); })
      .catch(() => { if (active) setSeen(true); });
    return () => { active = false; };
  }, [ready, seen, version]);

  const dismiss = () => {
    setSeen(true);
    storage.set(STORAGE_KEYS.WHATS_NEW_SEEN, version).catch(() => {});
  };

  return { visible: ready && seen === false, dismiss };
}
