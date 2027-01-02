import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { subscriptionLogos } from '../constants/brandAssets';
import { fullBleedBrands, subscriptionBrands } from '../constants/subscriptionIconMap';
import { getSubscriptionIcon } from '../utils/subscriptionIcons';
import { getContrastInk } from '../utils/homeFormat';
import { BrandMark } from './BrandMark';

interface SubscriptionIconProps {
  name: string;
  iconKey?: string;
  size?: number;
}

export function SubscriptionIcon({ name, iconKey, size = 44 }: SubscriptionIconProps) {
  const result = getSubscriptionIcon(name, iconKey);
  if (result.type === 'brand') {
    const key = result.iconKey;
    return (
      <BrandMark
        source={subscriptionLogos[key]}
        size={size}
        label={subscriptionBrands[key][0]}
        fullBleed={fullBleedBrands.has(key)}
      />
    );
  }

  return (
    <View style={[styles.fallback, { width: size, height: size, borderRadius: size * 0.27, backgroundColor: result.color }]}>
      <Text style={[styles.letter, { fontSize: size * 0.42, color: getContrastInk(result.color) }]}>
        {result.letter}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  fallback: { alignItems: 'center', justifyContent: 'center' },
  letter: { fontWeight: '700' },
});
