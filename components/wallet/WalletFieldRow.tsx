import React, { useState, useEffect } from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Clipboard from 'expo-clipboard';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';

interface WalletFieldRowProps {
  label: string;
  value: string;
  displayValue?: string;
  sensitive?: boolean;
  globalRevealed?: boolean;
  multiline?: boolean;
  monospace?: boolean;
}

export const WalletFieldRow: React.FC<WalletFieldRowProps> = ({
  label,
  value,
  displayValue,
  sensitive = false,
  globalRevealed = false,
  multiline = false,
  monospace = false,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const [localRevealed, setLocalRevealed] = useState(globalRevealed);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    setLocalRevealed(globalRevealed);
  }, [globalRevealed]);

  const isVisible = !sensitive || localRevealed;
  const shownText = isVisible
    ? displayValue || value
    : '•'.repeat(Math.min(12, Math.max(4, value.length)));

  const handleCopy = async () => {
    await Clipboard.setStringAsync(value);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    setCopied(true);
    setTimeout(() => setCopied(false), 1600);
  };

  return (
    <View style={styles.row}>
      <View style={styles.textCol}>
        <Text style={styles.label}>{label}</Text>
        <Text
          style={[
            styles.value,
            monospace && styles.monospace,
            multiline && styles.multiline,
          ]}
          selectable={isVisible}
        >
          {shownText}
        </Text>
      </View>

      <View style={styles.actions}>
        {sensitive && (
          <TouchableOpacity
            style={styles.iconBtn}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setLocalRevealed((prev) => !prev);
            }}
            activeOpacity={0.75}
            hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
          >
            <Ionicons
              name={isVisible ? 'eye-off-outline' : 'eye-outline'}
              size={17}
              color={colors.text.secondary}
            />
          </TouchableOpacity>
        )}

        <TouchableOpacity
          style={[styles.copyBtn, copied && styles.copyBtnActive]}
          onPress={handleCopy}
          activeOpacity={0.75}
          hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
        >
          <Ionicons
            name={copied ? 'checkmark' : 'copy-outline'}
            size={14}
            color={copied ? colors.accent.green : colors.accent.blue}
          />
          <Text style={[styles.copyText, copied && { color: colors.accent.green }]}>
            {copied ? 'Copied' : 'Copy'}
          </Text>
        </TouchableOpacity>
      </View>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    row: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingVertical: 12,
      paddingHorizontal: 14,
      gap: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.06)',
    },
    textCol: {
      flex: 1,
      minWidth: 0,
    },
    label: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '700',
      textTransform: 'uppercase',
      letterSpacing: 0.4,
      marginBottom: 3,
    },
    value: {
      color: colors.text.primary,
      fontSize: 14.5,
      fontWeight: '700',
    },
    monospace: {
      fontVariant: ['tabular-nums'],
      letterSpacing: 0.8,
    },
    multiline: {
      fontSize: 13.5,
      fontWeight: '500',
      lineHeight: 19,
    },
    actions: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      flexShrink: 0,
    },
    iconBtn: {
      width: 34,
      height: 34,
      borderRadius: 10,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.05)',
      alignItems: 'center',
      justifyContent: 'center',
    },
    copyBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 7,
      borderRadius: 10,
      backgroundColor: `${colors.accent.blue}16`,
      borderWidth: 0.5,
      borderColor: `${colors.accent.blue}35`,
    },
    copyBtnActive: {
      backgroundColor: 'rgba(16, 185, 129, 0.14)',
      borderColor: 'rgba(16, 185, 129, 0.4)',
    },
    copyText: {
      color: colors.accent.blue,
      fontSize: 11.5,
      fontWeight: '700',
    },
  });
