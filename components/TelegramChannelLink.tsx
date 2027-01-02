import React from 'react';
import { Alert, Image, Linking, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { subscriptionLogos } from '../constants/brandAssets';
import { TELEGRAM_CHANNEL, TELEGRAM_URL } from '../constants/links';
import { useTheme } from '../hooks/useTheme';

function openChannel() {
  Linking.openURL(TELEGRAM_URL).catch(() => {
    Alert.alert('Could not open Telegram', `Open ${TELEGRAM_URL} in your browser.`);
  });
}

export function TelegramChannelLink({ iconSize }: { iconSize?: number }) {
  const { colors } = useTheme();
  return (
    <TouchableOpacity
      accessibilityRole="link"
      accessibilityLabel={`SubDebt updates on Telegram, @${TELEGRAM_CHANNEL}`}
      onPress={openChannel}
      activeOpacity={0.75}
      style={iconSize ? [styles.iconButton, { width: iconSize, height: iconSize, borderRadius: iconSize / 2, backgroundColor: colors.glass.card, borderColor: colors.glass.cardBorder }] : [styles.row, { backgroundColor: colors.accent.alpha(0.09) }]}
      hitSlop={iconSize ? 4 : undefined}
    >
      <Image source={subscriptionLogos.telegram} style={iconSize ? styles.mark : styles.largeMark} fadeDuration={0} />
      {!iconSize && (
        <>
          <View style={styles.copy}>
            <Text style={[styles.title, { color: colors.text.primary }]}>Telegram updates</Text>
            <Text style={[styles.handle, { color: colors.text.secondary }]}>@{TELEGRAM_CHANNEL}</Text>
          </View>
          <Ionicons name="open-outline" size={17} color={colors.text.secondary} />
        </>
      )}
    </TouchableOpacity>
  );
}

const styles = StyleSheet.create({
  iconButton: { alignItems: 'center', justifyContent: 'center', borderWidth: 1 },
  mark: { width: 23, height: 23 },
  largeMark: { width: 30, height: 30 },
  row: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 14,
    gap: 12,
    paddingHorizontal: 14,
    paddingVertical: 11,
  },
  copy: { flex: 1, gap: 2 },
  title: { fontSize: 14, fontWeight: '700' },
  handle: { fontSize: 12 },
});
