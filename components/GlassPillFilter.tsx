import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { LayoutChangeEvent, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import * as Haptics from 'expo-haptics';
import { MOTION_DURATIONS, MOTION_SPRINGS } from '../constants/motion';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';
import { getHomePalette } from '../utils/homeFormat';

interface FilterOption {
  key: string;
  label: string;
}

interface GlassPillFilterProps {
  options: FilterOption[];
  selected: string;
  onSelect: (key: string) => void;
  fullWidth?: boolean;
  horizontalPadding?: number;
}

interface SlotRect {
  x: number;
  width: number;
}

export const GlassPillFilter: React.FC<GlassPillFilterProps> = ({
  options,
  selected,
  onSelect,
  fullWidth = true,
  horizontalPadding = 0,
}) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const { reduceMotion } = useMotionConfig();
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

  const thumbBg = isDark ? 'rgba(255, 255, 255, 0.14)' : palette.surface;

  return (
    <View style={{ paddingHorizontal: horizontalPadding }}>
      <View
        style={[
          styles.track,
          fullWidth ? styles.trackFull : styles.trackCompact,
          { backgroundColor: palette.surfaceMuted },
        ]}
        accessibilityRole="tablist"
      >
        <Animated.View
          pointerEvents="none"
          style={[
            styles.activeCapsule,
            {
              backgroundColor: thumbBg,
              shadowColor: palette.shadowColor,
              shadowOpacity: isDark ? 0 : 0.08,
            },
            capsuleStyle,
          ]}
        />
        {options.map((option) => {
          const isActive = option.key === selected;
          return (
            <TouchableOpacity
              key={option.key}
              style={[styles.pill, fullWidth && styles.pillFlex]}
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
              <Text
                style={[
                  styles.text,
                  {
                    color: isActive ? colors.text.primary : colors.text.muted,
                    fontWeight: isActive ? '700' : '600',
                  },
                ]}
                numberOfLines={1}
              >
                {option.label}
              </Text>
            </TouchableOpacity>
          );
        })}
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  track: {
    flexDirection: 'row',
    alignItems: 'center',
    position: 'relative',
    padding: 3,
    height: 38,
    borderRadius: 12,
  },
  trackFull: {
    width: '100%',
  },
  trackCompact: {
    alignSelf: 'flex-start',
  },
  activeCapsule: {
    position: 'absolute',
    left: 0,
    top: 3,
    bottom: 3,
    borderRadius: 9,
    shadowOffset: { width: 0, height: 1 },
    shadowRadius: 3,
    elevation: 1,
  },
  pill: {
    height: '100%',
    paddingHorizontal: 14,
    borderRadius: 9,
    alignItems: 'center',
    justifyContent: 'center',
    zIndex: 1,
  },
  pillFlex: {
    flex: 1,
    minWidth: 0,
    paddingHorizontal: 8,
  },
  text: {
    fontSize: 12.5,
  },
});
