import React, { useMemo } from 'react';
import {
  Image,
  Modal,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { getCurrentVersion } from '../utils/updateChecker';
import { TelegramChannelLink } from './TelegramChannelLink';
import { useTheme } from '../hooks/useTheme';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';
import { RELEASE_FEATURES } from '../constants/releaseFeatures';
import { overlayScrim } from '../constants/colors';

interface WhatsNewModalProps {
  visible: boolean;
  onDismiss: () => void;
}

export const WhatsNewModal: React.FC<WhatsNewModalProps> = ({ visible, onDismiss }) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const accentInk = getContrastInk(palette.accent);

  const handleDismiss = () => {
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    onDismiss();
  };

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={handleDismiss}>
      <View style={styles.overlay}>
        <View
          style={[
            styles.modalCard,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <ScrollView style={styles.featuresList}>
            <View style={styles.heroSection}>
              <Image source={require('../assets/icon.png')} style={styles.logoImage} />
              <View style={styles.featureText}>
                <Text style={[styles.heroTitle, { color: colors.text.primary }]}>What’s new</Text>
                <Text style={[styles.versionBadgeText, { color: colors.text.secondary }]}>
                  SubDebt {getCurrentVersion()}
                </Text>
              </View>
            </View>
            {RELEASE_FEATURES.map((item) => (
              <View key={item.title} style={styles.featureRow}>
                <View style={[styles.featureIconBox, { backgroundColor: palette.accentSoft }]}>
                  <Ionicons name={item.icon} size={18} color={palette.accent} />
                </View>
                <View style={styles.featureText}>
                  <Text style={[styles.featureTitle, { color: colors.text.primary }]}>
                    {item.title}
                  </Text>
                  <Text style={[styles.featureDesc, { color: colors.text.secondary }]}>
                    {item.desc}
                  </Text>
                </View>
              </View>
            ))}
            <TelegramChannelLink />
          </ScrollView>

          <TouchableOpacity
            accessibilityRole="button"
            style={[styles.actionButton, { backgroundColor: palette.accent }]}
            onPress={handleDismiss}
            activeOpacity={0.82}
          >
            <Text style={[styles.actionButtonText, { color: accentInk }]}>
              Continue to SubDebt
            </Text>
          </TouchableOpacity>
        </View>
      </View>
    </Modal>
  );
};

const styles = StyleSheet.create({
  overlay: {
    flex: 1,
    backgroundColor: overlayScrim,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: 20,
  },
  modalCard: {
    width: '100%',
    maxWidth: 420,
    maxHeight: '84%',
    borderRadius: 24,
    padding: 20,
    borderWidth: 1,
  },
  heroSection: {
    flexDirection: 'row',
    alignItems: 'center',
    marginBottom: 16,
    gap: 12,
  },
  logoImage: {
    width: 44,
    height: 44,
    borderRadius: 12,
  },
  versionBadgeText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  heroTitle: {
    fontSize: 19,
    fontWeight: '800',
    letterSpacing: -0.3,
  },
  featuresList: {
    flexShrink: 1,
    marginBottom: 16,
  },
  featureRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 11,
    marginBottom: 13,
  },
  featureIconBox: {
    width: 34,
    height: 34,
    borderRadius: 10,
    justifyContent: 'center',
    alignItems: 'center',
    flexShrink: 0,
  },
  featureText: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  featureTitle: {
    fontSize: 13.5,
    fontWeight: '700',
  },
  featureDesc: {
    fontSize: 12,
    lineHeight: 16.5,
  },
  actionButton: {
    minHeight: 48,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  actionButtonText: {
    fontSize: 14,
    fontWeight: '700',
  },
});
