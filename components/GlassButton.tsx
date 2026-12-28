import React from 'react';
import {
  ActivityIndicator,
  StyleSheet,
  Text,
  TouchableOpacity,
  TouchableOpacityProps,
  View,
} from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { MOTION_DISTANCES, MOTION_DURATIONS, MOTION_SPRINGS } from '../constants/motion';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'ghost';

interface GlassButtonProps extends TouchableOpacityProps {
  title: string;
  variant?: ButtonVariant;
  size?: 'small' | 'medium' | 'large';
  leftIcon?: React.ReactNode;
  rightIcon?: React.ReactNode;
  loading?: boolean;
  gradientColors?: readonly [string, string];
}

const AnimatedTouchable = Animated.createAnimatedComponent(TouchableOpacity);

export const GlassButton: React.FC<GlassButtonProps> = ({
  title,
  variant = 'primary',
  size = 'medium',
  leftIcon,
  rightIcon,
  loading = false,
  gradientColors,
  disabled,
  onPressIn,
  onPressOut,
  style,
  accessibilityLabel,
  accessibilityState,
  ...props
}) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const styles = getStyles(colors, isDark);
  const pressScale = useSharedValue(1);
  const isDisabled = Boolean(disabled || loading);

  const animatedStyle = useAnimatedStyle(() => ({
    transform: [{ scale: pressScale.value }],
  }));

  const handlePressIn = (event: any) => {
    if (!reduceMotion && !isDisabled) {
      pressScale.value = withTiming(MOTION_DISTANCES.buttonPressScale, {
        duration: MOTION_DURATIONS.pressIn,
      });
    }
    onPressIn?.(event);
  };

  const handlePressOut = (event: any) => {
    if (!reduceMotion) {
      pressScale.value = withSpring(1, MOTION_SPRINGS.press);
    } else {
      pressScale.value = 1;
    }
    onPressOut?.(event);
  };

  const content = (
    <View style={[styles.content, size === 'small' && styles.sm, size === 'large' && styles.lg]}>
      {loading ? (
        <ActivityIndicator
          size="small"
          color={variant === 'danger' ? colors.accent.red : variant === 'primary' ? '#FFFFFF' : colors.text.primary}
        />
      ) : (
        leftIcon
      )}
      <Text
        style={[
          styles.text,
          styles[`text_${variant}` as keyof typeof styles] as any,
          size === 'small' && { fontSize: 13 },
          size === 'large' && { fontSize: 16 },
        ]}
      >
        {title}
      </Text>
      {rightIcon}
    </View>
  );

  const sharedAccessibility = {
    accessibilityRole: 'button' as const,
    accessibilityLabel: accessibilityLabel || title,
    accessibilityState: {
      disabled: isDisabled,
      busy: loading,
      ...accessibilityState,
    },
  };

  if (variant === 'primary') {
    return (
      <AnimatedTouchable
        style={[styles.btn, styles.btnPrimary, isDisabled && styles.disabled, animatedStyle, style]}
        activeOpacity={0.85}
        disabled={isDisabled}
        onPressIn={handlePressIn}
        onPressOut={handlePressOut}
        {...sharedAccessibility}
        {...props}
      >
        <LinearGradient
          colors={(gradientColors || colors.accent.gradient || [colors.accent.blue, colors.accent.blueDark]) as any}
          start={{ x: 0, y: 0 }}
          end={{ x: 1, y: 1 }}
          style={StyleSheet.absoluteFill}
        />
        {content}
      </AnimatedTouchable>
    );
  }

  return (
    <AnimatedTouchable
      style={[
        styles.btn,
        variant === 'secondary' && styles.btnSecondary,
        variant === 'danger' && styles.btnDanger,
        variant === 'ghost' && styles.btnGhost,
        isDisabled && styles.disabled,
        animatedStyle,
        style,
      ]}
      activeOpacity={0.82}
      disabled={isDisabled}
      onPressIn={handlePressIn}
      onPressOut={handlePressOut}
      {...sharedAccessibility}
      {...props}
    >
      {content}
    </AnimatedTouchable>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    btn: { borderRadius: 14, overflow: 'hidden' },
    btnPrimary: { elevation: 4 },
    btnSecondary: {
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.buttonSecondaryBorder,
    },
    btnDanger: {
      backgroundColor: colors.status.expired.bg,
      borderWidth: 1,
      borderColor: colors.status.expired.border,
    },
    btnGhost: { backgroundColor: 'transparent' },
    disabled: { opacity: isDark ? 0.52 : 0.58 },
    content: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      paddingHorizontal: 20,
      paddingVertical: 12,
      gap: 8,
    },
    sm: { paddingHorizontal: 12, paddingVertical: 8 },
    lg: { paddingHorizontal: 24, paddingVertical: 15 },
    text: { fontSize: 15, fontWeight: '600' },
    text_primary: { color: '#FFFFFF' },
    text_secondary: { color: colors.text.primary },
    text_danger: { color: colors.accent.red },
    text_ghost: { color: colors.text.muted },
  });
