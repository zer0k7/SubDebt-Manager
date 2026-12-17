import React, { useEffect, useRef, useState } from 'react';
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
import * as Clipboard from 'expo-clipboard';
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
  const [includeFullSecrets, setIncludeFullSecrets] = useState(false);
  const [copiedText, setCopiedText] = useState(false);

  useEffect(() => {
    if (!visible) {
      setIncludeFullSecrets(false);
      setCopiedText(false);
    }
  }, [visible, item?.id]);

  if (!item) return null;

  const handleShareText = async () => {
    Haptics.impactAsync(
      includeFullSecrets ? Haptics.ImpactFeedbackStyle.Medium : Haptics.ImpactFeedbackStyle.Light
    );
    try {
      await Share.share({
        message: buildWalletShareText(item, includeFullSecrets, includeFullSecrets),
      });
      onClose();
    } catch {}
  };

  const handleCopyText = async () => {
    await Clipboard.setStringAsync(
      buildWalletShareText(item, includeFullSecrets, includeFullSecrets)
    );
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    setCopiedText(true);
    setTimeout(() => setCopiedText(false), 1600);
  };

  const handleShareCardGraphic = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    setSharingImage(true);
    try {
      await new Promise((resolve) => setTimeout(resolve, 60));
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
            <View style={{ flex: 1 }}>
              <Text style={styles.title}>Share Vault Card</Text>
              <Text style={styles.subtitle}>
                {includeFullSecrets
                  ? 'Full card number, CVV, PIN & sensitive fields unlocked for export'
                  : 'Safe mode hides full card number, CVV & ATM PIN'}
              </Text>
            </View>
            <TouchableOpacity style={styles.closeBtn} onPress={onClose}>
              <Ionicons name="close" size={18} color={colors.text.tertiary} />
            </TouchableOpacity>
          </View>

          <View style={styles.modeSwitchRow}>
            <TouchableOpacity
              style={[styles.modeTab, !includeFullSecrets && styles.modeTabSafeActive]}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                setIncludeFullSecrets(false);
              }}
              activeOpacity={0.85}
            >
              <Ionicons
                name="shield-checkmark-outline"
                size={15}
                color={!includeFullSecrets ? '#FFFFFF' : colors.text.secondary}
              />
              <Text
                style={[
                  styles.modeTabText,
                  !includeFullSecrets && styles.modeTabTextActive,
                ]}
              >
                Masked (Safe)
              </Text>
            </TouchableOpacity>

            <TouchableOpacity
              style={[styles.modeTab, includeFullSecrets && styles.modeTabFullActive]}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
                setIncludeFullSecrets(true);
              }}
              activeOpacity={0.85}
            >
              <Ionicons
                name="key-outline"
                size={15}
                color={includeFullSecrets ? '#FFFFFF' : colors.text.secondary}
              />
              <Text
                style={[
                  styles.modeTabText,
                  includeFullSecrets && styles.modeTabTextActive,
                ]}
              >
                Full Details (CVV & PIN)
              </Text>
            </TouchableOpacity>
          </View>

          <View style={styles.previewWrap}>
            <ViewShot
              ref={cardCaptureRef}
              key={includeFullSecrets ? 'full' : 'masked'}
              options={{ format: 'png', quality: 0.95 }}
            >
              <View style={styles.captureStage}>
                <WalletCardVisual
                  item={item}
                  revealed={includeFullSecrets}
                  includeSecretsFooter={includeFullSecrets}
                  compact
                  hideActions
                />
              </View>
            </ViewShot>
          </View>

          <View style={styles.optionsList}>
            <TouchableOpacity style={styles.optionRow} onPress={handleShareText} activeOpacity={0.8}>
              <View
                style={[
                  styles.optionIcon,
                  {
                    backgroundColor: includeFullSecrets
                      ? 'rgba(245, 158, 11, 0.16)'
                      : `${colors.accent.blue}18`,
                  },
                ]}
              >
                <Ionicons
                  name={includeFullSecrets ? 'document-text-outline' : 'shield-checkmark-outline'}
                  size={20}
                  color={includeFullSecrets ? colors.accent.amber : colors.accent.blue}
                />
              </View>
              <View style={styles.optionTextCol}>
                <Text style={styles.optionTitle}>
                  {includeFullSecrets ? 'Share All Details (Text)' : 'Share Masked Summary'}
                </Text>
                <Text style={styles.optionDesc}>
                  {includeFullSecrets
                    ? 'Sends full number, CVV, ATM PIN, expiry & all fields'
                    : 'Sends bank, label, holder & last 4 digits safely'}
                </Text>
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
                <Text style={styles.optionTitle}>
                  {includeFullSecrets ? 'Share Unmasked Card (PNG)' : 'Share Masked Card (PNG)'}
                </Text>
                <Text style={styles.optionDesc}>
                  {includeFullSecrets
                    ? 'Exports live card graphic with full number, CVV & PIN'
                    : 'Exports masked graphical wallet card image'}
                </Text>
              </View>
              <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
            </TouchableOpacity>

            <TouchableOpacity style={styles.optionRow} onPress={handleCopyText} activeOpacity={0.8}>
              <View style={[styles.optionIcon, { backgroundColor: `${colors.accent.blue}14` }]}>
                <Ionicons
                  name={copiedText ? 'checkmark' : 'copy-outline'}
                  size={19}
                  color={copiedText ? colors.accent.green : colors.accent.blue}
                />
              </View>
              <View style={styles.optionTextCol}>
                <Text style={styles.optionTitle}>
                  {copiedText
                    ? 'Copied to Clipboard'
                    : includeFullSecrets
                    ? 'Copy All Card Details'
                    : 'Copy Masked Summary'}
                </Text>
                <Text style={styles.optionDesc}>
                  Copies the formatted {includeFullSecrets ? 'unmasked credentials' : 'masked summary'} directly
                </Text>
              </View>
              <Ionicons name="chevron-forward" size={18} color={colors.text.muted} />
            </TouchableOpacity>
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
      marginBottom: 12,
      gap: 10,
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
    modeSwitchRow: {
      flexDirection: 'row',
      gap: 8,
      padding: 4,
      borderRadius: 14,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      marginBottom: 12,
    },
    modeTab: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingVertical: 9,
      borderRadius: 10,
    },
    modeTabSafeActive: {
      backgroundColor: colors.accent.blue,
    },
    modeTabFullActive: {
      backgroundColor: '#D97706',
    },
    modeTabText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
    },
    modeTabTextActive: {
      color: '#FFFFFF',
    },
    previewWrap: {
      marginBottom: 12,
    },
    captureStage: {
      padding: 6,
      backgroundColor: colors.background.primary,
      borderRadius: 24,
    },
    optionsList: {
      gap: 9,
      paddingBottom: 6,
    },
    optionRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      padding: 12,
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
    },
    optionTextCol: {
      flex: 1,
    },
    optionTitle: {
      color: colors.text.primary,
      fontSize: 13.5,
      fontWeight: '700',
    },
    optionDesc: {
      color: colors.text.muted,
      fontSize: 11.5,
      marginTop: 2,
    },
  });
