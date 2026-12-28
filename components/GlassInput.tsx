import React, { useEffect, useState } from 'react';
import { Platform, StyleSheet, Text, TextInput, TextInputProps, View } from 'react-native';
import Animated, {
  interpolateColor,
  useAnimatedStyle,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';
import { MOTION_DURATIONS } from '../constants/motion';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

interface GlassInputProps extends TextInputProps {
  label?: string;
  error?: string;
}

export const GlassInput: React.FC<GlassInputProps> = ({
  label,
  error,
  style,
  onFocus,
  onBlur,
  multiline,
  accessibilityLabel,
  placeholder,
  ...props
}) => {
  const { colors, isDark } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const styles = getStyles(colors, isDark, Boolean(multiline));
  const [isFocused, setIsFocused] = useState(false);
  const focusProgress = useSharedValue(0);

  useEffect(() => {
    const target = isFocused ? 1 : 0;
    if (reduceMotion) {
      focusProgress.value = target;
      return;
    }
    focusProgress.value = withTiming(target, { duration: MOTION_DURATIONS.focus });
  }, [focusProgress, isFocused, reduceMotion]);

  const baseBorderColor = isDark ? colors.glass.inputBorder : '#CBD5E1';
  const focusBorderColor = colors.accent.blue;

  const animatedWrapStyle = useAnimatedStyle(() => ({
    borderColor: error
      ? colors.accent.red
      : interpolateColor(focusProgress.value, [0, 1], [baseBorderColor, focusBorderColor]),
  }));

  return (
    <View style={styles.container}>
      {label ? <Text style={styles.label}>{label}</Text> : null}
      <Animated.View style={[styles.inputWrap, error && styles.inputError, animatedWrapStyle]}>
        <TextInput
          multiline={multiline}
          style={[styles.input, multiline && styles.multilineInput, style]}
          placeholder={placeholder}
          placeholderTextColor={isDark ? colors.text.placeholder : '#94A3B8'}
          accessibilityLabel={accessibilityLabel || label || placeholder}
          onFocus={(event) => {
            setIsFocused(true);
            onFocus?.(event);
          }}
          onBlur={(event) => {
            setIsFocused(false);
            onBlur?.(event);
          }}
          textAlignVertical={multiline ? 'top' : 'center'}
          {...props}
        />
      </Animated.View>
      {error ? (
        <Text style={styles.errorText} accessibilityLiveRegion="polite" accessibilityRole="alert">
          {error}
        </Text>
      ) : null}
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean, isMultiline: boolean) =>
  StyleSheet.create({
    container: { marginBottom: 14 },
    label: {
      color: isDark ? colors.text.secondary : '#475569',
      fontSize: 13,
      marginBottom: 8,
      fontWeight: '600',
    },
    inputWrap: {
      backgroundColor: isDark ? colors.glass.input : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.inputBorder : '#CBD5E1',
      borderRadius: 14,
      paddingHorizontal: 14,
      height: isMultiline ? undefined : 48,
      minHeight: isMultiline ? 90 : 48,
      paddingVertical: isMultiline ? 10 : 0,
      justifyContent: isMultiline ? 'flex-start' : 'center',
      elevation: isDark ? 1 : 2,
      shadowColor: '#000000',
      shadowOffset: { width: 0, height: 1 },
      shadowOpacity: isDark ? 0.2 : 0.04,
      shadowRadius: 3,
    },
    inputError: {
      borderWidth: 1.5,
    },
    input: {
      color: colors.text.primary,
      fontSize: 15,
      height: isMultiline ? undefined : '100%',
    },
    multilineInput: {
      minHeight: 70,
      textAlignVertical: 'top',
      paddingTop: Platform.OS === 'ios' ? 0 : 2,
      lineHeight: 22,
    },
    errorText: {
      color: colors.accent.red,
      fontSize: 12,
      fontWeight: '600',
      marginTop: 4,
    },
  });
