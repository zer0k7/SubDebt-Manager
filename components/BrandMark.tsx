import React from 'react';
import { Image, ImageSourcePropType, StyleSheet, View } from 'react-native';
import { lightColors } from '../constants/colors';

interface BrandMarkProps {
  source: ImageSourcePropType;
  size: number;
  label?: string;
  fullBleed?: boolean;
}

export function BrandMark({ source, size, label, fullBleed }: BrandMarkProps) {
  const edge = fullBleed ? size : Math.round(size * 0.76);
  const radius = Math.round(size * 0.27);
  return (
    <View
      accessible={!!label}
      accessibilityLabel={label}
      accessibilityRole="image"
      style={[styles.tile, { width: size, height: size, borderRadius: radius }]}
    >
      <Image source={source} accessible={false} resizeMode="contain" fadeDuration={0} style={{ width: edge, height: edge }} />
      <View pointerEvents="none" style={[styles.stroke, { borderRadius: radius }]} />
    </View>
  );
}

const styles = StyleSheet.create({
  tile: {
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: lightColors.background.primary,
    overflow: 'hidden',
    flexShrink: 0,
  },
  stroke: {
    ...StyleSheet.absoluteFillObject,
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: lightColors.glass.cardBorder,
  },
});
