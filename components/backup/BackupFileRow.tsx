import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';

interface BackupFileRowProps {
  title: string;
  subtitle: string;
  badgeText?: string;
  badgeColor?: string;
  isEncrypted?: boolean;
  isAuto?: boolean;
  disabled?: boolean;
  onRestore: () => void;
  onSaveToPhone?: () => void;
  onShare?: () => void;
  onDelete: () => void;
}

export const BackupFileRow: React.FC<BackupFileRowProps> = ({
  title,
  subtitle,
  badgeText,
  badgeColor,
  isEncrypted = false,
  isAuto = false,
  disabled = false,
  onRestore,
  onSaveToPhone,
  onShare,
  onDelete,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);

  const iconName: keyof typeof Ionicons.glyphMap = isEncrypted
    ? 'lock-closed-outline'
    : isAuto
    ? 'time-outline'
    : 'document-text-outline';

  const iconTint = isEncrypted
    ? colors.accent.green
    : isAuto
    ? colors.accent.purple
    : colors.accent.blue;

  return (
    <View style={styles.card}>
      <View style={styles.topRow}>
        <View style={[styles.iconBox, { backgroundColor: `${iconTint}18` }]}>
          <Ionicons name={iconName} size={18} color={iconTint} />
        </View>
        <View style={styles.metaCol}>
          <View style={styles.titleRow}>
            <Text style={styles.title} numberOfLines={1}>
              {title}
            </Text>
            {badgeText ? (
              <View
                style={[
                  styles.badge,
                  { backgroundColor: `${badgeColor || colors.accent.blue}18` },
                ]}
              >
                <Text style={[styles.badgeText, { color: badgeColor || colors.accent.blue }]}>
                  {badgeText}
                </Text>
              </View>
            ) : null}
            {isEncrypted ? (
              <View style={[styles.badge, { backgroundColor: 'rgba(16, 185, 129, 0.14)' }]}>
                <Text style={[styles.badgeText, { color: colors.accent.green }]}>AES-256</Text>
              </View>
            ) : null}
          </View>
          <Text style={styles.subtitle} numberOfLines={1}>
            {subtitle}
          </Text>
        </View>
      </View>

      <View style={styles.actionsRow}>
        <TouchableOpacity
          style={[styles.actionBtn, styles.primaryAction]}
          onPress={onRestore}
          disabled={disabled}
          activeOpacity={0.75}
        >
          <Ionicons name="download-outline" size={14} color={colors.accent.blue} />
          <Text style={[styles.actionText, { color: colors.accent.blue }]}>Restore</Text>
        </TouchableOpacity>

        {onSaveToPhone ? (
          <TouchableOpacity
            style={styles.actionBtn}
            onPress={onSaveToPhone}
            disabled={disabled}
            activeOpacity={0.75}
          >
            <Ionicons name="folder-outline" size={14} color={colors.accent.green} />
            <Text style={[styles.actionText, { color: colors.accent.green }]}>Save</Text>
          </TouchableOpacity>
        ) : null}

        {onShare ? (
          <TouchableOpacity
            style={styles.actionBtn}
            onPress={onShare}
            disabled={disabled}
            activeOpacity={0.75}
          >
            <Ionicons name="share-outline" size={14} color={colors.text.secondary} />
            <Text style={[styles.actionText, { color: colors.text.secondary }]}>Share</Text>
          </TouchableOpacity>
        ) : null}

        <TouchableOpacity
          style={[styles.actionBtn, styles.deleteAction]}
          onPress={onDelete}
          disabled={disabled}
          activeOpacity={0.75}
        >
          <Ionicons name="trash-outline" size={14} color={colors.accent.red} />
          <Text style={[styles.actionText, { color: colors.accent.red }]}>Delete</Text>
        </TouchableOpacity>
      </View>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#E2E8F0',
      borderRadius: 16,
      padding: 13,
      marginBottom: 10,
    },
    topRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 11,
      marginBottom: 10,
    },
    iconBox: {
      width: 36,
      height: 36,
      borderRadius: 10,
      justifyContent: 'center',
      alignItems: 'center',
    },
    metaCol: {
      flex: 1,
    },
    titleRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      flexWrap: 'wrap',
    },
    title: {
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '700',
      flexShrink: 1,
    },
    badge: {
      paddingHorizontal: 6,
      paddingVertical: 2,
      borderRadius: 5,
    },
    badgeText: {
      fontSize: 10,
      fontWeight: '700',
    },
    subtitle: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '500',
      marginTop: 2,
    },
    actionsRow: {
      flexDirection: 'row',
      gap: 6,
      paddingTop: 10,
      borderTopWidth: 1,
      borderTopColor: isDark ? 'rgba(255,255,255,0.06)' : '#F1F5F9',
    },
    actionBtn: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 4,
      paddingVertical: 7,
      borderRadius: 9,
      backgroundColor: isDark ? 'rgba(255,255,255,0.04)' : '#F8FAFC',
    },
    primaryAction: {
      backgroundColor: isDark ? 'rgba(56, 189, 248, 0.1)' : 'rgba(2, 132, 199, 0.08)',
    },
    deleteAction: {
      backgroundColor: isDark ? 'rgba(239, 68, 68, 0.08)' : 'rgba(239, 68, 68, 0.05)',
    },
    actionText: {
      fontSize: 11,
      fontWeight: '700',
    },
  });
