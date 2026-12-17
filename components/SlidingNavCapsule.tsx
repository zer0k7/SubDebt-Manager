import React, { memo, useEffect, useRef } from 'react';
import { StyleSheet } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { FLOATING_NAV_METRICS } from '../constants/navigation';

interface SlidingNavCapsuleProps {
  activeIndex: number;
  tabCount: number;
  trackWidth: number;
  color: string;
  borderColor: string;
}

export const SlidingNavCapsule = memo(function SlidingNavCapsule({
  activeIndex,
  tabCount,
  trackWidth,
  color,
  borderColor,
}: SlidingNavCapsuleProps) {
  const reduceMotion = useReducedMotion();
  const slotWidth = tabCount > 0 ? trackWidth / tabCount : 0;
  const targetWidth = Math.max(0, slotWidth - FLOATING_NAV_METRICS.capsuleHorizontalInset * 2);
  const targetX = slotWidth * activeIndex + FLOATING_NAV_METRICS.capsuleHorizontalInset;
  const visible = trackWidth > 0 && tabCount > 0;

  const x = useSharedValue(targetX);
  const width = useSharedValue(targetWidth);
  const opacity = useSharedValue(visible ? 1 : 0);
  const previousWidth = useRef(trackWidth);
  const appeared = useRef(false);

  useEffect(() => {
    if (!visible) {
      opacity.value = withTiming(0, { duration: FLOATING_NAV_METRICS.fadeDuration });
      return;
    }

    const widthChanged = previousWidth.current !== trackWidth;
    previousWidth.current = trackWidth;

    if (!appeared.current || widthChanged || reduceMotion) {
      x.value = targetX;
      width.value = targetWidth;
    } else {
      x.value = withSpring(targetX, FLOATING_NAV_METRICS.slideSpring);
      width.value = withSpring(targetWidth, FLOATING_NAV_METRICS.slideSpring);
    }

    appeared.current = true;
    opacity.value = withTiming(1, { duration: FLOATING_NAV_METRICS.fadeDuration });
  }, [opacity, reduceMotion, targetWidth, targetX, trackWidth, visible, width, x]);

  const animatedStyle = useAnimatedStyle(() => ({
    opacity: opacity.value,
    width: width.value,
    transform: [{ translateX: x.value }],
  }));

  return (
    <Animated.View
      pointerEvents="none"
      style={[
        styles.capsule,
        { backgroundColor: color, borderColor },
        animatedStyle,
      ]}
    />
  );
});

const styles = StyleSheet.create({
  capsule: {
    position: 'absolute',
    left: 0,
    top: (FLOATING_NAV_METRICS.height - FLOATING_NAV_METRICS.capsuleHeight) / 2,
    height: FLOATING_NAV_METRICS.capsuleHeight,
    borderRadius: FLOATING_NAV_METRICS.capsuleHeight / 2,
    borderWidth: FLOATING_NAV_METRICS.capsuleBorderWidth,
  },
});
