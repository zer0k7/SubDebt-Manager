import React from 'react';
import { View, Text, StyleSheet } from 'react-native';
import Svg, {
  Rect,
  Path,
  Circle,
  Defs,
  LinearGradient as SvgLinearGradient,
  Stop,
  Text as SvgText,
} from 'react-native-svg';
import { CardNetwork } from '../../constants/wallet';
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
  if (network === 'mastercard') {
    return (
      <View style={markStyles.mcWrap}>
        <Svg width={44} height={26} viewBox="0 0 44 26">
          <Circle cx="15" cy="13" r="10.5" fill="#EB001B" />
          <Circle cx="29" cy="13" r="10.5" fill="#F79E1B" fillOpacity="0.92" />
          <Path
            d="M22 4.9C24.5 6.9 26 9.8 26 13C26 16.2 24.5 19.1 22 21.1C19.5 19.1 18 16.2 18 13C18 9.8 19.5 6.9 22 4.9Z"
            fill="#FF5F00"
          />
        </Svg>
        <Text
          style={[
            markStyles.mcText,
            { color: isLightSurface ? '#334155' : 'rgba(255,255,255,0.85)' },
          ]}
        >
          mastercard
        </Text>
      </View>
    );
  }

  if (network === 'visa') {
    return (
      <Svg width={64} height={22} viewBox="0 0 64 22">
        <SvgText
          x="32"
          y="18"
          textAnchor="middle"
          fontSize="19"
          fontWeight="900"
          fontStyle="italic"
          letterSpacing="-0.8"
          fill={isLightSurface ? '#1A1F71' : '#FFFFFF'}
        >
          VISA
        </SvgText>
      </Svg>
    );
  }

  if (network === 'rupay') {
    return (
      <View style={markStyles.rupayRow}>
        <Text
          style={[
            markStyles.rupayText,
            { color: isLightSurface ? '#1E293B' : '#FFFFFF' },
          ]}
        >
          RuPay
        </Text>
        <Svg width={14} height={14} viewBox="0 0 16 16">
          <Path d="M2 2 L11 8 L2 14 Z" fill="#F47920" />
          <Path d="M6 2 L15 8 L6 14 Z" fill="#008C45" fillOpacity="0.92" />
        </Svg>
      </View>
    );
  }

  if (network === 'amex') {
    return (
      <View style={markStyles.amexBadge}>
        <Text style={markStyles.amexText}>AMEX</Text>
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
  mcWrap: {
    alignItems: 'center',
  },
  mcText: {
    fontSize: 8.5,
    fontWeight: '700',
    letterSpacing: 0.2,
    marginTop: -2,
  },
  rupayRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 2,
  },
  rupayText: {
    fontSize: 15,
    fontWeight: '900',
    fontStyle: 'italic',
    letterSpacing: 0.2,
  },
  amexBadge: {
    backgroundColor: '#006FCF',
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 5,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.45)',
  },
  amexText: {
    color: '#FFFFFF',
    fontSize: 10.5,
    fontWeight: '900',
    letterSpacing: 1,
  },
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
