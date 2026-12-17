import React, { memo, useEffect, useRef } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { FLOATING_NAV_METRICS } from '../constants/navigation';

export interface NavSlotRect {
  x: number;
  width: number;
}

interface SlidingNavCapsuleProps {
  activeIndex: number;
  tabCount: number;
  trackWidth: number;
  activeSlotRect?: NavSlotRect;
  color: string;
  borderColor: string;
  accentColor: string;
}

export const SlidingNavCapsule = memo(function SlidingNavCapsule({
  activeIndex,
  tabCount,
  trackWidth,
  activeSlotRect,
  color,
  borderColor,
  accentColor,
}: SlidingNavCapsuleProps) {
  const reduceMotion = useReducedMotion();
  const safeIndex = Math.max(0, activeIndex);
  const fallbackSlotWidth = tabCount > 0 ? trackWidth / tabCount : 0;
  const slotX = activeSlotRect ? activeSlotRect.x : fallbackSlotWidth * safeIndex;
  const slotW = activeSlotRect ? activeSlotRect.width : fallbackSlotWidth;

  const targetWidth = Math.max(0, slotW - FLOATING_NAV_METRICS.capsuleHorizontalInset * 2);
  const targetX = slotX + FLOATING_NAV_METRICS.capsuleHorizontalInset;
  const visible = slotW > 0 && tabCount > 0 && activeIndex >= 0;

  const x = useSharedValue(targetX);
  const width = useSharedValue(targetWidth);
  const opacity = useSharedValue(visible ? 1 : 0);
  const pressPulse = useSharedValue(1);
  const previousWidth = useRef(trackWidth);
  const previousIndex = useRef(safeIndex);
  const appeared = useRef(false);

  useEffect(() => {
    if (!visible) {
      opacity.value = withTiming(0, { duration: FLOATING_NAV_METRICS.fadeDuration });
      return;
    }

    const widthChanged = previousWidth.current !== trackWidth;
    const indexChanged = previousIndex.current !== safeIndex;
    previousWidth.current = trackWidth;
    previousIndex.current = safeIndex;

    if (!appeared.current || widthChanged || reduceMotion) {
      x.value = targetX;
      width.value = targetWidth;
    } else {
      x.value = withSpring(targetX, FLOATING_NAV_METRICS.slideSpring);
      width.value = withSpring(targetWidth, FLOATING_NAV_METRICS.slideSpring);
      if (indexChanged) {
        pressPulse.value = withSequence(
          withTiming(0.93, { duration: 75 }),
          withSpring(1, FLOATING_NAV_METRICS.iconSpring)
        );
      }
    }

    appeared.current = true;
    opacity.value = withTiming(1, { duration: FLOATING_NAV_METRICS.fadeDuration });
  }, [opacity, pressPulse, reduceMotion, safeIndex, targetWidth, targetX, trackWidth, visible, width, x]);

  const animatedStyle = useAnimatedStyle(() => ({
    opacity: opacity.value,
    width: width.value,
    transform: [{ translateX: x.value }, { scaleY: pressPulse.value }],
  }));

  return (
    <Animated.View
      pointerEvents="none"
      style={[
        styles.capsule,
        { backgroundColor: color, borderColor },
        animatedStyle,
      ]}
    >
      <View style={[styles.topAccentBar, { backgroundColor: accentColor }]} />
    </Animated.View>
  );
});

const styles = StyleSheet.create({
  capsule: {
    position: 'absolute',
    left: 0,
    top: (FLOATING_NAV_METRICS.height - FLOATING_NAV_METRICS.capsuleHeight) / 2,
    height: FLOATING_NAV_METRICS.capsuleHeight,
    borderRadius: 20,
    borderWidth: FLOATING_NAV_METRICS.capsuleBorderWidth,
    alignItems: 'center',
  },
  topAccentBar: {
    width: FLOATING_NAV_METRICS.indicatorWidth,
    height: FLOATING_NAV_METRICS.indicatorHeight,
    borderBottomLeftRadius: 3,
    borderBottomRightRadius: 3,
    marginTop: -1,
  },
});
