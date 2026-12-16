import React, { useRef, useState } from 'react';
import {
  View,
  Text,
  StyleSheet,
  Modal,
  TouchableOpacity,
  Share,
  ActivityIndicator,
} from 'react-native';
import ViewShot from 'react-native-view-shot';
import * as Sharing from 'expo-sharing';
import * as Haptics from 'expo-haptics';
import { Ionicons } from '@expo/vector-icons';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../../hooks/useTheme';
import { WalletItem } from '../../constants/wallet';
import { buildWalletShareText } from '../../utils/walletHelpers';
import { WalletCardVisual } from './WalletCardVisual';

interface WalletShareSheetProps {
  visible: boolean;
  item: WalletItem | null;
  onClose: () => void;
}

export const WalletShareSheet: React.FC<WalletShareSheetProps> = ({
  visible,
  item,
  onClose,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const insets = useSafeAreaInsets();
  const cardCaptureRef = useRef<ViewShot>(null);
  const [sharingImage, setSharingImage] = useState(false);

  if (!item) return null;

  const handleShareMaskedText = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    try {
      await Share.share({
        message: buildWalletShareText(item, false),
      });
      onClose();
    } catch {}
  };

  const handleShareFullNumberText = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    try {
      await Share.share({
        message: buildWalletShareText(item, true),
      });
      onClose();
    } catch {}
  };

  const handleShareCardGraphic = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    setSharingImage(true);
    try {
      if (cardCaptureRef.current?.capture) {
        const uri = await cardCaptureRef.current.capture();
        const available = await Sharing.isAvailableAsync();
        if (available) {
          await Sharing.shareAsync(uri, {
            mimeType: 'image/png',
            dialogTitle: `Share ${item.label}`,
          });
          onClose();
        }
      }
    } catch {
    } finally {
      setSharingImage(false);
    }
  };

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onClose}>
      <View style={styles.overlay}>
        <TouchableOpacity style={styles.backdrop} activeOpacity={1} onPress={onClose} />
        <View style={[styles.sheet, { paddingBottom: Math.max(insets.bottom, 16) }]}>
          <View style={styles.handle} />

          <View style={styles.header}>
            <View>
              <Text style={styles.title}>Share Vault Card</Text>
              <Text style={styles.subtitle}>CVV & ATM PIN are always excluded from sharing</Text>
            </View>
            <TouchableOpacity style={styles.closeBtn} onPress={onClose}>
              <Ionicons name="close" size={18} color={colors.text.tertiary} />
            </TouchableOpacity>
          </View>

          <View style={styles.previewWrap}>
            <ViewShot ref={cardCaptureRef} options={{ format: 'png', quality: 0.95 }}>
              <View style={styles.captureStage}>
                <WalletCardVisual item={item} revealed={false} compact hideActions />
              </View>
            </ViewShot>
          </View>

          <View style={styles.optionsList}>
            <TouchableOpacity style={styles.optionRow} onPress={handleShareMaskedText} activeOpacity={0.8}>
              <View style={[styles.optionIcon, { backgroundColor: `${colors.accent.blue}18` }]}>
                <Ionicons name="shield-checkmark-outline" size={20} color={colors.accent.blue} />
              </View>
              <View style={styles.optionTextCol}>
                <Text style={styles.optionTitle}>Share Masked Summary</Text>
                <Text style={styles.optionDesc}>Shares bank, card label, holder & last 4 digits safely</Text>
              </View>
              <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
            </TouchableOpacity>

            <TouchableOpacity
              style={styles.optionRow}
              onPress={handleShareCardGraphic}
              activeOpacity={0.8}
              disabled={sharingImage}
            >
              <View style={[styles.optionIcon, { backgroundColor: 'rgba(16, 185, 129, 0.14)' }]}>
                {sharingImage ? (
                  <ActivityIndicator size="small" color={colors.accent.green} />
                ) : (
                  <Ionicons name="image-outline" size={20} color={colors.accent.green} />
                )}
              </View>
              <View style={styles.optionTextCol}>
                <Text style={styles.optionTitle}>Share Card Visual (PNG)</Text>
                <Text style={styles.optionDesc}>Exports masked graphical wallet card image</Text>
              </View>
              <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
            </TouchableOpacity>

            {item.cardNumber ? (
              <TouchableOpacity style={styles.optionRow} onPress={handleShareFullNumberText} activeOpacity={0.8}>
                <View style={[styles.optionIcon, { backgroundColor: 'rgba(245, 158, 11, 0.14)' }]}>
                  <Ionicons name="document-text-outline" size={20} color={colors.accent.amber} />
                </View>
                <View style={styles.optionTextCol}>
                  <Text style={styles.optionTitle}>Share With Full Number</Text>
                  <Text style={styles.optionDesc}>Includes card or ID number without CVV or PIN</Text>
                </View>
                <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
              </TouchableOpacity>
            ) : null}
          </View>
        </View>
      </View>
    </Modal>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    overlay: {
      flex: 1,
      justifyContent: 'flex-end',
      backgroundColor: 'rgba(0, 0, 0, 0.72)',
    },
    backdrop: {
      ...StyleSheet.absoluteFillObject,
    },
    sheet: {
      backgroundColor: colors.background.primary,
      borderTopLeftRadius: 28,
      borderTopRightRadius: 28,
      paddingHorizontal: 18,
      paddingTop: 12,
      borderTopWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    handle: {
      width: 40,
      height: 4,
      borderRadius: 2,
      backgroundColor: isDark ? 'rgba(255,255,255,0.2)' : 'rgba(0,0,0,0.18)',
      alignSelf: 'center',
      marginBottom: 14,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginBottom: 14,
    },
    title: {
      color: colors.text.primary,
      fontSize: 17,
      fontWeight: '800',
    },
    subtitle: {
      color: colors.text.muted,
      fontSize: 11.5,
      marginTop: 2,
    },
    closeBtn: {
      width: 34,
      height: 34,
      borderRadius: 17,
      backgroundColor: colors.glass.card,
      alignItems: 'center',
      justifyContent: 'center',
    },
    previewWrap: {
      marginBottom: 14,
    },
    captureStage: {
      padding: 6,
      backgroundColor: colors.background.primary,
      borderRadius: 24,
    },
    optionsList: {
      gap: 10,
      paddingBottom: 6,
    },
    optionRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      padding: 13,
      borderRadius: 16,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    optionIcon: {
      width: 40,
      height: 40,
      borderRadius: 12,
      alignItems: 'center',
      justifyContent: 'center',
      flexShrink: 0,
    },
    optionTextCol: {
      flex: 1,
      minWidth: 0,
    },
    optionTitle: {
      color: colors.text.primary,
      fontSize: 14,
      fontWeight: '700',
    },
    optionDesc: {
      color: colors.text.muted,
      fontSize: 11.5,
      marginTop: 2,
    },
  });
