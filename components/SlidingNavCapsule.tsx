import React, { memo, useEffect, useRef } from 'react';
import { StyleSheet } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { FLOATING_NAV_METRICS } from '../constants/navigation';
import { useMotionConfig } from '../hooks/useMotionConfig';

export interface NavSlotRect {
  x: number;
  width: number;
}

interface SlidingNavCapsuleProps {
  activeIndex: number;
  tabCount: number;
  pillWidth: number;
  activeSlotRect?: NavSlotRect;
  color: string;
  isMini: boolean;
}

export const SlidingNavCapsule = memo(function SlidingNavCapsule({
  activeIndex,
  tabCount,
  pillWidth,
  activeSlotRect,
  color,
  isMini,
}: SlidingNavCapsuleProps) {
  const { reduceMotion } = useMotionConfig();
  const safeIndex = Math.max(0, activeIndex);
  const innerWidth = Math.max(0, pillWidth - FLOATING_NAV_METRICS.horizontalPadding * 2);
  const fallbackSlotWidth = tabCount > 0 ? innerWidth / tabCount : 0;
  const slotX = activeSlotRect ? activeSlotRect.x : fallbackSlotWidth * safeIndex;
  const slotW = activeSlotRect ? activeSlotRect.width : fallbackSlotWidth;

  const targetWidth = isMini
    ? innerWidth
    : Math.max(0, slotW - FLOATING_NAV_METRICS.capsuleHorizontalInset * 2);
  const targetX = isMini
    ? FLOATING_NAV_METRICS.horizontalPadding
    : FLOATING_NAV_METRICS.horizontalPadding + slotX + FLOATING_NAV_METRICS.capsuleHorizontalInset;
  const visible = targetWidth > 0 && tabCount > 0 && activeIndex >= 0;

  const x = useSharedValue(targetX);
  const width = useSharedValue(targetWidth);
  const opacity = useSharedValue(visible ? 1 : 0);
  const pulse = useSharedValue(1);
  const previousWidth = useRef(pillWidth);
  const previousIndex = useRef(safeIndex);
  const appeared = useRef(false);

  useEffect(() => {
    if (!visible) {
      opacity.value = withTiming(0, { duration: FLOATING_NAV_METRICS.fadeDuration });
      return;
    }

    const widthChanged = Math.abs(previousWidth.current - pillWidth) > 0.5;
    const indexChanged = previousIndex.current !== safeIndex;
    previousWidth.current = pillWidth;
    previousIndex.current = safeIndex;

    if (!appeared.current || reduceMotion) {
      x.value = targetX;
      width.value = targetWidth;
    } else {
      const springConfig = widthChanged
        ? FLOATING_NAV_METRICS.dockSpring
        : FLOATING_NAV_METRICS.slideSpring;
      x.value = withSpring(targetX, springConfig);
      width.value = withSpring(targetWidth, springConfig);
      if (indexChanged && !isMini) {
        pulse.value = withSequence(
          withTiming(0.92, { duration: 70 }),
          withSpring(1, FLOATING_NAV_METRICS.iconSpring)
        );
      }
    }

    appeared.current = true;
    opacity.value = withTiming(1, { duration: FLOATING_NAV_METRICS.fadeDuration });
  }, [isMini, opacity, pillWidth, pulse, reduceMotion, safeIndex, targetWidth, targetX, visible, width, x]);

  const animatedStyle = useAnimatedStyle(() => ({
    opacity: opacity.value,
    width: width.value,
    transform: [{ translateX: x.value }, { scaleX: pulse.value }],
  }));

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
    top: (FLOATING_NAV_METRICS.height - FLOATING_NAV_METRICS.capsuleHeight) / 2,
    height: FLOATING_NAV_METRICS.capsuleHeight,
    borderRadius: FLOATING_NAV_METRICS.capsuleHeight / 2,
  },
});
