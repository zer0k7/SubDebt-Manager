import React from 'react';
import { View, Text, StyleSheet, Modal, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';

interface RestoreModePopupProps {
  visible: boolean;
  fileName: string;
  onMerge: () => void;
  onReplace: () => void;
  onCancel: () => void;
}

export const RestoreModePopup: React.FC<RestoreModePopupProps> = ({
  visible,
  fileName,
  onMerge,
  onReplace,
  onCancel,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onCancel}>
      <View style={styles.backdrop}>
        <View style={styles.card}>
          <View style={styles.header}>
            <View style={styles.iconWrap}>
              <Ionicons name="layers-outline" size={20} color={colors.accent.blue} />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={styles.title}>Choose Restore Mode</Text>
              <Text style={styles.subtitle} numberOfLines={1}>
                {fileName}
              </Text>
            </View>
            <TouchableOpacity onPress={onCancel} hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}>
              <Ionicons name="close" size={20} color={colors.text.muted} />
            </TouchableOpacity>
          </View>

          <TouchableOpacity style={styles.optionCard} onPress={onMerge} activeOpacity={0.8}>
            <View style={[styles.optionIcon, { backgroundColor: 'rgba(16, 185, 129, 0.14)' }]}>
              <Ionicons name="git-merge-outline" size={18} color={colors.accent.green} />
            </View>
            <View style={{ flex: 1 }}>
              <View style={styles.optionTitleRow}>
                <Text style={styles.optionTitle}>Merge Safely</Text>
                <View style={styles.recPill}>
                  <Text style={styles.recText}>Recommended</Text>
                </View>
              </View>
              <Text style={styles.optionDesc}>
                Adds missing records, receipts, and settings without deleting existing local entries.
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={16} color={colors.text.muted} />
          </TouchableOpacity>

          <TouchableOpacity style={styles.optionCard} onPress={onReplace} activeOpacity={0.8}>
            <View style={[styles.optionIcon, { backgroundColor: 'rgba(245, 158, 11, 0.14)' }]}>
              <Ionicons name="swap-horizontal-outline" size={18} color={colors.accent.amber} />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={styles.optionTitle}>Full Vault Replace</Text>
              <Text style={styles.optionDesc}>
                Replaces current local ledger records with the exact snapshot state from this backup.
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={16} color={colors.text.muted} />
          </TouchableOpacity>

          <TouchableOpacity style={styles.cancelBtn} onPress={onCancel} activeOpacity={0.8}>
            <Text style={styles.cancelText}>Cancel</Text>
          </TouchableOpacity>
        </View>
      </View>
    </Modal>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    backdrop: {
      flex: 1,
      backgroundColor: 'rgba(0,0,0,0.65)',
      justifyContent: 'center',
      alignItems: 'center',
      padding: 20,
    },
    card: {
      width: '100%',
      maxWidth: 400,
      backgroundColor: isDark ? colors.background.secondary : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 22,
      padding: 18,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
      marginBottom: 16,
    },
    iconWrap: {
      width: 38,
      height: 38,
      borderRadius: 11,
      backgroundColor: 'rgba(59, 130, 246, 0.14)',
      justifyContent: 'center',
      alignItems: 'center',
    },
    title: {
      color: colors.text.primary,
      fontSize: 16,
      fontWeight: '800',
    },
    subtitle: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '500',
      marginTop: 1,
    },
    optionCard: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
      backgroundColor: isDark ? colors.glass.card : '#F8FAFC',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 14,
      padding: 12,
      marginBottom: 10,
    },
    optionIcon: {
      width: 36,
      height: 36,
      borderRadius: 10,
      justifyContent: 'center',
      alignItems: 'center',
    },
    optionTitleRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
    },
    optionTitle: {
      color: colors.text.primary,
      fontSize: 14,
      fontWeight: '700',
    },
    optionDesc: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '500',
      lineHeight: 16,
      marginTop: 2,
    },
    recPill: {
      backgroundColor: 'rgba(16, 185, 129, 0.15)',
      paddingHorizontal: 6,
      paddingVertical: 1,
      borderRadius: 5,
    },
    recText: {
      color: colors.accent.green,
      fontSize: 9,
      fontWeight: '800',
    },
    cancelBtn: {
      marginTop: 4,
      paddingVertical: 11,
      alignItems: 'center',
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : '#F1F5F9',
    },
    cancelText: {
      color: colors.text.secondary,
      fontSize: 13,
      fontWeight: '700',
    },
  });
