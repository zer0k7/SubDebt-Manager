import React, { useMemo } from 'react';
import { View, Text, StyleSheet, ScrollView, TouchableOpacity } from 'react-native';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { useDebts } from '../../hooks/useDebts';
import { useCredits } from '../../hooks/useCredits';
import { useCurrency } from '../../hooks/useCurrency';
import { buildPersonLedgers } from '../../utils/personLedger';

interface ContactSuggestionsStripProps {
  query: string;
  onSelectContact: (name: string, phone?: string) => void;
}

export const ContactSuggestionsStrip: React.FC<ContactSuggestionsStripProps> = ({
  query,
  onSelectContact,
}) => {
  const { colors } = useTheme();
  const { rawDebts } = useDebts();
  const { rawCredits } = useCredits();
  const { convertAmount } = useCurrency();
  const styles = getStyles(colors);

  const suggestions = useMemo(() => {
    const ledgers = buildPersonLedgers(rawDebts, rawCredits, (amt, cur) => convertAmount(amt, cur));
    const trimmed = query.trim().toLowerCase();
    const filtered = trimmed
      ? ledgers.filter((l) => l.displayName.toLowerCase().includes(trimmed))
      : ledgers;
    return filtered.slice(0, 8);
  }, [rawDebts, rawCredits, query, convertAmount]);

  if (suggestions.length === 0) return null;

  return (
    <View style={styles.wrap}>
      <Text style={styles.label}>RECENT CONTACTS (TAP TO AUTO-FILL)</Text>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.scroll}>
        {suggestions.map((contact) => {
          const isExact = contact.displayName.toLowerCase() === query.trim().toLowerCase();
          return (
            <TouchableOpacity
              key={contact.personKey}
              style={[styles.pill, isExact && styles.pillActive]}
              onPress={() => {
                Haptics.selectionAsync();
                onSelectContact(contact.displayName, contact.phoneNumber);
              }}
              activeOpacity={0.78}
            >
              <Text style={[styles.pillText, isExact && styles.pillTextActive]} numberOfLines={1}>
                {contact.displayName}
              </Text>
            </TouchableOpacity>
          );
        })}
      </ScrollView>
    </View>
  );
};

const getStyles = (colors: any) =>
  StyleSheet.create({
    wrap: {
      gap: 6,
      marginTop: -4,
      marginBottom: 8,
    },
    label: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '700',
      letterSpacing: 0.6,
    },
    scroll: {
      gap: 8,
      paddingRight: 8,
    },
    pill: {
      paddingHorizontal: 11,
      paddingVertical: 6,
      borderRadius: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    pillActive: {
      borderColor: colors.accent.blue,
      backgroundColor: `${colors.accent.blue}18`,
    },
    pillText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '600',
      maxWidth: 140,
    },
    pillTextActive: {
      color: colors.accent.blue,
      fontWeight: '700',
    },
  });
