import React from 'react';
import { Image, View, Text, StyleSheet } from 'react-native';
import Svg, {
  Rect,
  Path,
  Defs,
  LinearGradient as SvgLinearGradient,
  Stop,
} from 'react-native-svg';
import { networkLogos } from '../../constants/brandAssets';
import { lightColors } from '../../constants/colors';
import { CARD_NETWORK_LABELS, CardNetwork } from '../../constants/wallet';
import { EmvChipFinish } from '../../constants/walletCardThemes';

interface EmvChipProps {
  finish?: EmvChipFinish;
  width?: number;
}

export const EmvChipSvg: React.FC<EmvChipProps> = ({ finish = 'gold', width = 40 }) => {
  const height = Math.round(width * 0.72);
  const stops =
    finish === 'silver' || finish === 'platinum'
      ? ['#F1F5F9', '#CBD5E1', '#94A3B8']
      : ['#FCE7A2', '#E2B44F', '#B68324'];
  const lineStroke = finish === 'gold' ? 'rgba(113, 63, 18, 0.45)' : 'rgba(51, 65, 85, 0.45)';

  return (
    <Svg width={width} height={height} viewBox="0 0 40 29">
      <Defs>
        <SvgLinearGradient id={`chip-${finish}`} x1="0%" y1="0%" x2="100%" y2="100%">
          <Stop offset="0%" stopColor={stops[0]} />
          <Stop offset="55%" stopColor={stops[1]} />
          <Stop offset="100%" stopColor={stops[2]} />
        </SvgLinearGradient>
      </Defs>
      <Rect
        x="0.5"
        y="0.5"
        width="39"
        height="28"
        rx="5"
        fill={`url(#chip-${finish})`}
        stroke={finish === 'gold' ? 'rgba(255,255,255,0.4)' : 'rgba(100,116,139,0.4)'}
        strokeWidth="0.9"
      />
      <Path d="M0.5 10 H14 M26 10 H39.5 M0.5 19 H14 M26 19 H39.5" stroke={lineStroke} strokeWidth="0.95" />
      <Path d="M14 0.5 V28.5 M26 0.5 V28.5" stroke={lineStroke} strokeWidth="0.95" />
      <Rect
        x="14"
        y="7.5"
        width="12"
        height="14"
        rx="3"
        fill="none"
        stroke={lineStroke}
        strokeWidth="0.95"
      />
    </Svg>
  );
};

interface ContactlessSvgProps {
  color?: string;
  size?: number;
}

export const ContactlessSvg: React.FC<ContactlessSvgProps> = ({
  color = 'rgba(255,255,255,0.8)',
  size = 18,
}) => (
  <Svg width={size} height={size} viewBox="0 0 24 24" fill="none">
    <Path
      d="M7.5 15.5C8.5 13.5 8.5 10.5 7.5 8.5"
      stroke={color}
      strokeWidth="1.9"
      strokeLinecap="round"
    />
    <Path
      d="M11 17.5C12.7 14.3 12.7 9.7 11 6.5"
      stroke={color}
      strokeWidth="1.9"
      strokeLinecap="round"
    />
    <Path
      d="M14.5 19.5C16.8 15 16.8 9 14.5 4.5"
      stroke={color}
      strokeWidth="1.9"
      strokeLinecap="round"
    />
    <Path
      d="M18 21C20.8 15.5 20.8 8.5 18 3"
      stroke={color}
      strokeWidth="1.9"
      strokeLinecap="round"
    />
  </Svg>
);

interface CardNetworkMarkProps {
  network?: CardNetwork;
  isLightSurface?: boolean;
  fallbackLabel?: string;
}

export const CardNetworkMark: React.FC<CardNetworkMarkProps> = ({
  network = 'other',
  isLightSurface = false,
  fallbackLabel = 'CARD',
}) => {
  if (network !== 'other' && Object.prototype.hasOwnProperty.call(networkLogos, network)) {
    const wide = network === 'visa' || network === 'rupay' || network === 'discover' || network === 'diners';
    return (
      <View style={[markStyles.network, wide && markStyles.wide]}>
        <Image
          accessibilityLabel={CARD_NETWORK_LABELS[network]}
          source={networkLogos[network]}
          style={markStyles.image}
          resizeMode="contain"
          fadeDuration={0}
        />
      </View>
    );
  }

  return (
    <View
      style={[
        markStyles.fallbackPill,
        {
          backgroundColor: isLightSurface ? 'rgba(15,23,42,0.08)' : 'rgba(255,255,255,0.12)',
          borderColor: isLightSurface ? 'rgba(15,23,42,0.16)' : 'rgba(255,255,255,0.2)',
        },
      ]}
    >
      <Text
        style={[
          markStyles.fallbackText,
          { color: isLightSurface ? '#1E293B' : '#FFFFFF' },
        ]}
      >
        {network !== 'other' ? network.toUpperCase() : fallbackLabel}
      </Text>
    </View>
  );
};

const markStyles = StyleSheet.create({
  network: {
    backgroundColor: lightColors.background.primary,
    width: 46,
    height: 30,
    paddingVertical: 3,
    paddingHorizontal: 5,
    borderRadius: 6,
  },
  wide: { width: 66 },
  image: { width: '100%', height: '100%' },
  fallbackPill: {
    paddingHorizontal: 9,
    paddingVertical: 4,
    borderRadius: 6,
    borderWidth: 1,
  },
  fallbackText: {
    fontSize: 10.5,
    fontWeight: '800',
    letterSpacing: 0.9,
  },
});
