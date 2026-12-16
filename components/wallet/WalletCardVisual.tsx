import React from 'react';
import {
  View,
  Text,
  StyleSheet,
  TouchableOpacity,
  useWindowDimensions,
  StyleProp,
  ViewStyle,
} from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  WalletItem,
  WALLET_CARD_THEMES,
  CARD_NETWORK_LABELS,
  getWalletCategoryMeta,
} from '../../constants/wallet';
import { formatCardNumberDisplay, maskCardOrIdValue } from '../../utils/walletHelpers';
import { BankLogo } from '../banks/BankLogo';

interface WalletCardVisualProps {
  item: WalletItem;
  revealed?: boolean;
  onToggleReveal?: () => void;
  onPress?: () => void;
  compact?: boolean;
  hideActions?: boolean;
  style?: StyleProp<ViewStyle>;
}

export const WalletCardVisual: React.FC<WalletCardVisualProps> = ({
  item,
  revealed = false,
  onToggleReveal,
  onPress,
  compact = false,
  hideActions = false,
  style,
}) => {
  const { width: windowWidth } = useWindowDimensions();
  const isNarrow = windowWidth < 370;
  const meta = getWalletCategoryMeta(item.category);
  const theme =
    WALLET_CARD_THEMES.find((t) => t.id === item.cardThemeColor || t.primary === item.cardThemeColor) ||
    WALLET_CARD_THEMES[0];

  const networkLabel = item.network ? CARD_NETWORK_LABELS[item.network] : meta.shortLabel.toUpperCase();
  const formattedNumber = item.cardNumber
    ? revealed
      ? meta.isPaymentCard
        ? formatCardNumberDisplay(item.cardNumber, item.network)
        : item.cardNumber
      : maskCardOrIdValue(item.cardNumber, meta.isPaymentCard, item.network)
    : 'No Number Stored';

  const Container = onPress ? TouchableOpacity : View;

  return (
    <Container
      {...(onPress ? { onPress, activeOpacity: 0.9 } : {})}
      style={[styles.cardShadow, style]}
    >
      <LinearGradient
        colors={[theme.primary, theme.secondary]}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={[
          styles.cardSurface,
          compact && styles.cardSurfaceCompact,
          isNarrow && styles.cardSurfaceNarrow,
        ]}
      >
        <View style={styles.topGloss} pointerEvents="none" />

        <View style={styles.headerRow}>
          <View style={styles.issuerCluster}>
            {meta.isPaymentCard ? (
              <BankLogo name={item.issuerName} fallbackColor="rgba(255,255,255,0.22)" size={isNarrow ? 30 : 34} />
            ) : (
              <View style={styles.docBadge}>
                <Ionicons name={meta.icon as any} size={isNarrow ? 16 : 18} color="#FFFFFF" />
              </View>
            )}
            <View style={styles.issuerTextWrap}>
              <Text style={styles.issuerText} numberOfLines={1}>
                {item.issuerName || meta.label}
              </Text>
              <Text style={styles.cardLabelText} numberOfLines={1}>
                {item.label || meta.label}
              </Text>
            </View>
          </View>

          <View style={styles.rightHeader}>
            <View style={styles.categoryPill}>
              <Text style={styles.categoryPillText} numberOfLines={1}>
                {meta.shortLabel.toUpperCase()}
              </Text>
            </View>
            {!hideActions && onToggleReveal && (
              <TouchableOpacity
                onPress={(e) => {
                  e.stopPropagation?.();
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  onToggleReveal();
                }}
                style={styles.eyeBtn}
                hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
              >
                <Ionicons
                  name={revealed ? 'eye-off-outline' : 'eye-outline'}
                  size={16}
                  color="#FFFFFF"
                />
              </TouchableOpacity>
            )}
          </View>
        </View>

        <View style={styles.middleRow}>
          {meta.isPaymentCard ? (
            <View style={styles.chipRow}>
              <View style={styles.emvChip}>
                <View style={styles.chipLineH} />
                <View style={styles.chipLineV} />
              </View>
              <Ionicons name="wifi-outline" size={16} color="rgba(255,255,255,0.65)" style={styles.contactlessIcon} />
            </View>
          ) : null}

          <Text
            style={[
              styles.numberText,
              compact && styles.numberTextCompact,
              isNarrow && styles.numberTextNarrow,
            ]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.65}
          >
            {formattedNumber}
          </Text>
        </View>

        <View style={styles.footerRow}>
          <View style={styles.holderWrap}>
            <Text style={styles.metaLabel}>HOLDER</Text>
            <Text style={styles.metaValue} numberOfLines={1}>
              {item.holderName || 'Personal Vault'}
            </Text>
          </View>

          {item.expiryDate ? (
            <View style={styles.expiryWrap}>
              <Text style={styles.metaLabel}>VALID THRU</Text>
              <Text style={styles.metaValue} numberOfLines={1}>
                {item.expiryDate}
              </Text>
            </View>
          ) : null}

          <View style={styles.networkWrap}>
            <Text style={styles.networkText} numberOfLines={1}>
              {networkLabel}
            </Text>
          </View>
        </View>
      </LinearGradient>
    </Container>
  );
};

const styles = StyleSheet.create({
  cardShadow: {
    borderRadius: 22,
    shadowColor: '#000000',
    shadowOffset: { width: 0, height: 8 },
    shadowOpacity: 0.28,
    shadowRadius: 14,
    elevation: 8,
  },
  cardSurface: {
    borderRadius: 22,
    padding: 18,
    minHeight: 188,
    justifyContent: 'space-between',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.18)',
    overflow: 'hidden',
  },
  cardSurfaceCompact: {
    minHeight: 164,
    padding: 15,
  },
  cardSurfaceNarrow: {
    padding: 15,
    minHeight: 172,
  },
  topGloss: {
    position: 'absolute',
    top: -60,
    right: -40,
    width: 190,
    height: 190,
    borderRadius: 95,
    backgroundColor: 'rgba(255, 255, 255, 0.08)',
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  issuerCluster: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    flex: 1,
    minWidth: 0,
  },
  docBadge: {
    width: 34,
    height: 34,
    borderRadius: 11,
    backgroundColor: 'rgba(255, 255, 255, 0.18)',
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.28)',
    flexShrink: 0,
  },
  issuerTextWrap: {
    flex: 1,
    minWidth: 0,
  },
  issuerText: {
    color: 'rgba(255, 255, 255, 0.78)',
    fontSize: 11,
    fontWeight: '700',
    letterSpacing: 0.4,
    textTransform: 'uppercase',
  },
  cardLabelText: {
    color: '#FFFFFF',
    fontSize: 15.5,
    fontWeight: '800',
    letterSpacing: -0.2,
    marginTop: 1,
  },
  rightHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flexShrink: 0,
  },
  categoryPill: {
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 8,
    backgroundColor: 'rgba(255, 255, 255, 0.16)',
    borderWidth: 0.5,
    borderColor: 'rgba(255, 255, 255, 0.25)',
  },
  categoryPillText: {
    color: '#FFFFFF',
    fontSize: 9.5,
    fontWeight: '800',
    letterSpacing: 0.6,
  },
  eyeBtn: {
    width: 30,
    height: 30,
    borderRadius: 15,
    backgroundColor: 'rgba(0, 0, 0, 0.25)',
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 0.5,
    borderColor: 'rgba(255, 255, 255, 0.2)',
  },
  middleRow: {
    marginVertical: 12,
    gap: 8,
  },
  chipRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  emvChip: {
    width: 36,
    height: 26,
    borderRadius: 6,
    backgroundColor: '#E2C068',
    borderWidth: 0.8,
    borderColor: 'rgba(255, 255, 255, 0.4)',
    overflow: 'hidden',
    justifyContent: 'center',
    alignItems: 'center',
  },
  chipLineH: {
    position: 'absolute',
    width: '100%',
    height: 1,
    backgroundColor: 'rgba(120, 80, 10, 0.35)',
  },
  chipLineV: {
    position: 'absolute',
    height: '100%',
    width: 1,
    backgroundColor: 'rgba(120, 80, 10, 0.35)',
  },
  contactlessIcon: {
    transform: [{ rotate: '90deg' }],
  },
  numberText: {
    color: '#FFFFFF',
    fontSize: 20,
    fontWeight: '800',
    letterSpacing: 1.8,
    fontVariant: ['tabular-nums'],
  },
  numberTextCompact: {
    fontSize: 18,
    letterSpacing: 1.4,
  },
  numberTextNarrow: {
    fontSize: 17.5,
    letterSpacing: 1.2,
  },
  footerRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    justifyContent: 'space-between',
    gap: 12,
  },
  holderWrap: {
    flex: 1,
    minWidth: 0,
  },
  expiryWrap: {
    flexShrink: 0,
  },
  networkWrap: {
    flexShrink: 0,
    alignItems: 'flex-end',
  },
  metaLabel: {
    color: 'rgba(255, 255, 255, 0.62)',
    fontSize: 9,
    fontWeight: '700',
    letterSpacing: 0.8,
    marginBottom: 2,
  },
  metaValue: {
    color: '#FFFFFF',
    fontSize: 12.5,
    fontWeight: '700',
  },
  networkText: {
    color: '#FFFFFF',
    fontSize: 13,
    fontWeight: '900',
    letterSpacing: 1,
    fontStyle: 'italic',
  },
});
