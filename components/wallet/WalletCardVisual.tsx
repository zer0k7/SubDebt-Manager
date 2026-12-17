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
import { WalletItem, CARD_NETWORK_LABELS, getWalletCategoryMeta } from '../../constants/wallet';
import { resolveWalletCardDesign } from '../../constants/walletCardThemes';
import { formatCardNumberDisplay, maskCardOrIdValue } from '../../utils/walletHelpers';
import { BankLogo } from '../banks/BankLogo';
import { EmvChipSvg, ContactlessSvg, CardNetworkMark } from './CardNetworkMark';

interface WalletCardVisualProps {
  item: WalletItem;
  revealed?: boolean;
  onToggleReveal?: () => void;
  onPress?: () => void;
  compact?: boolean;
  hideActions?: boolean;
  side?: 'front' | 'back';
  includeSecretsFooter?: boolean;
  style?: StyleProp<ViewStyle>;
}

export const WalletCardVisual: React.FC<WalletCardVisualProps> = ({
  item,
  revealed = false,
  onToggleReveal,
  onPress,
  compact = false,
  hideActions = false,
  side = 'front',
  includeSecretsFooter = false,
  style,
}) => {
  const { width: windowWidth } = useWindowDimensions();
  const isNarrow = windowWidth < 370;
  const meta = getWalletCategoryMeta(item.category);
  const design = resolveWalletCardDesign(item.issuerName, item.cardThemeColor, meta.isPaymentCard);

  const formattedNumber = item.cardNumber
    ? revealed
      ? meta.isPaymentCard
        ? formatCardNumberDisplay(item.cardNumber, item.network)
        : item.cardNumber
      : maskCardOrIdValue(item.cardNumber, meta.isPaymentCard, item.network)
    : 'No Number Stored';

  const maskedSecret = (val?: string, minDots = 3) => {
    if (!val) return '';
    return revealed ? val : '•'.repeat(Math.max(minDots, val.length));
  };

  const hasSecretsToAppend =
    includeSecretsFooter &&
    revealed &&
    Boolean(item.cvv || item.atmPin || item.secondarySecret);

  const Container = onPress ? TouchableOpacity : View;
  const isSplitBand = design.pattern === 'split_band' && !!design.bandGradient;

  if (side === 'back') {
    return (
      <Container
        {...(onPress ? { onPress, activeOpacity: 0.9 } : {})}
        style={[styles.cardShadow, style]}
      >
        <LinearGradient
          colors={design.gradient}
          start={{ x: 0, y: 0 }}
          end={{ x: 1, y: 1 }}
          style={[
            styles.cardSurface,
            styles.backSurface,
            compact && styles.cardSurfaceCompact,
            { borderColor: design.borderColor },
          ]}
        >
          <View style={styles.magStripe} />

          <View style={styles.backContent}>
            <View style={styles.signatureRow}>
              <View style={styles.signatureStrip}>
                <Text style={styles.signatureIssuer} numberOfLines={1}>
                  {item.holderName || item.issuerName}
                </Text>
              </View>
              <View style={styles.cvvBox}>
                <Text style={styles.cvvMiniLabel}>CVV</Text>
                <Text style={styles.cvvDigits}>
                  {item.cvv ? maskedSecret(item.cvv, 3) : 'N/A'}
                </Text>
              </View>
            </View>

            <View style={styles.backBottomRow}>
              <View style={styles.backSecretsRow}>
                {item.atmPin ? (
                  <View
                    style={[
                      styles.backSecretChip,
                      design.isLightSurface && styles.backSecretChipLight,
                    ]}
                  >
                    <Text style={[styles.backSecretLabel, { color: design.mutedTextColor }]}>
                      PIN
                    </Text>
                    <Text style={[styles.backSecretValue, { color: design.textColor }]}>
                      {maskedSecret(item.atmPin, 4)}
                    </Text>
                  </View>
                ) : null}

                {item.secondarySecret ? (
                  <View
                    style={[
                      styles.backSecretChip,
                      design.isLightSurface && styles.backSecretChipLight,
                    ]}
                  >
                    <Text style={[styles.backSecretLabel, { color: design.mutedTextColor }]}>
                      {(item.secondarySecretLabel || 'EXTRA').toUpperCase()}
                    </Text>
                    <Text style={[styles.backSecretValue, { color: design.textColor }]}>
                      {maskedSecret(item.secondarySecret, 4)}
                    </Text>
                  </View>
                ) : null}
              </View>

              <CardNetworkMark
                network={item.network}
                isLightSurface={design.isLightSurface}
                fallbackLabel={
                  item.network ? CARD_NETWORK_LABELS[item.network] : meta.shortLabel.toUpperCase()
                }
              />
            </View>
          </View>
        </LinearGradient>
      </Container>
    );
  }

  return (
    <Container
      {...(onPress ? { onPress, activeOpacity: 0.9 } : {})}
      style={[styles.cardShadow, style]}
    >
      <LinearGradient
        colors={design.gradient}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={[
          styles.cardSurface,
          compact && styles.cardSurfaceCompact,
          { borderColor: design.borderColor },
        ]}
      >
        {isSplitBand && design.bandGradient ? (
          <LinearGradient
            colors={design.bandGradient}
            start={{ x: 0, y: 0 }}
            end={{ x: 1, y: 0 }}
            style={styles.splitTopBand}
          >
            <View style={styles.splitBandLeft}>
              <ContactlessSvg color="rgba(255,255,255,0.9)" size={17} />
              <Text style={styles.splitBandTier} numberOfLines={1}>
                {item.label || meta.label}
              </Text>
            </View>
            <View style={styles.splitBandRight}>
              <BankLogo
                name={item.issuerName}
                fallbackColor="rgba(255,255,255,0.18)"
                size={24}
              />
              <Text style={styles.splitBandIssuer} numberOfLines={1}>
                {item.issuerName || meta.label}
              </Text>
            </View>
          </LinearGradient>
        ) : (
          <>
            {design.pattern === 'orbital_arc' && (
              <>
                <View style={styles.orbitalCircleLarge} pointerEvents="none" />
                <View style={styles.orbitalCircleInner} pointerEvents="none" />
              </>
            )}
            {design.pattern === 'diagonal_sheen' && (
              <View
                style={[styles.diagonalStripe, { backgroundColor: `${design.accentColor}22` }]}
                pointerEvents="none"
              />
            )}
            {design.pattern === 'satin_glow' && (
              <View
                style={[styles.satinHighlight, { backgroundColor: `${design.accentColor}24` }]}
                pointerEvents="none"
              />
            )}
          </>
        )}

        <View style={[styles.cardBody, isSplitBand && styles.cardBodySplit]}>
          {!isSplitBand && (
            <View style={styles.headerRow}>
              <View style={styles.headerLeftCol}>
                <Text style={[styles.tierText, { color: design.textColor }]} numberOfLines={1}>
                  {item.label || meta.label}
                </Text>
                <Text style={[styles.subTierText, { color: design.mutedTextColor }]} numberOfLines={1}>
                  {meta.label}
                </Text>
              </View>

              <View style={styles.headerRightCol}>
                {meta.isPaymentCard ? (
                  <View style={styles.issuerWordmarkRow}>
                    <BankLogo
                      name={item.issuerName}
                      fallbackColor="rgba(255,255,255,0.14)"
                      size={isNarrow ? 24 : 26}
                    />
                    <Text style={[styles.issuerWordmark, { color: design.textColor }]} numberOfLines={1}>
                      {item.issuerName || meta.label}
                    </Text>
                  </View>
                ) : (
                  <View
                    style={[
                      styles.docIconWrap,
                      design.isLightSurface && { backgroundColor: 'rgba(15,23,42,0.08)' },
                    ]}
                  >
                    <Ionicons
                      name={meta.icon as any}
                      size={16}
                      color={design.textColor}
                    />
                    <Text style={[styles.issuerWordmark, { color: design.textColor }]} numberOfLines={1}>
                      {item.issuerName}
                    </Text>
                  </View>
                )}

                {!hideActions && onToggleReveal && (
                  <TouchableOpacity
                    onPress={(e) => {
                      e.stopPropagation?.();
                      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                      onToggleReveal();
                    }}
                    style={[
                      styles.eyeBtn,
                      design.isLightSurface && styles.eyeBtnLight,
                    ]}
                    hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
                  >
                    <Ionicons
                      name={revealed ? 'eye-off-outline' : 'eye-outline'}
                      size={15}
                      color={design.textColor}
                    />
                  </TouchableOpacity>
                )}
              </View>
            </View>
          )}

          <View style={[styles.chipLineRow, isSplitBand && styles.chipLineRowSplit]}>
            {meta.isPaymentCard ? (
              <View style={styles.chipCluster}>
                <EmvChipSvg finish={design.chipFinish} width={isNarrow ? 34 : 38} />
                {!isSplitBand && (
                  <ContactlessSvg
                    color={design.isLightSurface ? 'rgba(15,23,42,0.45)' : 'rgba(255,255,255,0.65)'}
                    size={17}
                  />
                )}
              </View>
            ) : (
              <View style={styles.chipCluster}>
                <View
                  style={[
                    styles.docPill,
                    {
                      backgroundColor: design.isLightSurface
                        ? 'rgba(15,23,42,0.08)'
                        : 'rgba(255,255,255,0.12)',
                    },
                  ]}
                >
                  <Text style={[styles.docPillText, { color: design.secondaryTextColor }]}>
                    {meta.shortLabel.toUpperCase()}
                  </Text>
                </View>
              </View>
            )}

            {isSplitBand && !hideActions && onToggleReveal && (
              <TouchableOpacity
                onPress={(e) => {
                  e.stopPropagation?.();
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  onToggleReveal();
                }}
                style={[styles.eyeBtn, styles.eyeBtnLight]}
                hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
              >
                <Ionicons
                  name={revealed ? 'eye-off-outline' : 'eye-outline'}
                  size={15}
                  color={design.textColor}
                />
              </TouchableOpacity>
            )}
          </View>

          <Text
            style={[
              styles.numberText,
              { color: design.textColor },
              compact && styles.numberTextCompact,
              isNarrow && styles.numberTextNarrow,
            ]}
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.62}
          >
            {formattedNumber}
          </Text>

          <View style={styles.footerRow}>
            <View style={styles.holderWrap}>
              <Text style={[styles.metaLabel, { color: design.mutedTextColor }]}>HOLDER</Text>
              <Text style={[styles.metaValue, { color: design.textColor }]} numberOfLines={1}>
                {item.holderName || 'Personal Vault'}
              </Text>
            </View>

            {item.expiryDate ? (
              <View style={styles.expiryWrap}>
                <Text style={[styles.metaLabel, { color: design.mutedTextColor }]}>VALID THRU</Text>
                <Text style={[styles.metaValue, { color: design.textColor }]} numberOfLines={1}>
                  {item.expiryDate}
                </Text>
              </View>
            ) : null}

            <View style={styles.networkWrap}>
              <CardNetworkMark
                network={item.network}
                isLightSurface={design.isLightSurface}
                fallbackLabel={
                  item.network ? CARD_NETWORK_LABELS[item.network] : meta.shortLabel.toUpperCase()
                }
              />
            </View>
          </View>
        </View>

        {hasSecretsToAppend ? (
          <View
            style={[
              styles.secretsStrip,
              design.isLightSurface ? styles.secretsStripLight : styles.secretsStripDark,
            ]}
          >
            {item.cvv ? (
              <View style={styles.secretInlineItem}>
                <Text style={[styles.secretInlineLabel, { color: design.mutedTextColor }]}>
                  CVV
                </Text>
                <Text style={[styles.secretInlineVal, { color: design.textColor }]}>
                  {item.cvv}
                </Text>
              </View>
            ) : null}
            {item.atmPin ? (
              <View style={styles.secretInlineItem}>
                <Text style={[styles.secretInlineLabel, { color: design.mutedTextColor }]}>
                  ATM PIN
                </Text>
                <Text style={[styles.secretInlineVal, { color: design.textColor }]}>
                  {item.atmPin}
                </Text>
              </View>
            ) : null}
            {item.secondarySecret ? (
              <View style={styles.secretInlineItem}>
                <Text style={[styles.secretInlineLabel, { color: design.mutedTextColor }]}>
                  {(item.secondarySecretLabel || 'PIN').toUpperCase()}
                </Text>
                <Text style={[styles.secretInlineVal, { color: design.textColor }]}>
                  {item.secondarySecret}
                </Text>
              </View>
            ) : null}
          </View>
        ) : null}
      </LinearGradient>
    </Container>
  );
};

const styles = StyleSheet.create({
  cardShadow: {
    borderRadius: 20,
    shadowColor: '#000000',
    shadowOffset: { width: 0, height: 10 },
    shadowOpacity: 0.25,
    shadowRadius: 16,
    elevation: 9,
  },
  cardSurface: {
    borderRadius: 20,
    minHeight: 196,
    justifyContent: 'space-between',
    borderWidth: 1,
    overflow: 'hidden',
  },
  cardSurfaceCompact: {
    minHeight: 174,
  },
  backSurface: {
    paddingTop: 18,
    paddingBottom: 16,
  },
  splitTopBand: {
    height: 54,
    paddingHorizontal: 18,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  splitBandLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    flex: 1,
    marginRight: 8,
  },
  splitBandTier: {
    color: 'rgba(255,255,255,0.92)',
    fontSize: 12,
    fontWeight: '700',
    letterSpacing: 0.2,
  },
  splitBandRight: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    maxWidth: '52%',
  },
  splitBandIssuer: {
    color: '#FFFFFF',
    fontSize: 13.5,
    fontWeight: '800',
    letterSpacing: 0.2,
  },
  orbitalCircleLarge: {
    position: 'absolute',
    right: -52,
    top: -36,
    width: 190,
    height: 190,
    borderRadius: 95,
    backgroundColor: 'rgba(255,255,255,0.045)',
  },
  orbitalCircleInner: {
    position: 'absolute',
    right: -24,
    bottom: -70,
    width: 170,
    height: 170,
    borderRadius: 85,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.06)',
  },
  diagonalStripe: {
    position: 'absolute',
    right: -30,
    top: -40,
    width: 130,
    height: 290,
    transform: [{ rotate: '22deg' }],
  },
  satinHighlight: {
    position: 'absolute',
    left: -40,
    bottom: -60,
    width: 210,
    height: 210,
    borderRadius: 105,
  },
  cardBody: {
    flex: 1,
    padding: 18,
    justifyContent: 'space-between',
    gap: 10,
  },
  cardBodySplit: {
    paddingTop: 12,
    paddingBottom: 15,
    gap: 8,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    justifyContent: 'space-between',
    gap: 10,
  },
  headerLeftCol: {
    flex: 1,
    paddingRight: 4,
  },
  tierText: {
    fontSize: 13.5,
    fontWeight: '700',
    letterSpacing: 0.2,
  },
  subTierText: {
    fontSize: 10.5,
    fontWeight: '600',
    marginTop: 1,
  },
  headerRightCol: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    maxWidth: '58%',
  },
  issuerWordmarkRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  docIconWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 8,
    backgroundColor: 'rgba(255,255,255,0.12)',
  },
  issuerWordmark: {
    fontSize: 12.5,
    fontWeight: '800',
    letterSpacing: 0.3,
    flexShrink: 1,
  },
  eyeBtn: {
    width: 28,
    height: 28,
    borderRadius: 14,
    backgroundColor: 'rgba(255, 255, 255, 0.14)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  eyeBtnLight: {
    backgroundColor: 'rgba(15, 23, 42, 0.08)',
  },
  chipLineRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginTop: 2,
  },
  chipLineRowSplit: {
    marginTop: 0,
  },
  chipCluster: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 9,
  },
  docPill: {
    paddingHorizontal: 9,
    paddingVertical: 4,
    borderRadius: 6,
  },
  docPillText: {
    fontSize: 10,
    fontWeight: '800',
    letterSpacing: 0.9,
  },
  numberText: {
    fontSize: 20,
    fontWeight: '700',
    letterSpacing: 2.1,
    fontVariant: ['tabular-nums'],
    marginVertical: 2,
  },
  numberTextCompact: {
    fontSize: 18,
    letterSpacing: 1.7,
  },
  numberTextNarrow: {
    fontSize: 16.5,
    letterSpacing: 1.4,
  },
  footerRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    justifyContent: 'space-between',
    gap: 10,
  },
  holderWrap: {
    flex: 1.4,
  },
  expiryWrap: {
    flex: 0.85,
  },
  metaLabel: {
    fontSize: 8.5,
    fontWeight: '700',
    letterSpacing: 0.9,
    marginBottom: 2,
  },
  metaValue: {
    fontSize: 12.5,
    fontWeight: '700',
    letterSpacing: 0.4,
  },
  networkWrap: {
    alignItems: 'flex-end',
    justifyContent: 'flex-end',
  },
  secretsStrip: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 16,
    paddingHorizontal: 18,
    paddingVertical: 10,
    borderTopWidth: 1,
  },
  secretsStripDark: {
    backgroundColor: 'rgba(0, 0, 0, 0.28)',
    borderTopColor: 'rgba(255, 255, 255, 0.14)',
  },
  secretsStripLight: {
    backgroundColor: 'rgba(15, 23, 42, 0.05)',
    borderTopColor: 'rgba(15, 23, 42, 0.1)',
  },
  secretInlineItem: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  secretInlineLabel: {
    fontSize: 9.5,
    fontWeight: '800',
    letterSpacing: 0.8,
  },
  secretInlineVal: {
    fontSize: 13.5,
    fontWeight: '800',
    fontVariant: ['tabular-nums'],
    letterSpacing: 1,
  },
  magStripe: {
    height: 36,
    backgroundColor: '#0A0D12',
    width: '100%',
  },
  backContent: {
    flex: 1,
    paddingHorizontal: 18,
    paddingTop: 14,
    justifyContent: 'space-between',
    gap: 14,
  },
  signatureRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  signatureStrip: {
    flex: 1,
    height: 34,
    backgroundColor: 'rgba(241, 245, 249, 0.86)',
    borderRadius: 4,
    paddingHorizontal: 10,
    justifyContent: 'center',
  },
  signatureIssuer: {
    color: '#475569',
    fontSize: 11.5,
    fontWeight: '700',
    fontStyle: 'italic',
  },
  cvvBox: {
    width: 68,
    height: 34,
    backgroundColor: '#FFFFFF',
    borderRadius: 4,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: 'rgba(15,23,42,0.12)',
  },
  cvvMiniLabel: {
    fontSize: 7.5,
    fontWeight: '800',
    color: '#64748B',
    letterSpacing: 0.6,
  },
  cvvDigits: {
    fontSize: 13.5,
    fontWeight: '900',
    color: '#0F172A',
    fontVariant: ['tabular-nums'],
  },
  backBottomRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    justifyContent: 'space-between',
  },
  backSecretsRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    flex: 1,
  },
  backSecretChip: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 8,
    backgroundColor: 'rgba(255,255,255,0.12)',
  },
  backSecretChipLight: {
    backgroundColor: 'rgba(15,23,42,0.08)',
  },
  backSecretLabel: {
    fontSize: 8.5,
    fontWeight: '800',
    letterSpacing: 0.8,
  },
  backSecretValue: {
    fontSize: 13,
    fontWeight: '800',
    fontVariant: ['tabular-nums'],
  },
});
