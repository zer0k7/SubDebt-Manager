import React, { useState, useCallback } from 'react';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TouchableOpacity,
  Image,
  Modal,
} from 'react-native';
import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../../hooks/useTheme';
import { useWallet } from '../../hooks/useWallet';
import { CARD_NETWORK_LABELS, getWalletCategoryMeta } from '../../constants/wallet';
import { formatCardNumberDisplay } from '../../utils/walletHelpers';
import { AmbientBackground } from '../../components/AmbientBackground';
import { AppPopup } from '../../components/AppPopup';
import { WalletCardVisual } from '../../components/wallet/WalletCardVisual';
import { WalletFieldRow } from '../../components/wallet/WalletFieldRow';
import { WalletShareSheet } from '../../components/wallet/WalletShareSheet';

export default function WalletCardDetailScreen() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { itemId } = useLocalSearchParams<{ itemId: string }>();
  const { items, refresh, deleteItem } = useWallet();

  const [globalRevealed, setGlobalRevealed] = useState(false);
  const [cardSide, setCardSide] = useState<'front' | 'back'>('front');
  const [showShareSheet, setShowShareSheet] = useState(false);
  const [showDeletePopup, setShowDeletePopup] = useState(false);
  const [zoomImageUri, setZoomImageUri] = useState<string | null>(null);

  useFocusEffect(
    useCallback(() => {
      refresh();
    }, [refresh])
  );

  const item = items.find((i) => i.id === itemId);

  if (!item) {
    return (
      <View style={[styles.container, { paddingTop: insets.top }]}>
        <AmbientBackground />
        <View style={styles.notFoundBox}>
          <Ionicons name="card-outline" size={44} color={colors.text.muted} />
          <Text style={styles.notFoundText}>Card or document not found</Text>
          <TouchableOpacity style={styles.backPill} onPress={() => router.back()}>
            <Text style={styles.backPillText}>Back to Wallet</Text>
          </TouchableOpacity>
        </View>
      </View>
    );
  }

  const meta = getWalletCategoryMeta(item.category);
  const formattedCardNumber = item.cardNumber
    ? meta.isPaymentCard
      ? formatCardNumberDisplay(item.cardNumber, item.network)
      : item.cardNumber
    : '';

  const handleConfirmDelete = async () => {
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    await deleteItem(item.id);
    setShowDeletePopup(false);
    router.back();
  };

  return (
    <View style={[styles.container, { paddingTop: insets.top }]}>
      <AmbientBackground />

      <View style={styles.topBar}>
        <TouchableOpacity style={styles.iconBtn} onPress={() => router.back()}>
          <Ionicons name="arrow-back" size={20} color={colors.text.primary} />
        </TouchableOpacity>

        <View style={styles.titleCol}>
          <Text style={styles.topTitle} numberOfLines={1}>
            {item.label}
          </Text>
          <Text style={styles.topSub} numberOfLines={1}>
            {meta.label} · {item.issuerName}
          </Text>
        </View>

        <View style={styles.topActions}>
          <TouchableOpacity
            style={[styles.iconBtn, globalRevealed && styles.iconBtnActive]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setGlobalRevealed((prev) => !prev);
            }}
          >
            <Ionicons
              name={globalRevealed ? 'eye-off-outline' : 'eye-outline'}
              size={18}
              color={globalRevealed ? colors.accent.blue : colors.text.primary}
            />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.iconBtn}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowShareSheet(true);
            }}
          >
            <Ionicons name="share-social-outline" size={18} color={colors.accent.blue} />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.iconBtn}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              router.push({
                pathname: '/modals/add-wallet-item',
                params: { itemId: item.id },
              });
            }}
          >
            <Ionicons name="pencil-outline" size={17} color={colors.text.primary} />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.iconBtn}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
              setShowDeletePopup(true);
            }}
          >
            <Ionicons name="trash-outline" size={17} color={colors.accent.red} />
          </TouchableOpacity>
        </View>
      </View>

      <ScrollView
        contentContainerStyle={[
          styles.scrollContent,
          { paddingBottom: Math.max(insets.bottom, 20) + 24 },
        ]}
        showsVerticalScrollIndicator={false}
      >
        <WalletCardVisual
          item={item}
          revealed={globalRevealed}
          side={cardSide}
          onToggleReveal={() => setGlobalRevealed((prev) => !prev)}
        />

        <View style={styles.sideToggleRow}>
          <TouchableOpacity
            style={[styles.sidePill, cardSide === 'front' && styles.sidePillActive]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setCardSide('front');
            }}
            activeOpacity={0.8}
          >
            <Ionicons
              name="card-outline"
              size={14}
              color={cardSide === 'front' ? colors.accent.blue : colors.text.secondary}
            />
            <Text style={[styles.sidePillText, cardSide === 'front' && styles.sidePillTextActive]}>
              Card Front
            </Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={[styles.sidePill, cardSide === 'back' && styles.sidePillActive]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setCardSide('back');
            }}
            activeOpacity={0.8}
          >
            <Ionicons
              name="sync-outline"
              size={14}
              color={cardSide === 'back' ? colors.accent.blue : colors.text.secondary}
            />
            <Text style={[styles.sidePillText, cardSide === 'back' && styles.sidePillTextActive]}>
              Back (CVV & PIN)
            </Text>
          </TouchableOpacity>
        </View>

        <TouchableOpacity
          style={styles.revealBanner}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            setGlobalRevealed((prev) => !prev);
          }}
          activeOpacity={0.8}
        >
          <View style={styles.revealBannerLeft}>
            <Ionicons
              name={globalRevealed ? 'eye-off-outline' : 'eye-outline'}
              size={18}
              color={colors.accent.blue}
            />
            <Text style={styles.revealBannerText}>
              {globalRevealed
                ? 'Sensitive fields visible — tap to mask all'
                : 'Tap to reveal all numbers, CVV & PINs'}
            </Text>
          </View>
          <Text style={styles.revealBannerAction}>{globalRevealed ? 'Hide' : 'Show'}</Text>
        </TouchableOpacity>

        <View style={styles.sectionCard}>
          <Text style={styles.sectionTitle}>CREDENTIALS & DETAILS</Text>

          <WalletFieldRow label={meta.issuerLabel} value={item.issuerName} />
          <WalletFieldRow label="Card / Document Name" value={item.label} />

          {item.holderName ? (
            <WalletFieldRow label="Holder Name" value={item.holderName} />
          ) : null}

          {item.cardNumber ? (
            <WalletFieldRow
              label={meta.numberLabel}
              value={item.cardNumber}
              displayValue={formattedCardNumber}
              sensitive
              globalRevealed={globalRevealed}
              monospace
            />
          ) : null}

          {meta.isPaymentCard && item.network && item.network !== 'other' ? (
            <WalletFieldRow label="Network" value={CARD_NETWORK_LABELS[item.network]} />
          ) : null}

          {item.expiryDate ? (
            <WalletFieldRow label="Valid Thru / Expiry" value={item.expiryDate} monospace />
          ) : null}
        </View>

        {(item.cvv || item.atmPin || item.secondarySecret || item.creditLimit || item.statementDay) && (
          <View style={styles.sectionCard}>
            <Text style={styles.sectionTitle}>SECURITY & BANKING EXTRAS</Text>

            {item.cvv ? (
              <WalletFieldRow
                label="CVV / Security Code"
                value={item.cvv}
                sensitive
                globalRevealed={globalRevealed}
                monospace
              />
            ) : null}

            {item.atmPin ? (
              <WalletFieldRow
                label="ATM PIN"
                value={item.atmPin}
                sensitive
                globalRevealed={globalRevealed}
                monospace
              />
            ) : null}

            {item.secondarySecret ? (
              <WalletFieldRow
                label={item.secondarySecretLabel || 'Additional PIN / Password'}
                value={item.secondarySecret}
                sensitive
                globalRevealed={globalRevealed}
                monospace
              />
            ) : null}

            {item.creditLimit ? (
              <WalletFieldRow label="Credit Limit" value={item.creditLimit} />
            ) : null}

            {item.statementDay ? (
              <WalletFieldRow label="Statement / Billing Cycle" value={item.statementDay} />
            ) : null}
          </View>
        )}

        {item.customFields && item.customFields.length > 0 ? (
          <View style={styles.sectionCard}>
            <Text style={styles.sectionTitle}>CUSTOM FIELDS</Text>
            {item.customFields.map((field) => (
              <WalletFieldRow
                key={field.id}
                label={field.label}
                value={field.value}
                sensitive={field.sensitive}
                globalRevealed={globalRevealed}
                monospace={Boolean(field.sensitive)}
              />
            ))}
          </View>
        ) : null}

        {item.notes ? (
          <View style={styles.sectionCard}>
            <Text style={styles.sectionTitle}>NOTES</Text>
            <WalletFieldRow label="Additional Info" value={item.notes} multiline />
          </View>
        ) : null}

        {(item.frontImageUri || item.backImageUri) ? (
          <View style={styles.sectionCard}>
            <Text style={styles.sectionTitle}>ATTACHED CARD PHOTOS</Text>
            <View style={styles.photosGrid}>
              {item.frontImageUri ? (
                <TouchableOpacity
                  style={styles.photoThumbWrap}
                  onPress={() => setZoomImageUri(item.frontImageUri!)}
                  activeOpacity={0.85}
                >
                  <Image source={{ uri: item.frontImageUri }} style={styles.photoThumb} resizeMode="cover" />
                  <View style={styles.photoTag}>
                    <Text style={styles.photoTagText}>FRONT</Text>
                  </View>
                </TouchableOpacity>
              ) : null}

              {item.backImageUri ? (
                <TouchableOpacity
                  style={styles.photoThumbWrap}
                  onPress={() => setZoomImageUri(item.backImageUri!)}
                  activeOpacity={0.85}
                >
                  <Image source={{ uri: item.backImageUri }} style={styles.photoThumb} resizeMode="cover" />
                  <View style={styles.photoTag}>
                    <Text style={styles.photoTagText}>BACK</Text>
                  </View>
                </TouchableOpacity>
              ) : null}
            </View>
          </View>
        ) : null}
      </ScrollView>

      <WalletShareSheet
        visible={showShareSheet}
        item={item}
        onClose={() => setShowShareSheet(false)}
      />

      <AppPopup
        visible={showDeletePopup}
        title="Delete Wallet Item"
        message={`Permanently delete "${item.label}" and all its encrypted credentials and attached photos?`}
        icon="trash-outline"
        iconColor={colors.accent.red}
        cancelText="Cancel"
        confirmText="Delete"
        isDestructive={true}
        onCancel={() => setShowDeletePopup(false)}
        onConfirm={handleConfirmDelete}
      />

      <Modal visible={!!zoomImageUri} transparent animationType="fade" onRequestClose={() => setZoomImageUri(null)}>
        <View style={styles.zoomOverlay}>
          <TouchableOpacity style={styles.zoomCloseBtn} onPress={() => setZoomImageUri(null)}>
            <Ionicons name="close" size={22} color="#FFFFFF" />
          </TouchableOpacity>
          {zoomImageUri ? (
            <Image source={{ uri: zoomImageUri }} style={styles.zoomImage} resizeMode="contain" />
          ) : null}
        </View>
      </Modal>
    </View>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: {
      flex: 1,
      backgroundColor: colors.background.primary,
    },
    topBar: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingHorizontal: 16,
      paddingVertical: 10,
      gap: 10,
    },
    iconBtn: {
      width: 36,
      height: 36,
      borderRadius: 18,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignItems: 'center',
      justifyContent: 'center',
    },
    iconBtnActive: {
      borderColor: colors.accent.blue,
      backgroundColor: `${colors.accent.blue}18`,
    },
    titleCol: {
      flex: 1,
      minWidth: 0,
    },
    topTitle: {
      color: colors.text.primary,
      fontSize: 16.5,
      fontWeight: '800',
    },
    topSub: {
      color: colors.text.muted,
      fontSize: 11,
      marginTop: 1,
    },
    topActions: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      flexShrink: 0,
    },
    sideToggleRow: {
      flexDirection: 'row',
      gap: 8,
      marginTop: 12,
    },
    sidePill: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingVertical: 9,
      borderRadius: 12,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    sidePillActive: {
      borderColor: colors.accent.blue,
      backgroundColor: `${colors.accent.blue}15`,
    },
    sidePillText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
    },
    sidePillTextActive: {
      color: colors.accent.blue,
    },
    scrollContent: {
      paddingHorizontal: 16,
      paddingTop: 6,
      gap: 14,
    },
    revealBanner: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingHorizontal: 14,
      paddingVertical: 11,
      borderRadius: 14,
      backgroundColor: `${colors.accent.blue}14`,
      borderWidth: 1,
      borderColor: `${colors.accent.blue}35`,
      gap: 10,
    },
    revealBannerLeft: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      flex: 1,
      minWidth: 0,
    },
    revealBannerText: {
      color: colors.text.primary,
      fontSize: 12,
      fontWeight: '600',
      flex: 1,
    },
    revealBannerAction: {
      color: colors.accent.blue,
      fontSize: 12,
      fontWeight: '800',
    },
    sectionCard: {
      backgroundColor: colors.glass.card,
      borderRadius: 18,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      overflow: 'hidden',
    },
    sectionTitle: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '800',
      letterSpacing: 0.8,
      paddingHorizontal: 14,
      paddingTop: 12,
      paddingBottom: 4,
    },
    photosGrid: {
      flexDirection: 'row',
      gap: 10,
      padding: 12,
    },
    photoThumbWrap: {
      flex: 1,
      aspectRatio: 1.58,
      borderRadius: 12,
      overflow: 'hidden',
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : 'rgba(0,0,0,0.04)',
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    photoThumb: {
      width: '100%',
      height: '100%',
    },
    photoTag: {
      position: 'absolute',
      bottom: 6,
      left: 6,
      paddingHorizontal: 7,
      paddingVertical: 2,
      borderRadius: 6,
      backgroundColor: 'rgba(0,0,0,0.65)',
    },
    photoTagText: {
      color: '#FFFFFF',
      fontSize: 9.5,
      fontWeight: '800',
      letterSpacing: 0.5,
    },
    notFoundBox: {
      flex: 1,
      alignItems: 'center',
      justifyContent: 'center',
      gap: 12,
      padding: 24,
    },
    notFoundText: {
      color: colors.text.secondary,
      fontSize: 15,
      fontWeight: '700',
    },
    backPill: {
      backgroundColor: colors.accent.blue,
      paddingHorizontal: 18,
      paddingVertical: 10,
      borderRadius: 12,
    },
    backPillText: {
      color: '#FFFFFF',
      fontWeight: '700',
    },
    zoomOverlay: {
      flex: 1,
      backgroundColor: 'rgba(0,0,0,0.94)',
      justifyContent: 'center',
      alignItems: 'center',
      padding: 16,
    },
    zoomCloseBtn: {
      position: 'absolute',
      top: 48,
      right: 20,
      width: 40,
      height: 40,
      borderRadius: 20,
      backgroundColor: 'rgba(255,255,255,0.16)',
      alignItems: 'center',
      justifyContent: 'center',
      zIndex: 10,
    },
    zoomImage: {
      width: '100%',
      height: '78%',
    },
  });
