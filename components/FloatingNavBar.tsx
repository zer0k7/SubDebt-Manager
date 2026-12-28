import React, { memo, useCallback, useEffect, useMemo, useState } from 'react';
import {
  LayoutChangeEvent,
  Platform,
  StyleSheet,
  TouchableOpacity,
  View,
} from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { BottomTabBarProps } from '@react-navigation/bottom-tabs';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { MOTION_DISTANCES, MOTION_DURATIONS, MOTION_SPRINGS } from '../constants/motion';
import { FLOATING_NAV_METRICS } from '../constants/navigation';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';
import { NavSlotRect, SlidingNavCapsule } from './SlidingNavCapsule';

interface TabConfig {
  key: string;
  name: string;
  label: string;
  icon: string;
  activeIcon: string;
}

const tabs: TabConfig[] = [
  { key: 'home', name: 'home', label: 'Home', icon: 'home-outline', activeIcon: 'home' },
  { key: 'accounts', name: 'accounts', label: 'Banks', icon: 'business-outline', activeIcon: 'business' },
  { key: 'subscriptions', name: 'subscriptions', label: 'Subs', icon: 'card-outline', activeIcon: 'card' },
  { key: 'owed', name: 'owed', label: 'Owed', icon: 'swap-horizontal-outline', activeIcon: 'swap-horizontal' },
  { key: 'spending', name: 'spending', label: 'Spend', icon: 'receipt-outline', activeIcon: 'receipt' },
];

export interface CustomTabBarProps extends BottomTabBarProps {
  onAddPress?: () => void;
  isMenuOpen?: boolean;
}

interface NavTabButtonProps {
  tabConfig: TabConfig;
  isFocused: boolean;
  activeColor: string;
  inactiveColor: string;
  onPress: () => void;
  onSlotLayout: (event: LayoutChangeEvent) => void;
}

const NavTabButton = memo(function NavTabButton({
  tabConfig,
  isFocused,
  activeColor,
  inactiveColor,
  onPress,
  onSlotLayout,
}: NavTabButtonProps) {
  const { reduceMotion } = useMotionConfig();
  const focusProgress = useSharedValue(isFocused ? 1 : 0);
  const pressScale = useSharedValue(1);

  useEffect(() => {
    if (reduceMotion) {
      focusProgress.value = isFocused ? 1 : 0;
      return;
    }
    focusProgress.value = withSpring(isFocused ? 1 : 0, FLOATING_NAV_METRICS.iconSpring);
  }, [focusProgress, isFocused, reduceMotion]);

  const iconAnimatedStyle = useAnimatedStyle(() => ({
    transform: [
      { translateY: -1.5 * focusProgress.value },
      { scale: (1 + 0.12 * focusProgress.value) * pressScale.value },
    ],
  }));

  const labelAnimatedStyle = useAnimatedStyle(() => ({
    opacity: 0.72 + 0.28 * focusProgress.value,
    transform: [{ scale: (0.96 + 0.04 * focusProgress.value) * pressScale.value }],
  }));

  return (
    <TouchableOpacity
      style={tabStyles.tab}
      onLayout={onSlotLayout}
      onPress={onPress}
      onPressIn={() => {
        if (!reduceMotion) {
          pressScale.value = withTiming(0.92, { duration: MOTION_DURATIONS.pressIn });
        }
      }}
      onPressOut={() => {
        if (!reduceMotion) {
          pressScale.value = withSpring(1, FLOATING_NAV_METRICS.iconSpring);
        }
      }}
      activeOpacity={0.9}
      accessibilityRole="tab"
      accessibilityLabel={tabConfig.label}
      accessibilityState={{ selected: isFocused }}
    >
      <View style={tabStyles.tabContent}>
        <Animated.View style={iconAnimatedStyle}>
          <Ionicons
            name={(isFocused ? tabConfig.activeIcon : tabConfig.icon) as any}
            size={21}
            color={isFocused ? activeColor : inactiveColor}
          />
        </Animated.View>
        <Animated.Text
          style={[
            tabStyles.label,
            { color: isFocused ? activeColor : inactiveColor },
            isFocused && tabStyles.labelActive,
            labelAnimatedStyle,
          ]}
          numberOfLines={1}
        >
          {tabConfig.label}
        </Animated.Text>
      </View>
    </TouchableOpacity>
  );
});

export const FloatingNavBar: React.FC<CustomTabBarProps> = ({ state, navigation }) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(isDark);
  const insets = useSafeAreaInsets();
  const [trackWidth, setTrackWidth] = useState(0);
  const [slotRects, setSlotRects] = useState<Record<string, NavSlotRect>>({});

  const visibleRoutes = useMemo(
    () => state.routes.filter((route) => tabs.some((t) => t.name === route.name)),
    [state.routes]
  );

  const currentRouteName = state.routes[state.index]?.name;
  const effectiveRouteName =
    currentRouteName === 'debts' || currentRouteName === 'credits' ? 'owed' : currentRouteName;

  const activeVisibleIndex = useMemo(() => {
    const idx = visibleRoutes.findIndex((route) => route.name === effectiveRouteName);
    return idx >= 0 ? idx : 0;
  }, [effectiveRouteName, visibleRoutes]);

  const activeVisibleRoute = visibleRoutes[activeVisibleIndex];
  const activeSlotRect = activeVisibleRoute ? slotRects[activeVisibleRoute.name] : undefined;

  const handleTrackLayout = useCallback((event: LayoutChangeEvent) => {
    setTrackWidth(event.nativeEvent.layout.width);
  }, []);

  const handleTabSlotLayout = useCallback((routeName: string, event: LayoutChangeEvent) => {
    const { x, width } = event.nativeEvent.layout;
    setSlotRects((prev) => {
      const existing = prev[routeName];
      if (existing && Math.abs(existing.x - x) < 0.5 && Math.abs(existing.width - width) < 0.5) {
        return prev;
      }
      return { ...prev, [routeName]: { x, width } };
    });
  }, []);

  return (
    <View
      style={[styles.container, { bottom: insets.bottom > 0 ? insets.bottom + 10 : 24 }]}
      accessibilityRole="tablist"
    >
      <View style={styles.inner}>
        <View style={styles.track} onLayout={handleTrackLayout}>
          <SlidingNavCapsule
            activeIndex={activeVisibleIndex}
            tabCount={visibleRoutes.length}
            trackWidth={trackWidth}
            activeSlotRect={activeSlotRect}
            color={colors.accent.alpha(isDark ? 0.18 : 0.13)}
            borderColor={colors.accent.alpha(isDark ? 0.34 : 0.26)}
            accentColor={colors.accent.blue}
          />
          {visibleRoutes.map((route) => {
            const isFocused = route.name === effectiveRouteName;
            const tabConfig = tabs.find((t) => t.name === route.name);
            if (!tabConfig) return null;

            const onPress = () => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              const event = navigation.emit({
                type: 'tabPress',
                target: route.key,
                canPreventDefault: true,
              });
              if (!isFocused && !event.defaultPrevented) {
                navigation.navigate(route.name);
              }
            };

            return (
              <NavTabButton
                key={route.key}
                tabConfig={tabConfig}
                isFocused={isFocused}
                activeColor={colors.accent.blue}
                inactiveColor={colors.text.tertiary}
                onPress={onPress}
                onSlotLayout={(e) => handleTabSlotLayout(route.name, e)}
              />
            );
          })}
        </View>
      </View>
    </View>
  );
};

export const CenteredFAB: React.FC<{ onPress: () => void; isMenuOpen: boolean }> = ({
  onPress,
  isMenuOpen,
}) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const insets = useSafeAreaInsets();
  const rotation = useSharedValue(isMenuOpen ? 1 : 0);
  const scale = useSharedValue(1);

  useEffect(() => {
    const target = isMenuOpen ? 1 : 0;
    if (reduceMotion) {
      rotation.value = target;
      return;
    }
    rotation.value = withSpring(target, MOTION_SPRINGS.fab);
  }, [isMenuOpen, reduceMotion, rotation]);

  const fabAnimatedStyle = useAnimatedStyle(() => ({
    transform: [
      { rotate: `${rotation.value * 135}deg` },
      { scale: scale.value },
    ],
  }));

  const handlePress = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    onPress();
  };

  const navbarBottom = insets.bottom > 0 ? insets.bottom + 10 : 24;
  const fabBottom = navbarBottom + 74;
  const activeColor = isMenuOpen ? colors.accent.red : colors.accent.blue;

  return (
    <TouchableOpacity
      style={[styles.fabWrapper, { bottom: fabBottom }]}
      activeOpacity={0.9}
      onPress={handlePress}
      onPressIn={() => {
        if (!reduceMotion) {
          scale.value = withTiming(MOTION_DISTANCES.fabPressScale, {
            duration: MOTION_DURATIONS.pressIn,
          });
        }
      }}
      onPressOut={() => {
        if (!reduceMotion) {
          scale.value = withSpring(1, MOTION_SPRINGS.press);
        } else {
          scale.value = 1;
        }
      }}
      accessibilityRole="button"
      accessibilityLabel={isMenuOpen ? 'Close quick add menu' : 'Open quick add menu'}
      accessibilityState={{ expanded: isMenuOpen }}
    >
      <Animated.View
        style={[
          styles.fab,
          {
            backgroundColor: isDark ? '#08080c' : '#FFFFFF',
            shadowColor: activeColor,
            borderColor: activeColor,
          },
          fabAnimatedStyle,
        ]}
      >
        <Ionicons name="add" size={28} color={activeColor} />
      </Animated.View>
    </TouchableOpacity>
  );
};

const tabStyles = StyleSheet.create({
  tab: {
    flex: 1,
    height: '100%',
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 4,
    zIndex: 1,
  },
  tabContent: {
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
  },
  label: {
    fontSize: 10,
    fontWeight: '600',
    letterSpacing: 0.2,
  },
  labelActive: {
    fontWeight: '800',
  },
});

const getStyles = (isDark: boolean) =>
  StyleSheet.create({
    container: {
      position: 'absolute',
      left: 12,
      right: 12,
      height: FLOATING_NAV_METRICS.height,
      borderRadius: FLOATING_NAV_METRICS.borderRadius,
      backgroundColor: isDark ? 'rgba(10, 10, 14, 0.96)' : 'rgba(255, 255, 255, 0.98)',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.08)',
      elevation: 20,
      shadowColor: '#000',
      shadowOffset: { width: 0, height: 8 },
      shadowOpacity: isDark ? 0.5 : 0.12,
      shadowRadius: 16,
      ...Platform.select({ android: { elevation: 24 } }),
    },
    inner: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      paddingHorizontal: FLOATING_NAV_METRICS.horizontalPadding,
    },
    track: {
      flex: 1,
      height: '100%',
      flexDirection: 'row',
      alignItems: 'center',
      position: 'relative',
    },
  });

const styles = StyleSheet.create({
  fabWrapper: {
    position: 'absolute',
    right: 20,
    width: 54,
    height: 54,
    alignItems: 'center',
    zIndex: 100,
  },
  fab: {
    width: 54,
    height: 54,
    borderRadius: 27,
    alignItems: 'center',
    justifyContent: 'center',
    shadowOffset: { width: 0, height: 6 },
    shadowOpacity: 0.45,
    shadowRadius: 14,
    elevation: 12,
    borderWidth: 2.5,
  },
});
