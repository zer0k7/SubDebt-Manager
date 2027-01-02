import React, { memo, useCallback, useEffect, useMemo, useState } from 'react';
import {
  LayoutChangeEvent,
  Platform,
  Pressable,
  StyleSheet,
  useWindowDimensions,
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
import {
  FLOATING_NAV_METRICS,
  getFloatingNavBottom,
  getFloatingNavSideInset,
} from '../constants/navigation';
import { useNavBarScroll } from '../context/NavBarScrollContext';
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

const TABS: TabConfig[] = [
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

function getContrastInk(hex: string): string {
  if (!hex || !hex.startsWith('#')) {
    return '#FFFFFF';
  }
  const clean = hex.slice(1);
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean;
  if (full.length !== 6) {
    return '#FFFFFF';
  }
  const r = parseInt(full.slice(0, 2), 16) / 255;
  const g = parseInt(full.slice(2, 4), 16) / 255;
  const b = parseInt(full.slice(4, 6), 16) / 255;
  const toLinear = (v: number) => (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
  const lum = 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b);
  return lum > 0.36 ? '#0A0D12' : '#FFFFFF';
}

interface NavTabButtonProps {
  tabConfig: TabConfig;
  isFocused: boolean;
  showLabel: boolean;
  isMini: boolean;
  activeColor: string;
  inactiveColor: string;
  onPress: () => void;
  onSlotLayout: (event: LayoutChangeEvent) => void;
}

const NavTabButton = memo(function NavTabButton({
  tabConfig,
  isFocused,
  showLabel,
  isMini,
  activeColor,
  inactiveColor,
  onPress,
  onSlotLayout,
}: NavTabButtonProps) {
  const { reduceMotion } = useMotionConfig();
  const focusProgress = useSharedValue(isFocused ? 1 : 0);
  const labelProgress = useSharedValue(showLabel ? 1 : 0);
  const pressScale = useSharedValue(1);

  useEffect(() => {
    if (reduceMotion) {
      focusProgress.value = isFocused ? 1 : 0;
      return;
    }
    focusProgress.value = withSpring(isFocused ? 1 : 0, FLOATING_NAV_METRICS.iconSpring);
  }, [focusProgress, isFocused, reduceMotion]);

  useEffect(() => {
    if (reduceMotion) {
      labelProgress.value = showLabel ? 1 : 0;
      return;
    }
    labelProgress.value = withTiming(showLabel ? 1 : 0, {
      duration: FLOATING_NAV_METRICS.fadeDuration,
    });
  }, [labelProgress, reduceMotion, showLabel]);

  const iconAnimatedStyle = useAnimatedStyle(() => ({
    transform: [
      { translateY: -1 * focusProgress.value * labelProgress.value },
      { scale: (1 + 0.08 * focusProgress.value) * pressScale.value },
    ],
  }));

  const labelAnimatedStyle = useAnimatedStyle(() => ({
    opacity: labelProgress.value,
    maxHeight: 14 * labelProgress.value,
    marginTop: 2 * labelProgress.value,
    transform: [{ scale: 0.86 + 0.14 * labelProgress.value }],
  }));

  const visible = !isMini || isFocused;
  if (!visible) {
    return null;
  }

  const iconColor = isFocused ? activeColor : inactiveColor;

  return (
    <Pressable
      style={styles.tab}
      onLayout={onSlotLayout}
      onPress={onPress}
      onPressIn={() => {
        if (!reduceMotion) {
          pressScale.value = withTiming(0.9, { duration: MOTION_DURATIONS.pressIn });
        }
      }}
      onPressOut={() => {
        if (!reduceMotion) {
          pressScale.value = withSpring(1, FLOATING_NAV_METRICS.iconSpring);
        }
      }}
      accessibilityRole="tab"
      accessibilityLabel={tabConfig.label}
      accessibilityState={{ selected: isFocused }}
    >
      <View style={styles.tabContent}>
        <Animated.View style={iconAnimatedStyle}>
          <Ionicons
            name={(isFocused ? tabConfig.activeIcon : tabConfig.icon) as keyof typeof Ionicons.glyphMap}
            size={21}
            color={iconColor}
          />
        </Animated.View>
        <Animated.Text
          style={[
            styles.label,
            { color: iconColor },
            isFocused && styles.labelActive,
            labelAnimatedStyle,
          ]}
          numberOfLines={1}
        >
          {tabConfig.label}
        </Animated.Text>
      </View>
    </Pressable>
  );
});

interface DockFabProps {
  onPress: () => void;
  isMenuOpen: boolean;
}

const DockFab = memo(function DockFab({ onPress, isMenuOpen }: DockFabProps) {
  const { colors } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const openProgress = useSharedValue(isMenuOpen ? 1 : 0);
  const scale = useSharedValue(1);

  useEffect(() => {
    const target = isMenuOpen ? 1 : 0;
    if (reduceMotion) {
      openProgress.value = target;
      return;
    }
    openProgress.value = withSpring(target, MOTION_SPRINGS.fab);
  }, [isMenuOpen, openProgress, reduceMotion]);

  const bgColor = isMenuOpen ? colors.accent.red : colors.accent.primary;
  const iconColor = getContrastInk(bgColor);

  const fabAnimatedStyle = useAnimatedStyle(() => ({
    borderRadius:
      FLOATING_NAV_METRICS.fabSize / 2 -
      (FLOATING_NAV_METRICS.fabSize / 2 - FLOATING_NAV_METRICS.fabOpenBorderRadius) *
        openProgress.value,
    transform: [{ scale: scale.value }],
  }));

  const iconAnimatedStyle = useAnimatedStyle(() => ({
    transform: [{ rotate: `${openProgress.value * 45}deg` }],
  }));

  return (
    <Pressable
      onPress={() => {
        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
        onPress();
      }}
      onPressIn={() => {
        if (!reduceMotion) {
          scale.value = withTiming(MOTION_DISTANCES.fabPressScale, {
            duration: MOTION_DURATIONS.pressIn,
          });
        }
      }}
      onPressOut={() => {
        scale.value = reduceMotion ? 1 : withSpring(1, MOTION_SPRINGS.press);
      }}
      accessibilityRole="button"
      accessibilityLabel={isMenuOpen ? 'Close quick add menu' : 'Open quick add menu'}
      accessibilityState={{ expanded: isMenuOpen }}
      style={styles.fabTouch}
    >
      <Animated.View
        style={[
          styles.fab,
          {
            backgroundColor: bgColor,
            shadowColor: bgColor,
          },
          fabAnimatedStyle,
        ]}
      >
        <Animated.View style={iconAnimatedStyle}>
          <Ionicons name="add" size={26} color={iconColor} />
        </Animated.View>
      </Animated.View>
    </Pressable>
  );
});

export const FloatingNavBar: React.FC<CustomTabBarProps> = ({
  state,
  navigation,
  onAddPress,
  isMenuOpen = false,
}) => {
  const { colors, isDark, dynamicColorEnabled, dynamicColorSupported } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const { collapseState, expandNav, resetForTabChange } = useNavBarScroll();
  const insets = useSafeAreaInsets();
  const { width: windowWidth } = useWindowDimensions();
  const [rowWidth, setRowWidth] = useState(0);
  const [slotRects, setSlotRects] = useState<Record<string, NavSlotRect>>({});

  const visibleRoutes = useMemo(
    () => state.routes.filter((route) => TABS.some((t) => t.name === route.name)),
    [state.routes]
  );

  const currentRouteName = state.routes[state.index]?.name;
  const effectiveRouteName =
    currentRouteName === 'debts' || currentRouteName === 'credits' ? 'owed' : currentRouteName;

  const activeVisibleIndex = useMemo(() => {
    const idx = visibleRoutes.findIndex((route) => route.name === effectiveRouteName);
    return idx >= 0 ? idx : 0;
  }, [effectiveRouteName, visibleRoutes]);

  useEffect(() => {
    resetForTabChange();
  }, [effectiveRouteName, resetForTabChange]);

  const effectiveCollapse = isMenuOpen ? 'expanded' : collapseState;
  const isMini = effectiveCollapse === 'mini';
  const showLabel = effectiveCollapse === 'expanded';

  const maxFullWidth =
    rowWidth > 0
      ? Math.max(
          FLOATING_NAV_METRICS.miniWidth,
          rowWidth - FLOATING_NAV_METRICS.fabSize - FLOATING_NAV_METRICS.fabGap
        )
      : 0;

  const targetPillWidth = useMemo(() => {
    if (rowWidth <= 0) {
      return 0;
    }
    if (effectiveCollapse === 'expanded') {
      return maxFullWidth;
    }
    if (effectiveCollapse === 'compact') {
      return Math.min(
        maxFullWidth,
        Math.round(Math.max(FLOATING_NAV_METRICS.compactMinWidth, maxFullWidth * FLOATING_NAV_METRICS.compactWidthRatio))
      );
    }
    return FLOATING_NAV_METRICS.miniWidth;
  }, [effectiveCollapse, maxFullWidth, rowWidth]);

  const animatedPillWidth = useSharedValue(0);

  useEffect(() => {
    if (targetPillWidth <= 0) {
      return;
    }
    if (animatedPillWidth.value <= 0 || reduceMotion) {
      animatedPillWidth.value = targetPillWidth;
    } else {
      animatedPillWidth.value = withSpring(targetPillWidth, FLOATING_NAV_METRICS.dockSpring);
    }
  }, [animatedPillWidth, reduceMotion, targetPillWidth]);

  const pillAnimatedStyle = useAnimatedStyle(() =>
    animatedPillWidth.value > 0
      ? { width: animatedPillWidth.value, flex: undefined }
      : { flex: 1 }
  );

  const handleRowLayout = useCallback((event: LayoutChangeEvent) => {
    const nextWidth = event.nativeEvent.layout.width;
    if (nextWidth > 0) {
      setRowWidth(nextWidth);
    }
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

  const activeVisibleRoute = visibleRoutes[activeVisibleIndex];
  const activeSlotRect = !isMini && activeVisibleRoute ? slotRects[activeVisibleRoute.name] : undefined;

  const pillBg = dynamicColorEnabled && dynamicColorSupported
    ? colors.glass.card
    : isDark
    ? '#161922'
    : '#FFFFFF';
  const pillBorder = isDark ? 'rgba(255, 255, 255, 0.11)' : 'rgba(15, 23, 42, 0.08)';
  const capsuleBg = colors.accent.alpha(isDark ? 0.22 : 0.14);
  const bottom = getFloatingNavBottom(insets.bottom);
  const sideInset = getFloatingNavSideInset(windowWidth, insets.left, insets.right);

  return (
    <View
      style={[styles.row, { bottom, left: sideInset, right: sideInset }]}
      onLayout={handleRowLayout}
      pointerEvents="box-none"
      accessibilityRole="tablist"
    >
      <Animated.View
        style={[
          styles.pill,
          {
            backgroundColor: pillBg,
            borderColor: pillBorder,
            shadowOpacity: isDark ? 0.55 : 0.13,
          },
          pillAnimatedStyle,
        ]}
      >
        <View style={styles.track}>
          <SlidingNavCapsule
            activeIndex={activeVisibleIndex}
            tabCount={visibleRoutes.length}
            pillWidth={targetPillWidth > 0 ? targetPillWidth : maxFullWidth}
            activeSlotRect={activeSlotRect}
            color={capsuleBg}
            isMini={isMini}
          />
          {visibleRoutes.map((route) => {
            const isFocused = route.name === effectiveRouteName;
            const tabConfig = TABS.find((t) => t.name === route.name);
            if (!tabConfig) {
              return null;
            }

            const onPress = () => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              if (isMini) {
                expandNav();
                return;
              }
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
                showLabel={showLabel}
                isMini={isMini}
                activeColor={colors.accent.primary}
                inactiveColor={colors.text.tertiary}
                onPress={onPress}
                onSlotLayout={(e) => handleTabSlotLayout(route.name, e)}
              />
            );
          })}
        </View>
      </Animated.View>

      {onAddPress ? <DockFab onPress={onAddPress} isMenuOpen={isMenuOpen} /> : null}
    </View>
  );
};

const styles = StyleSheet.create({
  row: {
    position: 'absolute',
    left: FLOATING_NAV_METRICS.sideInset,
    right: FLOATING_NAV_METRICS.sideInset,
    height: FLOATING_NAV_METRICS.height,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'flex-end',
    gap: FLOATING_NAV_METRICS.fabGap,
    zIndex: 98,
  },
  pill: {
    height: FLOATING_NAV_METRICS.height,
    borderRadius: FLOATING_NAV_METRICS.borderRadius,
    borderWidth: 1,
    overflow: 'hidden',
    shadowColor: '#000000',
    shadowOffset: { width: 0, height: 10 },
    shadowRadius: 22,
    ...Platform.select({ android: { elevation: 18 } }),
  },
  track: {
    flex: 1,
    height: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: FLOATING_NAV_METRICS.horizontalPadding,
    position: 'relative',
  },
  tab: {
    flex: 1,
    height: '100%',
    alignItems: 'center',
    justifyContent: 'center',
    zIndex: 1,
  },
  tabContent: {
    alignItems: 'center',
    justifyContent: 'center',
  },
  label: {
    fontSize: 11,
    fontWeight: '600',
    letterSpacing: 0.15,
    overflow: 'hidden',
  },
  labelActive: {
    fontWeight: '700',
  },
  fabTouch: {
    width: FLOATING_NAV_METRICS.fabSize,
    height: FLOATING_NAV_METRICS.fabSize,
    flexShrink: 0,
  },
  fab: {
    width: FLOATING_NAV_METRICS.fabSize,
    height: FLOATING_NAV_METRICS.fabSize,
    alignItems: 'center',
    justifyContent: 'center',
    shadowOffset: { width: 0, height: 8 },
    shadowOpacity: 0.34,
    shadowRadius: 16,
    ...Platform.select({ android: { elevation: 18 } }),
  },
});
