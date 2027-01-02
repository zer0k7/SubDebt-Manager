import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, Animated, FlatList, NativeScrollEvent, NativeSyntheticEvent } from 'react-native';
import { useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { ONBOARDING_SLIDES as SLIDES, ONBOARDING_LAYOUT, OnboardingSlide } from '../constants/onboarding';

export function useOnboarding(width: number) {
  const router = useRouter();
  const scrollX = useRef(new Animated.Value(0)).current;
  const flatListRef = useRef<FlatList<OnboardingSlide>>(null);
  const [currentIndex, setCurrentIndex] = useState(0);
  const currentIndexRef = useRef(0);
  const isTransitioningRef = useRef(false);
  const isFinishingRef = useRef(false);
  const transitionTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const pageWidth = Math.max(1, width);

  const clearTransitionLock = useCallback(() => {
    if (transitionTimerRef.current) {
      clearTimeout(transitionTimerRef.current);
      transitionTimerRef.current = null;
    }
    isTransitioningRef.current = false;
  }, []);

  const lockTransition = useCallback(() => {
    clearTransitionLock();
    isTransitioningRef.current = true;
    transitionTimerRef.current = setTimeout(() => {
      isTransitioningRef.current = false;
      transitionTimerRef.current = null;
    }, ONBOARDING_LAYOUT.transitionMs);
  }, [clearTransitionLock]);

  useEffect(() => {
    return () => {
      clearTransitionLock();
    };
  }, [clearTransitionLock]);

  useEffect(() => {
    const offset = currentIndexRef.current * pageWidth;
    scrollX.setValue(offset);
    flatListRef.current?.scrollToOffset({ offset, animated: false });
  }, [pageWidth, scrollX]);

  const finishOnboarding = useCallback(async () => {
    if (isFinishingRef.current) return;
    isFinishingRef.current = true;
    clearTransitionLock();
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    try {
      await storage.set(STORAGE_KEYS.HAS_SEEN_ONBOARDING, 'true');
      router.replace('/(tabs)/home');
    } catch {
      isFinishingRef.current = false;
      Alert.alert('Could not save your preferences', 'Please try again.');
    }
  }, [clearTransitionLock, router]);

  const goToIndex = useCallback(
    (targetIndex: number) => {
      const clamped = Math.max(0, Math.min(SLIDES.length - 1, targetIndex));
      currentIndexRef.current = clamped;
      setCurrentIndex(clamped);
      lockTransition();
      flatListRef.current?.scrollToOffset({
        offset: clamped * pageWidth,
        animated: true,
      });
    },
    [lockTransition, pageWidth]
  );

  const handleNext = useCallback(() => {
    if (isFinishingRef.current || isTransitioningRef.current) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    if (currentIndexRef.current < SLIDES.length - 1) {
      goToIndex(currentIndexRef.current + 1);
      return;
    }
    finishOnboarding();
  }, [finishOnboarding, goToIndex]);

  const handleBack = useCallback(() => {
    if (isFinishingRef.current || isTransitioningRef.current) return;
    if (currentIndexRef.current <= 0) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    goToIndex(currentIndexRef.current - 1);
  }, [goToIndex]);

  const handleMomentumEnd = useCallback(
    (event: NativeSyntheticEvent<NativeScrollEvent>) => {
      if (pageWidth <= 0) return;
      const nextIndex = Math.round(event.nativeEvent.contentOffset.x / pageWidth);
      const clamped = Math.max(0, Math.min(SLIDES.length - 1, nextIndex));
      currentIndexRef.current = clamped;
      setCurrentIndex(clamped);
      clearTransitionLock();
    },
    [clearTransitionLock, pageWidth]
  );

  const handleScrollToIndexFailed = useCallback(
    (info: { index: number }) => {
      const clamped = Math.max(0, Math.min(SLIDES.length - 1, info.index));
      flatListRef.current?.scrollToOffset({
        offset: clamped * pageWidth,
        animated: false,
      });
    },
    [pageWidth]
  );

  const getItemLayout = useCallback(
    (_: ArrayLike<OnboardingSlide> | null | undefined, index: number) => ({
      length: pageWidth,
      offset: pageWidth * index,
      index,
    }),
    [pageWidth]
  );

  return {
    flatListRef, currentIndex, scrollX, pageWidth, finishOnboarding, handleNext, handleBack,
    handleMomentumEnd, handleScrollToIndexFailed, getItemLayout,
  };
}
