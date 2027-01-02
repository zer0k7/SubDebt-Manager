import React from 'react';
import { Animated, ScrollView, StyleSheet, Text, View, useWindowDimensions } from 'react-native';
import { ONBOARDING_LAYOUT, OnboardingSlide } from '../constants/onboarding';
import { useTheme } from '../hooks/useTheme';
import { OnboardingArt } from './OnboardingArt';

interface PageProps {
  item: OnboardingSlide;
  index: number;
  active: boolean;
  width: number;
  height?: number;
  sidePadding: number;
  scrollX: Animated.Value;
}

export function OnboardingPage({ item, index, active, width, height: pageHeight, sidePadding, scrollX }: PageProps) {
  const { colors, isDark } = useTheme();
  const { height, fontScale } = useWindowDimensions();
  const wide = width > height && width >= ONBOARDING_LAYOUT.wideWidth && fontScale <= 1.3;
  const compact = height < ONBOARDING_LAYOUT.shortHeight || width < 350;
  const artHeight = wide
    ? Math.max(116, Math.min(196, height - 220))
    : Math.round(Math.min(284, height * (compact ? 0.28 : 0.32)));
  const opacity = scrollX.interpolate({
    inputRange: [(index - 1) * width, index * width, (index + 1) * width],
    outputRange: [0.45, 1, 0.45],
    extrapolate: 'clamp',
  });

  return (
    <ScrollView
      style={{ width, height: pageHeight }}
      contentContainerStyle={[styles.scroll, { paddingHorizontal: sidePadding }]}
      nestedScrollEnabled
      accessibilityElementsHidden={!active}
      importantForAccessibility={active ? 'auto' : 'no-hide-descendants'}
    >
      <Animated.View style={[styles.page, wide && styles.wide, { opacity, gap: compact ? 20 : 28 }]}>
        <View style={wide && styles.column}>
          <OnboardingArt scene={item.id} height={artHeight} />
        </View>
        <View style={[styles.copy, wide && styles.column]}>
          <Text style={[styles.tag, { color: isDark ? colors.accent.primary : colors.accent.primaryDark }]}>
            {item.tag.toUpperCase()}
          </Text>
          <Text accessibilityRole="header" style={[styles.title, compact && styles.smallTitle, { color: colors.text.primary }]}>
            {item.title}
          </Text>
          <Text style={[styles.description, { color: colors.text.secondary }]}>{item.description}</Text>
        </View>
      </Animated.View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  scroll: { flexGrow: 1, justifyContent: 'center', alignItems: 'center', paddingVertical: 12 },
  page: { width: '100%', maxWidth: ONBOARDING_LAYOUT.maxWidth },
  wide: { flexDirection: 'row', alignItems: 'center', maxWidth: ONBOARDING_LAYOUT.wideMaxWidth },
  column: { flex: 1 },
  copy: { gap: 9 },
  tag: { fontWeight: '800', fontSize: 12, letterSpacing: 1.6 },
  title: { fontWeight: '800', fontSize: 36, lineHeight: 40, letterSpacing: -1.2 },
  smallTitle: { fontSize: 30, lineHeight: 34 },
  description: { fontSize: 16, lineHeight: 23, maxWidth: 390 },
});
