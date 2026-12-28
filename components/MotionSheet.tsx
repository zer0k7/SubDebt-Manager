import React, { useEffect, useState } from 'react';
import {
  Keyboard,
  Modal,
  Platform,
  Pressable,
  StyleProp,
  StyleSheet,
  View,
  ViewStyle,
} from 'react-native';
import { Gesture, GestureDetector, GestureHandlerRootView } from 'react-native-gesture-handler';
import Animated, {
  runOnJS,
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { MOTION_DISTANCES, MOTION_DURATIONS, MOTION_SPRINGS } from '../constants/motion';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

interface MotionSheetProps {
  visible: boolean;
  onClose: () => void;
  children: React.ReactNode;
  accessibilityLabel?: string;
  sheetStyle?: StyleProp<ViewStyle>;
  backdropColor?: string;
  enableDragToDismiss?: boolean;
  avoidKeyboard?: boolean;
  showHandle?: boolean;
  testID?: string;
}

export const MotionSheet: React.FC<MotionSheetProps> = ({
  visible,
  onClose,
  children,
  accessibilityLabel = 'Dialog sheet',
  sheetStyle,
  backdropColor,
  enableDragToDismiss = true,
  avoidKeyboard = true,
  showHandle = true,
  testID,
}) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion, fadeInDuration, fadeOutDuration } = useMotionConfig();
  const insets = useSafeAreaInsets();
  const [rendered, setRendered] = useState(visible);

  const backdropOpacity = useSharedValue(0);
  const translateY = useSharedValue(reduceMotion ? 0 : MOTION_DISTANCES.sheetHiddenOffset);
  const keyboardOffset = useSharedValue(0);
  const sheetOpacity = useSharedValue(0);

  useEffect(() => {
    if (visible) {
      setRendered(true);
      backdropOpacity.value = withTiming(1, { duration: fadeInDuration });
      sheetOpacity.value = withTiming(1, { duration: fadeInDuration });
      if (reduceMotion) {
        translateY.value = 0;
      } else {
        translateY.value = MOTION_DISTANCES.sheetHiddenOffset;
        translateY.value = withSpring(0, MOTION_SPRINGS.sheet);
      }
      return;
    }

    backdropOpacity.value = withTiming(0, { duration: fadeOutDuration });
    sheetOpacity.value = withTiming(0, { duration: fadeOutDuration });
    if (reduceMotion) {
      const timeout = setTimeout(() => setRendered(false), fadeOutDuration);
      return () => clearTimeout(timeout);
    }

    translateY.value = withTiming(
      MOTION_DISTANCES.sheetHiddenOffset,
      { duration: MOTION_DURATIONS.sheetClose },
      (finished) => {
        if (finished) {
          runOnJS(setRendered)(false);
        }
      }
    );
  }, [backdropOpacity, fadeInDuration, fadeOutDuration, reduceMotion, sheetOpacity, translateY, visible]);

  useEffect(() => {
    if (!visible || !avoidKeyboard || Platform.OS === 'web') {
      keyboardOffset.value = 0;
      return;
    }

    const showEvent = Platform.OS === 'ios' ? 'keyboardWillShow' : 'keyboardDidShow';
    const hideEvent = Platform.OS === 'ios' ? 'keyboardWillHide' : 'keyboardDidHide';

    const showSub = Keyboard.addListener(showEvent, (event) => {
      const height = Math.max(0, event.endCoordinates?.height || 0);
      if (reduceMotion) {
        keyboardOffset.value = height;
      } else {
        keyboardOffset.value = withTiming(height, {
          duration: event.duration && event.duration > 0 ? event.duration : MOTION_DURATIONS.focus,
        });
      }
    });

    const hideSub = Keyboard.addListener(hideEvent, (event) => {
      if (reduceMotion) {
        keyboardOffset.value = 0;
      } else {
        keyboardOffset.value = withTiming(0, {
          duration: event.duration && event.duration > 0 ? event.duration : MOTION_DURATIONS.fadeOut,
        });
      }
    });

    return () => {
      showSub.remove();
      hideSub.remove();
    };
  }, [avoidKeyboard, keyboardOffset, reduceMotion, visible]);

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

  const panGesture = Gesture.Pan()
    .enabled(enableDragToDismiss)
    .activeOffsetY([-10, 8])
    .onUpdate((event) => {
      if (!reduceMotion) {
        if (event.translationY < 0) {
          translateY.value = event.translationY * MOTION_DISTANCES.sheetUpwardResistance;
        } else {
          translateY.value = event.translationY;
        }
      }
      const progress = Math.min(1, Math.max(0, event.translationY / MOTION_DISTANCES.sheetHiddenOffset));
      backdropOpacity.value = 1 - progress * 0.7;
    })
    .onEnd((event) => {
      const shouldDismiss =
        event.translationY > MOTION_DISTANCES.sheetDismissThreshold ||
        event.velocityY > MOTION_DISTANCES.sheetDismissVelocity;

      if (shouldDismiss) {
        backdropOpacity.value = withTiming(0, { duration: fadeOutDuration });
        sheetOpacity.value = withTiming(0, { duration: fadeOutDuration });
        if (reduceMotion) {
          runOnJS(onClose)();
          return;
        }
        translateY.value = withTiming(
          MOTION_DISTANCES.sheetHiddenOffset,
          { duration: MOTION_DURATIONS.sheetClose },
          (finished) => {
            if (finished) {
              runOnJS(onClose)();
            }
          }
        );
      } else {
        backdropOpacity.value = withTiming(1, { duration: MOTION_DURATIONS.focus });
        if (reduceMotion) {
          translateY.value = 0;
        } else {
          translateY.value = withSpring(0, MOTION_SPRINGS.sheetSnapBack);
        }
      }
    });

  const backdropStyle = useAnimatedStyle(() => ({
    opacity: backdropOpacity.value,
  }));

  const sheetAnimatedStyle = useAnimatedStyle(() => ({
    opacity: sheetOpacity.value,
    transform: [{ translateY: translateY.value - keyboardOffset.value }],
  }));

  if (!rendered) {
    return null;
  }

  const resolvedBackdrop = backdropColor || (isDark ? 'rgba(0, 0, 0, 0.72)' : 'rgba(15, 23, 42, 0.45)');
  const bottomPad = Math.max(insets.bottom, 16);

  return (
    <Modal
      visible={rendered}
      transparent
      animationType="none"
      statusBarTranslucent
      onRequestClose={onClose}
    >
      <GestureHandlerRootView style={styles.root}>
        <View style={styles.overlay} accessibilityViewIsModal>
          <Animated.View style={[styles.backdrop, { backgroundColor: resolvedBackdrop }, backdropStyle]}>
            <Pressable
              style={StyleSheet.absoluteFill}
              onPress={onClose}
              accessibilityRole="button"
              accessibilityLabel="Dismiss dialog"
            />
          </Animated.View>

          <Animated.View
            testID={testID}
            accessible={false}
            accessibilityLabel={accessibilityLabel}
            style={[
              styles.sheet,
              {
                backgroundColor: colors.background.primary,
                borderColor: colors.glass.cardBorder,
                paddingBottom: bottomPad,
              },
              sheetStyle,
              sheetAnimatedStyle,
            ]}
          >
            {showHandle ? (
              <GestureDetector gesture={panGesture}>
                <View style={styles.handleZone} accessible={false}>
                  <View
                    style={[
                      styles.handle,
                      {
                        backgroundColor: isDark ? 'rgba(255,255,255,0.22)' : 'rgba(15,23,42,0.18)',
                      },
                    ]}
                  />
                </View>
              </GestureDetector>
            ) : null}
            {children}
          </Animated.View>
        </View>
      </GestureHandlerRootView>
    </Modal>
  );
};

const styles = StyleSheet.create({
  root: {
    flex: 1,
  },
  overlay: {
    flex: 1,
    justifyContent: 'flex-end',
  },
  backdrop: {
    ...StyleSheet.absoluteFillObject,
  },
  sheet: {
    borderTopLeftRadius: 28,
    borderTopRightRadius: 28,
    borderTopWidth: 1,
    borderLeftWidth: 0.5,
    borderRightWidth: 0.5,
    elevation: 24,
    shadowColor: '#000',
    shadowOffset: { width: 0, height: -8 },
    shadowOpacity: 0.28,
    shadowRadius: 20,
    maxHeight: '92%',
  },
  handleZone: {
    width: '100%',
    alignItems: 'center',
    paddingTop: 10,
    paddingBottom: 10,
  },
  handle: {
    width: 40,
    height: 4,
    borderRadius: 2,
  },
});
