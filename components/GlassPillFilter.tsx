import React, { useCallback, useEffect, useRef, useState } from 'react';
import { LayoutChangeEvent, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import * as Haptics from 'expo-haptics';
import { MOTION_DURATIONS, MOTION_SPRINGS } from '../constants/motion';
import { borderRadius, spacing, typography } from '../constants/typography';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

interface FilterOption {
  key: string;
  label: string;
}

interface GlassPillFilterProps {
  options: FilterOption[];
  selected: string;
  onSelect: (key: string) => void;
}

interface SlotRect {
  x: number;
  width: number;
}

export const GlassPillFilter: React.FC<GlassPillFilterProps> = ({
  options,
  selected,
  onSelect,
}) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const styles = getStyles(colors, isDark);
  const [slotRects, setSlotRects] = useState<Record<string, SlotRect>>({});
  const appeared = useRef(false);

  const indicatorX = useSharedValue(0);
  const indicatorW = useSharedValue(0);
  const indicatorOpacity = useSharedValue(0);

  const activeRect = slotRects[selected];

  useEffect(() => {
    if (!activeRect) {
      indicatorOpacity.value = withTiming(0, { duration: MOTION_DURATIONS.reducedFade });
      return;
    }

    if (!appeared.current || reduceMotion) {
      indicatorX.value = activeRect.x;
      indicatorW.value = activeRect.width;
      appeared.current = true;
    } else {
      indicatorX.value = withSpring(activeRect.x, MOTION_SPRINGS.pill);
      indicatorW.value = withSpring(activeRect.width, MOTION_SPRINGS.pill);
    }

    indicatorOpacity.value = withTiming(1, { duration: MOTION_DURATIONS.focus });
  }, [activeRect, indicatorOpacity, indicatorW, indicatorX, reduceMotion]);

  const handleLayout = useCallback((key: string, event: LayoutChangeEvent) => {
    const { x, width } = event.nativeEvent.layout;
    setSlotRects((prev) => {
      const existing = prev[key];
      if (existing && Math.abs(existing.x - x) < 0.5 && Math.abs(existing.width - width) < 0.5) {
        return prev;
      }
      return { ...prev, [key]: { x, width } };
    });
  }, []);

  const capsuleStyle = useAnimatedStyle(() => ({
    opacity: indicatorOpacity.value,
    width: indicatorW.value,
    transform: [{ translateX: indicatorX.value }],
  }));

  return (
    <View style={styles.trackWrap}>
      <View style={styles.track} accessibilityRole="tablist">
        <Animated.View pointerEvents="none" style={[styles.activeCapsule, capsuleStyle]} />
        {options.map((option) => {
          const isActive = option.key === selected;
          return (
            <TouchableOpacity
              key={option.key}
              style={styles.pill}
              onLayout={(event) => handleLayout(option.key, event)}
              onPress={() => {
                if (!isActive) {
                  Haptics.selectionAsync();
                  onSelect(option.key);
                }
              }}
              activeOpacity={0.78}
              accessibilityRole="tab"
              accessibilityState={{ selected: isActive }}
              accessibilityLabel={option.label}
            >
              <Text style={[styles.text, isActive && styles.textActive]} numberOfLines={1}>
                {option.label}
              </Text>
            </TouchableOpacity>
          );
        })}
      </View>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    trackWrap: {
      paddingHorizontal: spacing.base,
    },
    track: {
      flexDirection: 'row',
      alignItems: 'center',
      position: 'relative',
      padding: 3,
      borderRadius: borderRadius.full,
      backgroundColor: isDark ? colors.glass.card : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignSelf: 'flex-start',
    },
    activeCapsule: {
      position: 'absolute',
      left: 0,
      top: 3,
      bottom: 3,
      borderRadius: borderRadius.full,
      backgroundColor: colors.accent.alpha(isDark ? 0.22 : 0.14),
      borderWidth: 1,
      borderColor: colors.accent.alpha(isDark ? 0.5 : 0.36),
    },
    pill: {
      paddingHorizontal: spacing.md,
      paddingVertical: spacing.sm,
      borderRadius: borderRadius.full,
      zIndex: 1,
    },
    text: {
      color: colors.text.secondary,
      fontSize: typography.sizes.sm,
      fontWeight: '600',
    },
    textActive: {
      color: colors.accent.blue,
      fontWeight: '700',
    },
  });
