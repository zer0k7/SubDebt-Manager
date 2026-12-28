import { useEffect, useState } from 'react';
import { AccessibilityInfo } from 'react-native';
import { useReducedMotion } from 'react-native-reanimated';
import { MOTION_DURATIONS, MOTION_TOKENS } from '../constants/motion';

export function useMotionConfig() {
  const reanimatedReduced = useReducedMotion();
  const [a11yReduced, setA11yReduced] = useState<boolean>(false);

  useEffect(() => {
    let mounted = true;
    AccessibilityInfo.isReduceMotionEnabled()
      .then((enabled) => {
        if (mounted) {
          setA11yReduced(Boolean(enabled));
        }
      })
      .catch(() => {});

    const subscription = AccessibilityInfo.addEventListener('reduceMotionChanged', (enabled) => {
      if (mounted) {
        setA11yReduced(Boolean(enabled));
      }
    });

    return () => {
      mounted = false;
      subscription?.remove();
    };
  }, []);

  const reduceMotion = Boolean(reanimatedReduced || a11yReduced);

  return {
    reduceMotion,
    tokens: MOTION_TOKENS,
    fadeInDuration: reduceMotion ? MOTION_DURATIONS.reducedFade : MOTION_DURATIONS.fadeIn,
    fadeOutDuration: reduceMotion ? MOTION_DURATIONS.reducedFade : MOTION_DURATIONS.fadeOut,
  };
}
