import React, { memo, useEffect, useMemo } from 'react';
import {
  Platform,
  Pressable,
  StyleSheet,
  useWindowDimensions,
  View,
} from 'react-native';
import Animated, {
  Easing,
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
import { getContrastInk } from '../utils/homeFormat';
import { SlidingNavCapsule } from './SlidingNavCapsule';

interface TabConfig {
  key: string;
  name: string;
  label: string;
  icon: keyof typeof Ionicons.glyphMap;
  activeIcon: keyof typeof Ionicons.glyphMap;
}

const TABS: readonly TabConfig[] = [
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
  showLabel: boolean;
  isMini: boolean;
  activeColor: string;
  inactiveColor: string;
  onPress: () => void;
}

const NavTabButton = memo(function NavTabButton({
  tabConfig,
  isFocused,
  showLabel,
  isMini,
  activeColor,
  inactiveColor,
  onPress,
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
    transform: [{ scale: (1 + 0.06 * focusProgress.value) * pressScale.value }],
  }));

  const labelAnimatedStyle = useAnimatedStyle(() => ({
    opacity: labelProgress.value,
    maxHeight: 13 * labelProgress.value,
    marginTop: 1.5 * labelProgress.value,
  }));

  if (isMini && !isFocused) {
    return null;
  }

  const iconColor = isFocused ? activeColor : inactiveColor;

  return (
    <Pressable
      style={styles.tab}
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
            name={isFocused ? tabConfig.activeIcon : tabConfig.icon}
            size={20}
            color={iconColor}
          />
        </Animated.View>
        {showLabel ? (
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
        ) : null}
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

  const sideInset = getFloatingNavSideInset(windowWidth, insets.left, insets.right);
  const rowAvailableWidth = Math.max(0, windowWidth - sideInset * 2);
  const maxFullWidth = onAddPress
    ? Math.max(
        FLOATING_NAV_METRICS.miniWidth,
        rowAvailableWidth - FLOATING_NAV_METRICS.fabSize - FLOATING_NAV_METRICS.fabGap
      )
    : rowAvailableWidth;

  const targetPillWidth =
    effectiveCollapse === 'expanded'
      ? maxFullWidth
      : effectiveCollapse === 'compact'
      ? Math.min(
          maxFullWidth,
          Math.round(
            Math.max(
              FLOATING_NAV_METRICS.compactMinWidth,
              maxFullWidth * FLOATING_NAV_METRICS.compactWidthRatio
            )
          )
        )
      : FLOATING_NAV_METRICS.miniWidth;

  const animatedPillWidth = useSharedValue(targetPillWidth);

  useEffect(() => {
    if (reduceMotion) {
      animatedPillWidth.value = targetPillWidth;
      return;
    }
    animatedPillWidth.value = withTiming(targetPillWidth, {
      duration: FLOATING_NAV_METRICS.collapseDuration,
      easing: Easing.out(Easing.cubic),
    });
  }, [animatedPillWidth, reduceMotion, targetPillWidth]);

  const pillAnimatedStyle = useAnimatedStyle(() => ({
    width: animatedPillWidth.value,
  }));

  const pillBg =
    dynamicColorEnabled && dynamicColorSupported
      ? colors.glass.card
      : isDark
      ? '#161922'
      : '#FFFFFF';
  const pillBorder = isDark ? 'rgba(255, 255, 255, 0.11)' : 'rgba(15, 23, 42, 0.08)';
  const capsuleBg = colors.accent.alpha(isDark ? 0.22 : 0.14);
  const bottom = getFloatingNavBottom(insets.bottom);

  return (
    <View
      style={[styles.row, { bottom, left: sideInset, right: sideInset }]}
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
        <View style={styles.innerTrack}>
          <SlidingNavCapsule
            activeIndex={activeVisibleIndex}
            tabCount={visibleRoutes.length}
            animatedPillWidth={animatedPillWidth}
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
    borderWidth: FLOATING_NAV_METRICS.borderWidth,
    padding: FLOATING_NAV_METRICS.innerPadding,
    overflow: 'hidden',
    shadowColor: '#000000',
    shadowOffset: { width: 0, height: 10 },
    shadowRadius: 22,
    ...Platform.select({ android: { elevation: 18 } }),
  },
  innerTrack: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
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
    fontSize: 10.5,
    fontWeight: '600',
    letterSpacing: 0.1,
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
