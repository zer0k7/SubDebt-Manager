import React from 'react';
import { Image, StyleSheet, View } from 'react-native';
import Svg, { Circle, G, Path, Rect } from 'react-native-svg';
import { launchColors as ink } from '../constants/colors';
import { OnboardingSlide } from '../constants/onboarding';

function Calendar() {
  return (
    <G>
      <Rect x={96} y={44} width={128} height={116} rx={18} fill={ink.paper} />
      <Path d="M96 78V62Q96 44 114 44H206Q224 44 224 62V78Z" fill={ink.orange} />
      <Path d="M126 38V56M194 38V56" stroke={ink.gold} strokeWidth={9} strokeLinecap="round" />
      {[94, 118, 142].map(y => (
        <G key={y}>
          {[118, 146, 174, 202].map(x => (
            <Circle key={x} cx={x} cy={y} r={5} fill={ink.teal} opacity={0.35} />
          ))}
        </G>
      ))}
      <Circle cx={174} cy={118} r={12} fill={ink.teal} />
      <Path d="M169 118L173 122L180 114" stroke={ink.paper} strokeWidth={3} fill="none" strokeLinecap="round" />
    </G>
  );
}

function Ledger() {
  return (
    <G>
      {[false, true].map(reverse => (
        <G key={String(reverse)} transform={reverse ? 'translate(95 106)' : 'translate(65 43)'}>
          <Rect width={160} height={52} rx={16} fill={reverse ? ink.mint : ink.paper} />
          <Circle cx={26} cy={26} r={17} fill={reverse ? ink.teal : ink.orange} />
          <Circle cx={26} cy={21} r={5} fill={ink.paper} />
          <Path d="M16 35Q17 28 26 28Q35 28 36 35Z" fill={ink.paper} />
          <Path d="M56 21H98M56 32H83" stroke={ink.teal} strokeWidth={5} strokeLinecap="round" />
          <Path d={reverse ? 'M140 18L124 34M124 21V34H137' : 'M124 34L140 18M127 18H140V31'}
            stroke={ink.pine} strokeWidth={3} fill="none" strokeLinecap="round" strokeLinejoin="round" />
        </G>
      ))}
    </G>
  );
}

function Lock() {
  return (
    <G>
      <Path d="M128 86V68A32 32 0 0 1 192 68V86" stroke={ink.mint} strokeWidth={14} fill="none" />
      <Rect x={108} y={74} width={104} height={86} rx={20} fill={ink.paper} />
      <Circle cx={160} cy={117} r={25} fill={ink.teal} />
      <Path d="M149 117L157 125L172 109" fill="none" stroke={ink.mint} strokeWidth={6} strokeLinecap="round" strokeLinejoin="round" />
    </G>
  );
}

export function OnboardingArt({ scene, height }: { scene: OnboardingSlide['id']; height: number }) {
  return (
    <View style={[styles.art, { height }]} importantForAccessibility="no-hide-descendants" accessibilityElementsHidden>
      <Svg width="100%" height="100%" viewBox="0 0 320 200">
        {[83, 111, 139, 167].map(r => (
          <Circle key={r} cx={160} cy={100} r={r} fill="none" stroke={ink.line} />
        ))}
        <Path d="M-48 175L30 115L61 138L123 80L177 114L252 56L282 78L368 12"
          stroke={ink.teal} strokeWidth={2} strokeDasharray="5 5" fill="none" />
        <Circle cx={61} cy={138} r={6} fill={ink.mint} />
        <Circle cx={252} cy={56} r={6} fill={ink.orange} />
        <Circle cx={81} cy={46} r={3} fill={ink.gold} />
        <Circle cx={245} cy={163} r={3} fill={ink.mint} />
        {scene === 'calendar' && <Calendar />}
        {scene === 'ledger' && <Ledger />}
        {scene === 'lock' && <Lock />}
      </Svg>
      {scene === 'overview' && (
        <Image style={styles.wallet} source={require('../assets/launch-wallet.png')} resizeMode="contain" fadeDuration={0} />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  art: {
    width: '100%',
    backgroundColor: ink.pine,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: 28,
    overflow: 'hidden',
  },
  wallet: { position: 'absolute', width: '60%', height: '74%' },
});
