import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Animated,
  FlatList,
  NativeScrollEvent,
  NativeSyntheticEvent,
  StyleSheet,
  Text,
  TouchableOpacity,
  useWindowDimensions,
  View,
} from 'react-native';
import { useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../hooks/useTheme';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';

interface OnboardingSlide {
  id: string;
  title: string;
  description: string;
  icon: keyof typeof Ionicons.glyphMap;
  tag: string;
}

const SLIDES: readonly OnboardingSlide[] = [
  {
    id: '1',
    tag: 'Overview',
    title: 'Your money,\nall in one place',
    description:
      'See net position, cashflow, budgets, and upcoming renewals clearly from one fast screen.',
    icon: 'pie-chart-outline',
  },
  {
    id: '2',
    tag: 'Subscriptions',
    title: 'Never miss a\nrenewal or recharge',
    description:
      'Track recurring plans, prepaid expiries, and free trials with clear one-time reminders.',
    icon: 'repeat-outline',
  },
  {
    id: '3',
    tag: 'Ledger',
    title: 'Simple khata for\ndebts & lent money',
    description:
      'Record money given or received per person with partial settlements and clean running totals.',
    icon: 'people-outline',
  },
  {
    id: '4',
    tag: 'Privacy',
    title: '100% offline\nand private',
    description:
      'Everything stays on your device with optional PIN or biometric lock and encrypted backups.',
    icon: 'shield-checkmark-outline',
  },
];

export default function OnboardingScreen() {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width, height } = useWindowDimensions();

  const isLandscape = width > height;
  const isCompactPhone = !isLandscape && width <= 379;
  const isShortScreen = height < 680;
  const isTabletPortrait = !isLandscape && width >= 700;
  const isWideHorizontal = isLandscape && width >= 620;

  const leftSafePad = Math.max(20, insets.left + 12);
  const rightSafePad = Math.max(20, insets.right + 12);
  const topSafePad = insets.top + (isShortScreen ? 8 : 12);
  const bottomSafePad = Math.max(insets.bottom, 16) + (isShortScreen ? 8 : 16);

  const iconBoxSize = isWideHorizontal
    ? 112
    : isTabletPortrait
    ? 132
    : isCompactPhone || isShortScreen
    ? 88
    : 112;
  const iconSize = Math.round(iconBoxSize * 0.44);
  const titleSize = isTabletPortrait ? 34 : isCompactPhone || isShortScreen ? 26 : 31;
  const titleLineHeight = Math.round(titleSize * 1.18);
  const descSize = isTabletPortrait ? 16.5 : isCompactPhone || isShortScreen ? 14 : 15.5;
  const contentMaxWidth = isWideHorizontal ? 760 : isTabletPortrait ? 560 : 420;
  const footerMaxWidth = isTabletPortrait || isWideHorizontal ? 420 : undefined;

  const scrollX = useRef(new Animated.Value(0)).current;
  const flatListRef = useRef<FlatList<OnboardingSlide>>(null);
  const [currentIndex, setCurrentIndex] = useState(0);

  useEffect(() => {
    const offset = currentIndex * width;
    scrollX.setValue(offset);
    flatListRef.current?.scrollToOffset({ offset, animated: false });
  }, [width]);

  const finishOnboarding = useCallback(async () => {
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    await storage.set(STORAGE_KEYS.HAS_SEEN_ONBOARDING, 'true');
    router.replace('/(tabs)/home');
  }, [router]);

  const handleNext = useCallback(() => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    if (currentIndex < SLIDES.length - 1) {
      const nextIndex = currentIndex + 1;
      setCurrentIndex(nextIndex);
      flatListRef.current?.scrollToIndex({ index: nextIndex, animated: true });
      return;
    }
    finishOnboarding();
  }, [currentIndex, finishOnboarding]);

  const handleBack = useCallback(() => {
    if (currentIndex <= 0) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const prevIndex = currentIndex - 1;
    setCurrentIndex(prevIndex);
    flatListRef.current?.scrollToIndex({ index: prevIndex, animated: true });
  }, [currentIndex]);

  const handleMomentumEnd = useCallback(
    (event: NativeSyntheticEvent<NativeScrollEvent>) => {
      if (width <= 0) return;
      const nextIndex = Math.round(event.nativeEvent.contentOffset.x / width);
      const clamped = Math.max(0, Math.min(SLIDES.length - 1, nextIndex));
      setCurrentIndex(clamped);
    },
    [width]
  );

  const getItemLayout = useCallback(
    (_: ArrayLike<OnboardingSlide> | null | undefined, index: number) => ({
      length: width,
      offset: width * index,
      index,
    }),
    [width]
  );

  const accentInk = getContrastInk(palette.accent);
  const isLast = currentIndex === SLIDES.length - 1;

  const renderItem = useCallback(
    ({ item, index }: { item: OnboardingSlide; index: number }) => {
      const inputRange = [(index - 1) * width, index * width, (index + 1) * width];
      const scale = scrollX.interpolate({
        inputRange,
        outputRange: [0.88, 1, 0.88],
        extrapolate: 'clamp',
      });
      const opacity = scrollX.interpolate({
        inputRange,
        outputRange: [0.35, 1, 0.35],
        extrapolate: 'clamp',
      });

      return (
        <View
          style={[
            styles.slide,
            {
              width,
              paddingLeft: leftSafePad,
              paddingRight: rightSafePad,
            },
          ]}
        >
          <Animated.View
            style={[
              styles.slideInner,
              isWideHorizontal ? styles.slideRow : styles.slideColumn,
              {
                maxWidth: contentMaxWidth,
                opacity,
                transform: [{ scale }],
              },
            ]}
          >
            <View
              style={[
                styles.iconTile,
                {
                  width: iconBoxSize,
                  height: iconBoxSize,
                  borderRadius: Math.round(iconBoxSize * 0.28),
                  backgroundColor: palette.accentSoft,
                  borderColor: palette.border,
                },
              ]}
            >
              <Ionicons name={item.icon} size={iconSize} color={palette.accent} />
            </View>

            <View
              style={[
                styles.copyBlock,
                isWideHorizontal ? styles.copyLeft : styles.copyCenter,
              ]}
            >
              <View style={[styles.tagPill, { backgroundColor: palette.surfaceMuted }]}>
                <Text style={[styles.tagText, { color: palette.accent }]}>{item.tag}</Text>
              </View>

              <Text
                style={[
                  styles.title,
                  {
                    color: colors.text.primary,
                    fontSize: titleSize,
                    lineHeight: titleLineHeight,
                    textAlign: isWideHorizontal ? 'left' : 'center',
                  },
                ]}
              >
                {item.title}
              </Text>

              <Text
                style={[
                  styles.description,
                  {
                    color: colors.text.secondary,
                    fontSize: descSize,
                    lineHeight: Math.round(descSize * 1.48),
                    textAlign: isWideHorizontal ? 'left' : 'center',
                  },
                ]}
              >
                {item.description}
              </Text>
            </View>
          </Animated.View>
        </View>
      );
    },
    [
      colors.text.primary,
      colors.text.secondary,
      contentMaxWidth,
      descSize,
      iconBoxSize,
      iconSize,
      isWideHorizontal,
      leftSafePad,
      palette.accent,
      palette.accentSoft,
      palette.border,
      palette.surfaceMuted,
      rightSafePad,
      scrollX,
      titleLineHeight,
      titleSize,
      width,
    ]
  );

  return (
    <View
      style={[
        styles.container,
        {
          backgroundColor: palette.bg,
          paddingTop: topSafePad,
          paddingBottom: bottomSafePad,
        },
      ]}
    >
      <View
        style={[
          styles.header,
          { paddingLeft: leftSafePad, paddingRight: rightSafePad },
        ]}
      >
        {currentIndex > 0 ? (
          <TouchableOpacity
            onPress={handleBack}
            style={[
              styles.headerBtn,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
            activeOpacity={0.76}
            accessibilityRole="button"
            accessibilityLabel="Previous slide"
          >
            <Ionicons name="chevron-back" size={19} color={colors.text.primary} />
          </TouchableOpacity>
        ) : (
          <View style={styles.headerSpacer} />
        )}

        {!isLast ? (
          <TouchableOpacity
            onPress={finishOnboarding}
            style={styles.skipBtn}
            activeOpacity={0.72}
            hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
            accessibilityRole="button"
            accessibilityLabel="Skip onboarding"
          >
            <Text style={[styles.skipText, { color: colors.text.muted }]}>Skip</Text>
          </TouchableOpacity>
        ) : (
          <View style={styles.headerSpacer} />
        )}
      </View>

      <FlatList
        ref={flatListRef}
        data={SLIDES}
        renderItem={renderItem}
        keyExtractor={(item) => item.id}
        horizontal
        pagingEnabled
        showsHorizontalScrollIndicator={false}
        bounces={false}
        getItemLayout={getItemLayout}
        onMomentumScrollEnd={handleMomentumEnd}
        onScroll={Animated.event(
          [{ nativeEvent: { contentOffset: { x: scrollX } } }],
          { useNativeDriver: false }
        )}
        scrollEventThrottle={16}
        style={styles.list}
      />

      <View
        style={[
          styles.footerOuter,
          { paddingLeft: leftSafePad, paddingRight: rightSafePad },
        ]}
      >
        <View style={[styles.footerInner, footerMaxWidth ? { maxWidth: footerMaxWidth } : null]}>
          <View style={styles.pagination}>
            {SLIDES.map((slide, i) => {
              const inputRange = [(i - 1) * width, i * width, (i + 1) * width];
              const dotWidth = scrollX.interpolate({
                inputRange,
                outputRange: [8, 24, 8],
                extrapolate: 'clamp',
              });
              const dotOpacity = scrollX.interpolate({
                inputRange,
                outputRange: [0.28, 1, 0.28],
                extrapolate: 'clamp',
              });
              return (
                <Animated.View
                  key={slide.id}
                  style={[
                    styles.dot,
                    {
                      width: dotWidth,
                      opacity: dotOpacity,
                      backgroundColor: palette.accent,
                    },
                  ]}
                />
              );
            })}
          </View>

          <TouchableOpacity
            style={[styles.primaryBtn, { backgroundColor: palette.accent }]}
            onPress={handleNext}
            activeOpacity={0.82}
            accessibilityRole="button"
            accessibilityLabel={isLast ? 'Get Started' : 'Continue'}
          >
            <Text style={[styles.primaryBtnText, { color: accentInk }]}>
              {isLast ? 'Get Started' : 'Continue'}
            </Text>
            <Ionicons
              name={isLast ? 'checkmark' : 'arrow-forward'}
              size={18}
              color={accentInk}
            />
          </TouchableOpacity>
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  header: {
    minHeight: 44,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  headerBtn: {
    width: 38,
    height: 38,
    borderRadius: 19,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  headerSpacer: {
    width: 38,
    height: 38,
  },
  skipBtn: {
    paddingHorizontal: 10,
    paddingVertical: 8,
  },
  skipText: {
    fontSize: 14.5,
    fontWeight: '600',
  },
  list: {
    flex: 1,
  },
  slide: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  slideInner: {
    width: '100%',
    alignItems: 'center',
    justifyContent: 'center',
  },
  slideColumn: {
    flexDirection: 'column',
    gap: 24,
  },
  slideRow: {
    flexDirection: 'row',
    gap: 36,
  },
  iconTile: {
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    flexShrink: 0,
  },
  copyBlock: {
    gap: 12,
    flexShrink: 1,
  },
  copyCenter: {
    alignItems: 'center',
    paddingHorizontal: 8,
  },
  copyLeft: {
    alignItems: 'flex-start',
    flex: 1,
    minWidth: 0,
  },
  tagPill: {
    paddingHorizontal: 11,
    paddingVertical: 4,
    borderRadius: 999,
  },
  tagText: {
    fontSize: 12,
    fontWeight: '700',
  },
  title: {
    fontWeight: '800',
    letterSpacing: -0.7,
  },
  description: {
    fontWeight: '500',
    maxWidth: 360,
  },
  footerOuter: {
    alignItems: 'center',
    paddingTop: 12,
  },
  footerInner: {
    width: '100%',
    gap: 18,
  },
  pagination: {
    flexDirection: 'row',
    justifyContent: 'center',
    alignItems: 'center',
    gap: 6,
  },
  dot: {
    height: 7,
    borderRadius: 4,
  },
  primaryBtn: {
    height: 48,
    borderRadius: 14,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
  },
  primaryBtnText: {
    fontSize: 15,
    fontWeight: '700',
  },
});
