import React, { useState } from 'react';
import { Animated, FlatList, StyleSheet, Text, TouchableOpacity, useWindowDimensions, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { ONBOARDING_LAYOUT, ONBOARDING_SLIDES as SLIDES } from '../constants/onboarding';
import { OnboardingPage } from '../components/OnboardingPage';
import { useOnboarding } from '../hooks/useOnboarding';
import { useTheme } from '../hooks/useTheme';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';

export default function OnboardingScreen() {
  const { colors, isDark } = useTheme();
  const palette = getHomePalette(colors, isDark);
  const insets = useSafeAreaInsets();
  const { width, height } = useWindowDimensions();
  const [pageHeight, setPageHeight] = useState<number>();
  const {
    flatListRef, currentIndex, scrollX, pageWidth, finishOnboarding, handleNext, handleBack,
    handleMomentumEnd, handleScrollToIndexFailed, getItemLayout,
  } = useOnboarding(width);
  const sidePadding = Math.max(22, insets.left + 12, insets.right + 12);
  const maxWidth = width > height ? ONBOARDING_LAYOUT.wideMaxWidth : ONBOARDING_LAYOUT.maxWidth;
  const isLast = currentIndex === SLIDES.length - 1;
  const buttonColor = isDark ? palette.accent : colors.accent.primaryDark;
  const ink = getContrastInk(buttonColor);

  return (
    <View style={[styles.container, { backgroundColor: palette.bg, paddingTop: insets.top, paddingBottom: Math.max(16, insets.bottom + 8) }]}>
      <View style={{ paddingHorizontal: sidePadding }}>
        <View style={[styles.header, { maxWidth }]}>
          <Text style={[styles.brand, { color: colors.text.primary }]}>SubDebt</Text>
          {!isLast && (
            <TouchableOpacity onPress={finishOnboarding} style={styles.skip} accessibilityRole="button" accessibilityLabel="Skip onboarding">
              <Text style={[styles.skipText, { color: colors.text.secondary }]}>Skip</Text>
            </TouchableOpacity>
          )}
        </View>
      </View>
      <FlatList
        ref={flatListRef}
        data={SLIDES}
        renderItem={({ item, index }) => (
          <OnboardingPage
            item={item}
            index={index}
            width={pageWidth}
            height={pageHeight}
            active={index === currentIndex}
            sidePadding={sidePadding}
            scrollX={scrollX}
          />
        )}
        keyExtractor={item => item.id}
        horizontal
        pagingEnabled
        disableIntervalMomentum
        snapToInterval={pageWidth}
        decelerationRate="fast"
        showsHorizontalScrollIndicator={false}
        bounces={false}
        getItemLayout={getItemLayout}
        onScrollToIndexFailed={handleScrollToIndexFailed}
        onMomentumScrollEnd={handleMomentumEnd}
        onScroll={Animated.event([{ nativeEvent: { contentOffset: { x: scrollX } } }], { useNativeDriver: false })}
        scrollEventThrottle={16}
        onLayout={event => setPageHeight(event.nativeEvent.layout.height)}
        style={styles.list}
      />
      <View style={{ paddingHorizontal: sidePadding }}>
        <View style={[styles.footer, { maxWidth }]}>
          <View accessible accessibilityLabel={`Step ${currentIndex + 1} of ${SLIDES.length}`} style={styles.progress}>
            {SLIDES.map((slide, index) => (
              <View key={slide.id} style={[styles.segment, { backgroundColor: index <= currentIndex ? palette.accent : palette.accentStrong }]} />
            ))}
          </View>
          <View style={styles.actions}>
            {currentIndex > 0 && (
              <TouchableOpacity style={[styles.back, { backgroundColor: palette.surface, borderColor: palette.border }]}
                onPress={handleBack} accessibilityRole="button" accessibilityLabel="Previous slide">
                <Ionicons name="arrow-back" size={21} color={colors.text.primary} />
              </TouchableOpacity>
            )}
            <TouchableOpacity style={[styles.primary, { backgroundColor: buttonColor }]}
              onPress={handleNext} activeOpacity={0.82} accessibilityRole="button">
              <Text style={[styles.label, { color: ink }]}>{isLast ? 'Get started' : 'Continue'}</Text>
              <Ionicons name={isLast ? 'checkmark' : 'arrow-forward'} size={20} color={ink} />
            </TouchableOpacity>
          </View>
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  header: { width: '100%', alignSelf: 'center', minHeight: 56, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  brand: { fontSize: 21, fontWeight: '800', letterSpacing: -0.7 },
  skip: { minHeight: 48, minWidth: 48, justifyContent: 'center', alignItems: 'flex-end' },
  skipText: { fontSize: 15, fontWeight: '600' },
  list: { flex: 1 },
  footer: { width: '100%', alignSelf: 'center', paddingTop: 12, gap: 16 },
  progress: { flexDirection: 'row', gap: 6 },
  segment: { flex: 1, height: 4, borderRadius: 2 },
  actions: { flexDirection: 'row', gap: 12 },
  back: { width: 52, minHeight: 52, borderRadius: 18, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
  primary: { flex: 1, minHeight: 52, paddingVertical: 12, paddingHorizontal: 14, borderRadius: 18, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 10 },
  label: { flexShrink: 1, fontSize: 16, fontWeight: '700' },
});
