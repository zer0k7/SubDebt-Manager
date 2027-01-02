import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity, ActivityIndicator } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { CloudProviderMeta } from '../../services/cloudBackup';
import { CloudProviderId } from '../../services/cloudBackup/types';
import { GlassButton } from '../GlassButton';
import { SubscriptionIcon } from '../SubscriptionIcon';
import { GlassInput } from '../GlassInput';
import { useTheme } from '../../hooks/useTheme';

interface CloudProviderCardProps {
  meta: CloudProviderMeta;
  isBusy: boolean;
  webDavExpanded: boolean;
  onToggleWebDav: () => void;
  webDavUrl: string;
  webDavUser: string;
  webDavPass: string;
  onChangeWebDavUrl: (val: string) => void;
  onChangeWebDavUser: (val: string) => void;
  onChangeWebDavPass: (val: string) => void;
  onConnect: (providerId: CloudProviderId) => void;
}

export const CloudProviderCard: React.FC<CloudProviderCardProps> = ({
  meta,
  isBusy,
  webDavExpanded,
  onToggleWebDav,
  webDavUrl,
  webDavUser,
  webDavPass,
  onChangeWebDavUrl,
  onChangeWebDavUser,
  onChangeWebDavPass,
  onConnect,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const isWebDav = meta.id === 'webdav';
  const isGoogle = meta.id === 'googleDrive';

  return (
    <View style={[styles.card, isGoogle && meta.configured && styles.featuredCard]}>
      <View style={styles.row}>
        <View
          style={[
            styles.iconWrap,
            {
              backgroundColor: isGoogle
                ? 'rgba(59, 130, 246, 0.14)'
                : isDark
                ? 'rgba(255, 255, 255, 0.06)'
                : 'rgba(15, 23, 42, 0.05)',
            },
          ]}
        >
          {isWebDav ? (
            <Ionicons name={meta.icon} size={20} color={colors.text.primary} />
          ) : (
            <SubscriptionIcon name={meta.id} size={42} />
          )}
        </View>

        <View style={styles.metaCol}>
          <View style={styles.nameRow}>
            <Text style={styles.name}>{meta.name}</Text>
            {isGoogle && meta.configured && (
              <View style={styles.recommendedPill}>
                <Text style={styles.recommendedText}>Recommended</Text>
              </View>
            )}
            {!meta.configured && (
              <View style={styles.unconfiguredPill}>
                <Text style={styles.unconfiguredText}>Unavailable</Text>
              </View>
            )}
          </View>
          <Text style={styles.desc}>{meta.description}</Text>
        </View>

        {isWebDav ? (
          <TouchableOpacity
            style={styles.secondaryBtn}
            onPress={onToggleWebDav}
            disabled={isBusy}
            activeOpacity={0.8}
          >
            <Text style={styles.secondaryBtnText}>
              {webDavExpanded ? 'Close' : 'Configure'}
            </Text>
          </TouchableOpacity>
        ) : meta.configured ? (
          <TouchableOpacity
            style={styles.connectBtn}
            onPress={() => onConnect(meta.id)}
            disabled={isBusy}
            activeOpacity={0.8}
          >
            {isBusy ? (
              <ActivityIndicator size="small" color="#FFFFFF" />
            ) : (
              <Text style={styles.connectBtnText}>Connect</Text>
            )}
          </TouchableOpacity>
        ) : null}
      </View>

      {isWebDav && webDavExpanded && (
        <View style={styles.webDavForm}>
          <GlassInput
            label="Server URL"
            placeholder="https://cloud.example.com/remote.php/dav/files/username/"
            value={webDavUrl}
            onChangeText={onChangeWebDavUrl}
            autoCapitalize="none"
          />
          <GlassInput
            label="Username"
            placeholder="account.username"
            value={webDavUser}
            onChangeText={onChangeWebDavUser}
            autoCapitalize="none"
          />
          <GlassInput
            label="App Password"
            placeholder="Dedicated WebDAV app password"
            value={webDavPass}
            onChangeText={onChangeWebDavPass}
            secureTextEntry
            autoCapitalize="none"
          />
          <GlassButton
            title={isBusy ? 'Connecting...' : 'Connect WebDAV Server'}
            onPress={() => onConnect('webdav')}
            variant="primary"
            disabled={isBusy || !webDavUrl.trim() || !webDavUser.trim() || !webDavPass}
          />
        </View>
      )}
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
      padding: 14,
      marginBottom: 10,
    },
    featuredCard: {
      borderColor: isDark ? 'rgba(59, 130, 246, 0.35)' : 'rgba(2, 132, 199, 0.25)',
    },
    row: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 12,
    },
    iconWrap: {
      width: 42,
      height: 42,
      borderRadius: 12,
      justifyContent: 'center',
      alignItems: 'center',
    },
    metaCol: {
      flex: 1,
    },
    nameRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      flexWrap: 'wrap',
    },
    name: {
      color: colors.text.primary,
      fontSize: 15,
      fontWeight: '700',
      letterSpacing: -0.2,
    },
    desc: {
      color: colors.text.muted,
      fontSize: 12,
      fontWeight: '500',
      marginTop: 2,
      lineHeight: 16,
    },
    recommendedPill: {
      backgroundColor: 'rgba(16, 185, 129, 0.14)',
      paddingHorizontal: 7,
      paddingVertical: 2,
      borderRadius: 6,
    },
    recommendedText: {
      color: colors.accent.green,
      fontSize: 10,
      fontWeight: '700',
    },
    unconfiguredPill: {
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.05)',
      paddingHorizontal: 7,
      paddingVertical: 2,
      borderRadius: 6,
    },
    unconfiguredText: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '700',
    },
    connectBtn: {
      backgroundColor: colors.accent.blue,
      borderRadius: 10,
      paddingHorizontal: 15,
      paddingVertical: 9,
      minWidth: 88,
      alignItems: 'center',
      justifyContent: 'center',
    },
    connectBtnText: {
      color: '#FFFFFF',
      fontSize: 13,
      fontWeight: '700',
    },
    secondaryBtn: {
      borderWidth: 1,
      borderColor: isDark ? colors.glass.cardBorder : '#CBD5E1',
      borderRadius: 10,
      paddingHorizontal: 12,
      paddingVertical: 8,
      alignItems: 'center',
      justifyContent: 'center',
    },
    secondaryBtnText: {
      color: colors.text.primary,
      fontSize: 12,
      fontWeight: '700',
    },
    webDavForm: {
      marginTop: 14,
      paddingTop: 14,
      borderTopWidth: 1,
      borderTopColor: isDark ? 'rgba(255,255,255,0.07)' : '#F1F5F9',
    },
  });
