import React, { useEffect, useState } from 'react';
import { Modal, Platform, Pressable, StyleSheet, Text, View } from 'react-native';
import Animated, {
  runOnJS,
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { Ionicons } from '@expo/vector-icons';
import { MOTION_DISTANCES, MOTION_SPRINGS } from '../constants/motion';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';
import { GlassButton } from './GlassButton';

export interface AppPopupProps {
  visible: boolean;
  title: string;
  message: string;
  icon?: string;
  iconColor?: string;
  confirmText?: string;
  cancelText?: string;
  isDestructive?: boolean;
  onConfirm?: () => void;
  onCancel?: () => void;
}

export const AppPopup: React.FC<AppPopupProps> = ({
  visible,
  title,
  message,
  icon = 'information-circle-outline',
  iconColor,
  confirmText = 'OK',
  cancelText,
  isDestructive = false,
  onConfirm,
  onCancel,
}) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion, fadeInDuration, fadeOutDuration } = useMotionConfig();
  const styles = getStyles(colors, isDark);
  const resolvedIconColor = iconColor || (isDestructive ? colors.accent.red : colors.accent.blue);
  const [rendered, setRendered] = useState(visible);

  const opacity = useSharedValue(0);
  const scale = useSharedValue(reduceMotion ? 1 : MOTION_DISTANCES.dialogInitialScale);

  const handleDismiss = onCancel || onConfirm;

  useEffect(() => {
    if (visible) {
      setRendered(true);
      opacity.value = withTiming(1, { duration: fadeInDuration });
      if (reduceMotion) {
        scale.value = 1;
      } else {
        scale.value = MOTION_DISTANCES.dialogInitialScale;
        scale.value = withSpring(1, MOTION_SPRINGS.dialog);
      }
      return;
    }

    opacity.value = withTiming(0, { duration: fadeOutDuration }, (finished) => {
      if (finished) {
        runOnJS(setRendered)(false);
      }
    });
    if (!reduceMotion) {
      scale.value = withTiming(MOTION_DISTANCES.dialogInitialScale, { duration: fadeOutDuration });
    }
  }, [fadeInDuration, fadeOutDuration, opacity, reduceMotion, scale, visible]);

  useEffect(() => {
    if (!visible || Platform.OS !== 'web' || typeof window === 'undefined') {
      return;
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && handleDismiss) {
        event.preventDefault();
        handleDismiss();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [handleDismiss, visible]);

  const backdropStyle = useAnimatedStyle(() => ({
    opacity: opacity.value,
  }));

  const dialogStyle = useAnimatedStyle(() => ({
    opacity: opacity.value,
    transform: [{ scale: scale.value }],
  }));

  if (!rendered) {
    return null;
  }

  return (
    <Modal
      transparent
      visible={rendered}
      animationType="none"
      statusBarTranslucent
      onRequestClose={handleDismiss}
    >
      <View style={styles.overlay} accessibilityViewIsModal>
        <Animated.View style={[styles.overlayBg, backdropStyle]}>
          <Pressable
            style={StyleSheet.absoluteFill}
            onPress={onCancel}
            accessibilityRole="button"
            accessibilityLabel="Close dialog"
          />
        </Animated.View>
        <Animated.View style={[styles.dialog, dialogStyle]} accessibilityRole="alert">
          <View style={styles.iconCircle}>
            <Ionicons name={icon as any} size={32} color={resolvedIconColor} />
          </View>
          <Text style={styles.title}>{title}</Text>
          <Text style={styles.message}>{message}</Text>
          <View style={styles.buttonCol}>
            <View style={styles.btnWrapper}>
              <GlassButton
                title={confirmText}
                variant={isDestructive ? 'danger' : 'primary'}
                onPress={onConfirm}
              />
            </View>
            {cancelText ? (
              <View style={styles.btnWrapper}>
                <GlassButton title={cancelText} variant="secondary" onPress={onCancel} />
              </View>
            ) : null}
          </View>
        </Animated.View>
      </View>
    </Modal>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    overlay: {
      flex: 1,
      justifyContent: 'center',
      alignItems: 'center',
      padding: 24,
    },
    overlayBg: {
      ...StyleSheet.absoluteFillObject,
      backgroundColor: isDark ? 'rgba(0,0,0,0.72)' : 'rgba(15,23,42,0.45)',
    },
    dialog: {
      width: '100%',
      maxWidth: 340,
      backgroundColor: isDark ? colors.glass.card : colors.background.primary,
      borderRadius: 24,
      padding: 24,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignItems: 'center',
      elevation: 20,
      shadowColor: '#000',
      shadowOffset: { width: 0, height: 12 },
      shadowOpacity: isDark ? 0.6 : 0.15,
      shadowRadius: 24,
    },
    iconCircle: {
      width: 64,
      height: 64,
      borderRadius: 32,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      justifyContent: 'center',
      alignItems: 'center',
      marginBottom: 16,
    },
    title: {
      color: colors.text.primary,
      fontSize: 20,
      fontWeight: '700',
      marginBottom: 8,
      textAlign: 'center',
    },
    message: {
      color: colors.text.secondary,
      fontSize: 14,
      lineHeight: 20,
      textAlign: 'center',
      marginBottom: 24,
    },
    buttonCol: {
      flexDirection: 'column',
      gap: 12,
      width: '100%',
    },
    btnWrapper: {
      width: '100%',
    },
  });
