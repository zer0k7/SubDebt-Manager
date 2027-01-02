import React from 'react';
import { StyleProp, View, ViewStyle } from 'react-native';
import { bankLogos } from '../../constants/brandAssets';
import { useTheme } from '../../hooks/useTheme';
import { BrandMark } from '../BrandMark';
import { matchBank } from './bankRegistry';
import { GenericBankLogo } from './logos/GenericBankLogo';

export interface BankLogoProps {
  name?: string;
  bankId?: string;
  size?: number;
  fallbackColor?: string;
  style?: StyleProp<ViewStyle>;
}

export function BankLogo({ name, bankId, size = 32, fallbackColor, style }: BankLogoProps) {
  const { colors } = useTheme();
  const id = bankId || (name && matchBank(name)?.id);
  const source = id && Object.prototype.hasOwnProperty.call(bankLogos, id)
    ? bankLogos[id as keyof typeof bankLogos]
    : undefined;

  return (
    <View style={[{ width: size, height: size, alignItems: 'center', justifyContent: 'center' }, style]}>
      {source ? (
        <BrandMark size={size} source={source} fullBleed={id === 'slice'} />
      ) : (
        <GenericBankLogo size={size} color={fallbackColor || colors.accent.primary} />
      )}
    </View>
  );
}
