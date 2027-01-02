import React, { memo, useEffect } from 'react';
import { StyleSheet } from 'react-native';
import Animated, {
  SharedValue,
  useAnimatedStyle,
  useSharedValue,
  withSpring,
} from 'react-native-reanimated';
import { FLOATING_NAV_METRICS } from '../constants/navigation';
import { useMotionConfig } from '../hooks/useMotionConfig';

interface SlidingNavCapsuleProps {
  activeIndex: number;
  tabCount: number;
  animatedPillWidth: SharedValue<number>;
  color: string;
  isMini: boolean;
}

const INSET_TOTAL = (FLOATING_NAV_METRICS.innerPadding + FLOATING_NAV_METRICS.borderWidth) * 2;
const CAPSULE_HEIGHT = FLOATING_NAV_METRICS.height - INSET_TOTAL;
const CAPSULE_RADIUS = CAPSULE_HEIGHT / 2;

export const SlidingNavCapsule = memo(function SlidingNavCapsule({
  activeIndex,
  tabCount,
  animatedPillWidth,
  color,
  isMini,
}: SlidingNavCapsuleProps) {
  const { reduceMotion } = useMotionConfig();
  const safeIndex = Math.max(0, activeIndex);
  const animatedIndex = useSharedValue(safeIndex);

  useEffect(() => {
    if (isMini || reduceMotion) {
      animatedIndex.value = safeIndex;
      return;
    }
    animatedIndex.value = withSpring(safeIndex, FLOATING_NAV_METRICS.slideSpring);
  }, [animatedIndex, isMini, reduceMotion, safeIndex]);

  const animatedStyle = useAnimatedStyle(() => {
    const innerWidth = Math.max(0, animatedPillWidth.value - INSET_TOTAL);
    if (innerWidth <= 0 || tabCount <= 0) {
      return { opacity: 0, width: 0, transform: [{ translateX: 0 }] };
    }

    if (isMini) {
      return {
        opacity: 1,
        width: innerWidth,
        transform: [{ translateX: 0 }],
      };
    }

    const slotWidth = innerWidth / tabCount;
    return {
      opacity: 1,
      width: slotWidth,
      transform: [{ translateX: animatedIndex.value * slotWidth }],
    };
  }, [isMini, tabCount]);

  return (
    <Animated.View
      pointerEvents="none"
      style={[
        styles.capsule,
        { backgroundColor: color },
        animatedStyle,
      ]}
    />
  );
});

const styles = StyleSheet.create({
  capsule: {
    position: 'absolute',
    left: 0,
    top: 0,
    height: CAPSULE_HEIGHT,
    borderRadius: CAPSULE_RADIUS,
  },
});
