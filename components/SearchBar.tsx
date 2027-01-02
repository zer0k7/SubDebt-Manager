import React, { useEffect, useRef, useState } from 'react';
import { StyleSheet, TextInput, TouchableOpacity } from 'react-native';
import Animated, {
  interpolateColor,
  useAnimatedStyle,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';
import { Ionicons } from '@expo/vector-icons';
import { MOTION_DURATIONS } from '../constants/motion';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

interface SearchBarProps {
  value: string;
  onChangeText: (text: string) => void;
  placeholder?: string;
  accentColor?: string;
  accessibilityLabel?: string;
  noMargin?: boolean;
}

export const SearchBar: React.FC<SearchBarProps> = ({
  value,
  onChangeText,
  placeholder = 'Search...',
  accentColor,
  accessibilityLabel,
  noMargin = false,
}) => {
  const { colors } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const styles = getStyles(colors);
  const resolvedAccentColor = accentColor || colors.accent.blue;
  const [isFocused, setIsFocused] = useState(false);
  const inputRef = useRef<TextInput>(null);
  const focusProgress = useSharedValue(0);

  useEffect(() => {
    const target = isFocused ? 1 : 0;
    if (reduceMotion) {
      focusProgress.value = target;
      return;
    }
    focusProgress.value = withTiming(target, { duration: MOTION_DURATIONS.focus });
  }, [focusProgress, isFocused, reduceMotion]);

  const containerAnimatedStyle = useAnimatedStyle(() => ({
    borderColor: interpolateColor(
      focusProgress.value,
      [0, 1],
      [colors.glass.cardBorder, resolvedAccentColor]
    ),
  }));

  return (
    <Animated.View
      style={[
        styles.container,
        noMargin && styles.noMargin,
        containerAnimatedStyle,
      ]}
    >
      <Ionicons
        name="search-outline"
        size={18}
        color={isFocused ? resolvedAccentColor : colors.text.muted}
      />
      <TextInput
        ref={inputRef}
        style={styles.input}
        placeholder={placeholder}
        placeholderTextColor={colors.text.placeholder}
        value={value}
        onChangeText={onChangeText}
        onFocus={() => setIsFocused(true)}
        onBlur={() => setIsFocused(false)}
        autoCorrect={false}
        autoCapitalize="none"
        returnKeyType="search"
        accessibilityRole="search"
        accessibilityLabel={accessibilityLabel || placeholder}
      />
      {value.length > 0 ? (
        <TouchableOpacity
          onPress={() => {
            onChangeText('');
            inputRef.current?.focus();
          }}
          hitSlop={{ top: 10, bottom: 10, left: 10, right: 10 }}
          accessibilityRole="button"
          accessibilityLabel="Clear search"
        >
          <Ionicons name="close-circle" size={18} color={colors.text.muted} />
        </TouchableOpacity>
      ) : null}
    </Animated.View>
  );
};

const getStyles = (colors: any) =>
  StyleSheet.create({
    container: {
      flexDirection: 'row',
      alignItems: 'center',
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderRadius: 12,
      marginHorizontal: 20,
      marginBottom: 12,
      paddingHorizontal: 12,
      height: 40,
      gap: 8,
    },
    noMargin: {
      marginHorizontal: 0,
      marginBottom: 0,
    },
    input: {
      flex: 1,
      color: colors.text.primary,
      fontSize: 15,
      height: '100%',
    },
  });
