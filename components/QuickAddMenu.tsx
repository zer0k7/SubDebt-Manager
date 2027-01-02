import React, { useEffect } from 'react';
import { Platform, StyleSheet, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import Animated, {
  Extrapolation,
  interpolate,
  useAnimatedStyle,
  useSharedValue,
  withDelay,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { BlurView } from 'expo-blur';
import { Ionicons } from '@expo/vector-icons';
import { useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { MOTION_DISTANCES, MOTION_DURATIONS, MOTION_SPRINGS } from '../constants/motion';
import {
  FLOATING_NAV_METRICS,
  getFloatingNavBottom,
  getFloatingNavSideInset,
} from '../constants/navigation';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

interface QuickAddMenuProps {
  visible: boolean;
  onClose: () => void;
}

interface ActionItem {
  id: string;
  title: string;
  icon: string;
  route: string;
  colorKey: 'amber' | 'blue' | 'purple' | 'red' | 'green';
}

const ACTION_ITEMS: ActionItem[] = [
  {
    id: 'spending',
    title: 'Daily Spend',
    icon: 'receipt-outline',
    route: '/modals/add-spending',
    colorKey: 'amber',
  },
  {
    id: 'subscription',
    title: 'Sub / Bill / Recharge',
    icon: 'card-outline',
    route: '/modals/add-subscription',
    colorKey: 'blue',
  },
  {
    id: 'account',
    title: 'Bank / Passbook',
    icon: 'business-outline',
    route: '/modals/add-account-transaction',
    colorKey: 'purple',
  },
  {
    id: 'debt',
    title: 'Borrowed Debt',
    icon: 'trending-down-outline',
    route: '/modals/add-debt',
    colorKey: 'red',
  },
  {
    id: 'credit',
    title: 'Lent Credit',
    icon: 'trending-up-outline',
    route: '/modals/add-credit',
    colorKey: 'green',
  },
];

export const QuickAddMenu: React.FC<QuickAddMenuProps> = ({ visible, onClose }) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion, fadeInDuration, fadeOutDuration } = useMotionConfig();
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: windowWidth } = useWindowDimensions();

  const backdropProgress = useSharedValue(0);

  useEffect(() => {
    if (visible) {
      backdropProgress.value = withTiming(1, { duration: fadeInDuration });
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    } else {
      backdropProgress.value = withTiming(0, { duration: fadeOutDuration });
    }
  }, [backdropProgress, fadeInDuration, fadeOutDuration, visible]);

  useEffect(() => {
    if (!visible || Platform.OS !== 'web' || typeof window === 'undefined') {
      return;
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [onClose, visible]);

  const backdropStyle = useAnimatedStyle(() => ({
    opacity: backdropProgress.value,
  }));

  const handleItemPress = (route: string) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    onClose();
    setTimeout(() => {
      router.push(route as any);
    }, reduceMotion ? 0 : MOTION_DURATIONS.reducedFade);
  };

  const navbarBottom = getFloatingNavBottom(insets.bottom);
  const menuBaseBottom = navbarBottom + FLOATING_NAV_METRICS.height + FLOATING_NAV_METRICS.speedDialGap;
  const fabSideInset = getFloatingNavSideInset(windowWidth, insets.left, insets.right);
  const rowRight = fabSideInset + (FLOATING_NAV_METRICS.fabSize - 48) / 2;

  const colorTokens = {
    amber: colors.accent.amber,
    blue: colors.accent.blue,
    purple: colors.accent.purple,
    red: colors.accent.red,
    green: colors.accent.green,
  };

  return (
    <Animated.View
      style={[styles.container, backdropStyle]}
      pointerEvents={visible ? 'auto' : 'none'}
      accessibilityViewIsModal={visible}
      accessibilityElementsHidden={!visible}
      importantForAccessibility={visible ? 'yes' : 'no-hide-descendants'}
      accessibilityRole="menu"
    >
      <BlurView
        intensity={isDark ? 28 : 20}
        tint={isDark ? 'dark' : 'light'}
        style={StyleSheet.absoluteFill}
      >
        <TouchableOpacity
          style={styles.backdrop}
          activeOpacity={1}
          onPress={onClose}
          accessibilityRole="button"
          accessibilityLabel="Close quick add menu"
        />
      </BlurView>

      {ACTION_ITEMS.map((item, index) => {
        const itemBottom = menuBaseBottom + index * FLOATING_NAV_METRICS.speedDialStep;
        const itemColor = colorTokens[item.colorKey];

        return (
          <SpeedDialRow
            key={item.id}
            item={item}
            index={index}
            visible={visible}
            reduceMotion={reduceMotion}
            bottom={itemBottom}
            right={rowRight}
            itemColor={itemColor}
            isDark={isDark}
            onPress={() => handleItemPress(item.route)}
          />
        );
      })}
    </Animated.View>
  );
};

interface SpeedDialRowProps {
  item: ActionItem;
  index: number;
  visible: boolean;
  reduceMotion: boolean;
  bottom: number;
  right: number;
  itemColor: string;
  isDark: boolean;
  onPress: () => void;
}

const SpeedDialRow: React.FC<SpeedDialRowProps> = ({
  item,
  index,
  visible,
  reduceMotion,
  bottom,
  right,
  itemColor,
  isDark,
  onPress,
}) => {
  const itemProgress = useSharedValue(0);

  useEffect(() => {
    if (visible) {
      if (reduceMotion) {
        itemProgress.value = withTiming(1, { duration: MOTION_DURATIONS.reducedFade });
      } else {
        itemProgress.value = withDelay(
          index * MOTION_DURATIONS.menuStagger,
          withSpring(1, MOTION_SPRINGS.menuItem)
        );
      }
    } else {
      itemProgress.value = withTiming(0, {
        duration: reduceMotion ? MOTION_DURATIONS.reducedFade : MOTION_DURATIONS.menuClose,
      });
    }
  }, [index, itemProgress, reduceMotion, visible]);

  const rowAnimatedStyle = useAnimatedStyle(() => {
    if (reduceMotion) {
      return { opacity: itemProgress.value };
    }
    const translateY = interpolate(
      itemProgress.value,
      [0, 1],
      [MOTION_DISTANCES.menuTranslateY, 0],
      Extrapolation.CLAMP
    );
    const scale = interpolate(
      itemProgress.value,
      [0, 1],
      [MOTION_DISTANCES.menuItemInitialScale, 1],
      Extrapolation.CLAMP
    );
    const opacity = interpolate(itemProgress.value, [0, 0.2, 1], [0, 0.6, 1], Extrapolation.CLAMP);

    return {
      opacity,
      transform: [{ translateY }, { scale }],
    };
  });

  return (
    <Animated.View
      style={[
        styles.rowWrapper,
        {
          bottom,
          right,
        },
        rowAnimatedStyle,
      ]}
    >
      <TouchableOpacity
        style={styles.touchableRow}
        activeOpacity={0.8}
        onPress={onPress}
        accessibilityRole="menuitem"
        accessibilityLabel={`Add ${item.title}`}
      >
        <View
          style={[
            styles.labelBadge,
            {
              backgroundColor: isDark ? 'rgba(10, 10, 14, 0.96)' : 'rgba(255, 255, 255, 0.96)',
              borderColor: isDark ? 'rgba(255, 255, 255, 0.1)' : 'rgba(0, 0, 0, 0.08)',
            },
          ]}
        >
          <View style={[styles.labelDot, { backgroundColor: itemColor }]} />
          <Text style={[styles.labelText, { color: isDark ? '#F1F5F9' : '#0F172A' }]}>
            {item.title}
          </Text>
        </View>

        <View
          style={[
            styles.circleBtn,
            {
              backgroundColor: isDark ? '#08080c' : '#FFFFFF',
              borderColor: itemColor,
              shadowColor: itemColor,
            },
          ]}
        >
          <View style={[styles.circleGlow, { backgroundColor: `${itemColor}18` }]}>
            <Ionicons name={item.icon as any} size={22} color={itemColor} />
          </View>
        </View>
      </TouchableOpacity>
    </Animated.View>
  );
};

const styles = StyleSheet.create({
  container: {
    ...StyleSheet.absoluteFillObject,
    zIndex: 99,
  },
  backdrop: {
    flex: 1,
    backgroundColor: 'rgba(0, 0, 0, 0.5)',
  },
  rowWrapper: {
    position: 'absolute',
    alignItems: 'flex-end',
    justifyContent: 'center',
    zIndex: 101,
  },
  touchableRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'flex-end',
    gap: 12,
  },
  circleBtn: {
    width: 48,
    height: 48,
    borderRadius: 24,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.38,
    shadowRadius: 10,
    elevation: 6,
  },
  circleGlow: {
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
  },
  labelBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 20,
    borderWidth: 1,
    shadowColor: '#000000',
    shadowOffset: { width: 0, height: 2 },
    shadowOpacity: 0.15,
    shadowRadius: 6,
  },
  labelDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  labelText: {
    fontSize: 12,
    fontWeight: '700',
    letterSpacing: 0.3,
  },
});
