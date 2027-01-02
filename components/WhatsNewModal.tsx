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
import { useTheme } from '../hooks/useTheme';
import { getContrastInk, getHomePalette } from '../utils/homeFormat';

interface WhatsNewModalProps {
  visible: boolean;
  onDismiss: () => void;
}

const FEATURES: readonly {
  icon: keyof typeof Ionicons.glyphMap;
  title: string;
  desc: string;
}[] = [
  {
    icon: 'phone-portrait-outline',
    title: 'Redesigned Navigation, Home & Settings',
    desc: 'Compact floating nav bar with horizontal scroll collapse, detached Quick Add button, unified Settings controls, and responsive phone and tablet layouts.',
  },
  {
    icon: 'image-outline',
    title: 'Material You Dynamic Color',
    desc: 'Follow your Android 12+ wallpaper palette automatically across Light and Dark AMOLED themes, or pick from five manual accent colors.',
  },
  {
    icon: 'people-outline',
    title: 'Cleaner Ledger & Person Khata',
    desc: 'Compact balance summary, streamlined 96dp trend chart, full-width segmented switches, and cleaner activity rows without bulky boxes.',
  },
  {
    icon: 'lock-closed-outline',
    title: 'Working App Lock & Auto-Lock Delay',
    desc: 'Unlock with a hashed 4-digit PIN, biometrics, or both. Choose Immediately, 1m, 5m, 15m, 30m, or On restart timeout.',
  },
  {
    icon: 'notifications-outline',
    title: 'Dynamic Offline Reminders',
    desc: 'Shows real item names, amounts, and due dates by default, adds lead-day controls, same-day catch-up slots, and stale alarm cleanup.',
  },
  {
    icon: 'albums-outline',
    title: 'Fixed Responsive Onboarding',
    desc: 'Rebuilt onboarding flow with safe-area flex layout for small mobiles, landscape phones, and tablets.',
  },
];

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
          <View style={styles.heroSection}>
            <View
              style={[
                styles.logoRing,
                { backgroundColor: palette.accentSoft, borderColor: palette.border },
              ]}
            >
              <Image
                source={require('../assets/icon.png')}
                style={styles.logoImage}
                resizeMode="contain"
              />
            </View>
            <View style={[styles.versionBadge, { backgroundColor: palette.accentSoft }]}>
              <Text style={[styles.versionBadgeText, { color: palette.accent }]}>
                Version 2.26.0
              </Text>
            </View>
            <Text style={[styles.heroTitle, { color: colors.text.primary }]}>
              What is new in SubDebt
            </Text>
            <Text style={[styles.heroSubtitle, { color: colors.text.muted }]}>
              Clean redesign, Material You wallpaper theming, reliable App Lock, and dynamic offline reminders.
            </Text>
          </View>

          <ScrollView style={styles.featuresList} showsVerticalScrollIndicator={false}>
            {FEATURES.map((item) => (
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
          </ScrollView>

          <TouchableOpacity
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
    backgroundColor: 'rgba(0, 0, 0, 0.6)',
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
    alignItems: 'center',
    marginBottom: 16,
    gap: 6,
  },
  logoRing: {
    width: 56,
    height: 56,
    borderRadius: 16,
    justifyContent: 'center',
    alignItems: 'center',
    borderWidth: 1,
    marginBottom: 2,
  },
  logoImage: {
    width: 44,
    height: 44,
    borderRadius: 12,
  },
  versionBadge: {
    paddingHorizontal: 10,
    paddingVertical: 3,
    borderRadius: 999,
  },
  versionBadgeText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  heroTitle: {
    fontSize: 19,
    fontWeight: '800',
    textAlign: 'center',
    letterSpacing: -0.3,
  },
  heroSubtitle: {
    fontSize: 12.5,
    textAlign: 'center',
    lineHeight: 17,
    paddingHorizontal: 8,
  },
  featuresList: {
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
    height: 44,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  actionButtonText: {
    fontSize: 14,
    fontWeight: '700',
  },
});
