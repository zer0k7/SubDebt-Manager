import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { getCurrencyByCode } from '../../constants/currencies';
import { useTheme } from '../../hooks/useTheme';
import {
  LedgerDirection,
  normalizePersonKey,
  PersonLedgerSummary,
} from '../../utils/personLedger';
import { pickDeviceContact } from '../../utils/contactPicker';
import { GlassButton } from '../GlassButton';
import { MotionSheet } from '../MotionSheet';

export interface AddContactPayload {
  personName: string;
  phoneNumber?: string;
  openingDirection?: LedgerDirection;
  openingAmount?: number;
  openingNote?: string;
}

interface AddContactSheetProps {
  visible: boolean;
  existingLedgers: PersonLedgerSummary[];
  currencyCode: string;
  onClose: () => void;
  onSelectExisting: (ledger: PersonLedgerSummary) => void;
  onCreate: (payload: AddContactPayload) => Promise<void>;
}

export const AddContactSheet: React.FC<AddContactSheetProps> = ({
  visible,
  existingLedgers,
  currencyCode,
  onClose,
  onSelectExisting,
  onCreate,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const nameRef = useRef<TextInput>(null);
  const phoneRef = useRef<TextInput>(null);
  const amountRef = useRef<TextInput>(null);
  const noteRef = useRef<TextInput>(null);

  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [openingMode, setOpeningMode] = useState<'none' | LedgerDirection>('none');
  const [amountStr, setAmountStr] = useState('');
  const [note, setNote] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [pickingContact, setPickingContact] = useState(false);

  const handlePickFromPhonebook = async () => {
    if (pickingContact) return;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setPickingContact(true);
    setError('');
    try {
      const result = await pickDeviceContact();
      if (result.status === 'selected') {
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
        setName(result.contact.name);
        if (result.contact.phoneNumber) {
          setPhone(result.contact.phoneNumber);
        }
      } else if (
        result.status === 'denied' ||
        result.status === 'unsupported' ||
        result.status === 'error'
      ) {
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Warning);
        setError(result.message);
      }
    } finally {
      setPickingContact(false);
    }
  };

  useEffect(() => {
    if (visible) {
      setName('');
      setPhone('');
      setOpeningMode('none');
      setAmountStr('');
      setNote('');
      setError('');
      setSaving(false);
    }
  }, [visible]);

  const currencySymbol = getCurrencyByCode(currencyCode).symbol;
  const normalizedInput = normalizePersonKey(name);

  const exactMatch = useMemo(() => {
    if (!normalizedInput) return null;
    return existingLedgers.find((item) => item.personKey === normalizedInput) || null;
  }, [existingLedgers, normalizedInput]);

  const recentMatches = useMemo(() => {
    if (!normalizedInput) return existingLedgers.slice(0, 6);
    return existingLedgers
      .filter(
        (item) =>
          item.personKey.includes(normalizedInput) ||
          (item.phoneNumber && item.phoneNumber.includes(name.trim()))
      )
      .slice(0, 6);
  }, [existingLedgers, name, normalizedInput]);

  const handleSubmit = async () => {
    const cleanName = name.trim();
    if (!cleanName) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      setError('Enter a contact name.');
      nameRef.current?.focus();
      return;
    }

    if (exactMatch) {
      Haptics.selectionAsync();
      onClose();
      onSelectExisting(exactMatch);
      return;
    }

    let openingAmount: number | undefined;
    if (openingMode !== 'none') {
      const parsed = Number(amountStr.trim());
      if (!amountStr.trim() || isNaN(parsed) || parsed <= 0) {
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
        setError('Enter a valid opening amount or pick Skip.');
        amountRef.current?.focus();
        return;
      }
      openingAmount = parsed;
    }

    setSaving(true);
    try {
      await onCreate({
        personName: cleanName,
        phoneNumber: phone.trim() || undefined,
        openingDirection: openingMode === 'none' ? undefined : openingMode,
        openingAmount,
        openingNote: note.trim() || undefined,
      });
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      onClose();
    } catch {
      setError('Unable to add contact. Try again.');
    } finally {
      setSaving(false);
    }
  };

  const accent =
    openingMode === 'gave'
      ? colors.accent.red
      : openingMode === 'got'
      ? colors.accent.green
      : colors.accent.blue;

  return (
    <MotionSheet
      visible={visible}
      onClose={onClose}
      accessibilityLabel="Add contact ledger"
      sheetStyle={styles.sheetPadding}
    >
      <ScrollView
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
        bounces={false}
        contentContainerStyle={styles.scrollContent}
      >
        <View style={styles.header}>
          <View style={styles.headerText}>
            <Text style={styles.title}>Add Contact</Text>
            <Text style={styles.subtitle}>Start a running ledger with balance graph</Text>
          </View>
          <TouchableOpacity
            style={styles.closeBtn}
            onPress={onClose}
            accessibilityRole="button"
            accessibilityLabel="Close add contact sheet"
          >
            <Ionicons name="close" size={18} color={colors.text.tertiary} />
          </TouchableOpacity>
        </View>

        <TouchableOpacity
          style={[
            styles.phonebookBtn,
            {
              backgroundColor: colors.accent.alpha(isDark ? 0.14 : 0.08),
              borderColor: colors.accent.alpha(isDark ? 0.36 : 0.24),
            },
          ]}
          onPress={handlePickFromPhonebook}
          disabled={pickingContact}
          activeOpacity={0.8}
          accessibilityRole="button"
          accessibilityLabel="Pick contact from phonebook"
        >
          <Ionicons name="book-outline" size={16} color={colors.accent.blue} />
          <Text style={[styles.phonebookBtnText, { color: colors.accent.blue }]}>
            {pickingContact ? 'Opening Contacts...' : 'Pick from Phonebook'}
          </Text>
          <Ionicons name="chevron-forward" size={14} color={colors.accent.blue} />
        </TouchableOpacity>

        <View style={styles.fieldGroup}>
          <Text style={styles.label}>CONTACT NAME</Text>
          <TextInput
            ref={nameRef}
            style={[styles.input, error && !name.trim() && { borderColor: colors.accent.red }]}
            placeholder="e.g. Rahul, Mom, Flatmate"
            placeholderTextColor={colors.text.muted}
            value={name}
            autoFocus
            returnKeyType="next"
            onSubmitEditing={() => phoneRef.current?.focus()}
            onChangeText={(val) => {
              setName(val);
              if (error) setError('');
            }}
            accessibilityLabel="Contact name"
          />
        </View>

        {recentMatches.length > 0 ? (
          <View style={styles.matchesWrap}>
            <Text style={styles.matchLabel}>
              {exactMatch ? 'EXISTING LEDGER FOUND' : 'OPEN EXISTING'}
            </Text>
            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.matchesScroll}
            >
              {recentMatches.map((item) => {
                const isExact = exactMatch?.personKey === item.personKey;
                return (
                  <TouchableOpacity
                    key={item.personKey}
                    style={[
                      styles.matchChip,
                      isExact && {
                        borderColor: colors.accent.blue,
                        backgroundColor: colors.accent.alpha(isDark ? 0.2 : 0.12),
                      },
                    ]}
                    onPress={() => {
                      Haptics.selectionAsync();
                      onClose();
                      onSelectExisting(item);
                    }}
                    accessibilityRole="button"
                    accessibilityLabel={`Open ledger for ${item.displayName}`}
                  >
                    <Ionicons
                      name="person-outline"
                      size={12}
                      color={isExact ? colors.accent.blue : colors.text.secondary}
                    />
                    <Text
                      style={[
                        styles.matchChipText,
                        isExact && { color: colors.accent.blue, fontWeight: '800' },
                      ]}
                      numberOfLines={1}
                    >
                      {item.displayName}
                    </Text>
                  </TouchableOpacity>
                );
              })}
            </ScrollView>
          </View>
        ) : null}

        <View style={styles.fieldGroup}>
          <Text style={styles.label}>PHONE (OPTIONAL)</Text>
          <TextInput
            ref={phoneRef}
            style={styles.input}
            placeholder="Number for quick call"
            placeholderTextColor={colors.text.muted}
            keyboardType="phone-pad"
            returnKeyType={openingMode === 'none' ? 'done' : 'next'}
            value={phone}
            onChangeText={setPhone}
            onSubmitEditing={() => {
              if (openingMode !== 'none') amountRef.current?.focus();
              else handleSubmit();
            }}
            accessibilityLabel="Phone number"
          />
        </View>

        {!exactMatch ? (
          <>
            <View style={styles.fieldGroup}>
              <Text style={styles.label}>OPENING ENTRY (OPTIONAL)</Text>
              <View style={styles.openingRow} accessibilityRole="radiogroup">
                {[
                  { key: 'none', label: 'Skip', color: colors.accent.blue },
                  { key: 'gave', label: 'You Gave', color: colors.accent.red },
                  { key: 'got', label: 'You Got', color: colors.accent.green },
                ].map((opt) => {
                  const active = openingMode === opt.key;
                  return (
                    <TouchableOpacity
                      key={opt.key}
                      style={[
                        styles.openingPill,
                        active && {
                          backgroundColor: `${opt.color}1F`,
                          borderColor: `${opt.color}66`,
                        },
                      ]}
                      onPress={() => {
                        Haptics.selectionAsync();
                        setOpeningMode(opt.key as 'none' | LedgerDirection);
                        if (error) setError('');
                      }}
                      accessibilityRole="radio"
                      accessibilityState={{ checked: active }}
                    >
                      <Text
                        style={[
                          styles.openingPillText,
                          active && { color: opt.color, fontWeight: '800' },
                        ]}
                      >
                        {opt.label}
                      </Text>
                    </TouchableOpacity>
                  );
                })}
              </View>
            </View>

            {openingMode !== 'none' ? (
              <View style={styles.openingFields}>
                <View style={[styles.amountWrap, { borderColor: `${accent}66` }]}>
                  <Text style={[styles.currencyTag, { color: accent }]}>{currencySymbol}</Text>
                  <TextInput
                    ref={amountRef}
                    style={styles.amountInput}
                    placeholder="0.00"
                    placeholderTextColor={colors.text.muted}
                    keyboardType="decimal-pad"
                    returnKeyType="next"
                    value={amountStr}
                    onSubmitEditing={() => noteRef.current?.focus()}
                    onChangeText={(val) => {
                      setAmountStr(val.replace(/[^0-9.]/g, ''));
                      if (error) setError('');
                    }}
                    accessibilityLabel={`Opening amount in ${currencyCode}`}
                  />
                </View>

                <TextInput
                  ref={noteRef}
                  style={styles.input}
                  placeholder="Note (e.g. Opening balance, Rent)"
                  placeholderTextColor={colors.text.muted}
                  returnKeyType="done"
                  value={note}
                  onChangeText={setNote}
                  onSubmitEditing={handleSubmit}
                  accessibilityLabel="Opening entry note"
                />
              </View>
            ) : null}
          </>
        ) : null}

        {error ? (
          <Text style={styles.errorText} accessibilityLiveRegion="polite" accessibilityRole="alert">
            {error}
          </Text>
        ) : null}

        <GlassButton
          title={
            exactMatch
              ? `Open ${exactMatch.displayName}`
              : saving
              ? 'Creating...'
              : openingMode === 'none'
              ? 'Open Empty Ledger'
              : openingMode === 'gave'
              ? 'Create & Save You Gave'
              : 'Create & Save You Got'
          }
          variant={openingMode === 'gave' && !exactMatch ? 'danger' : 'primary'}
          size="large"
          loading={saving}
          onPress={handleSubmit}
          gradientColors={
            !exactMatch && openingMode === 'got'
              ? [colors.accent.green, colors.accent.green]
              : undefined
          }
        />
      </ScrollView>
    </MotionSheet>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    sheetPadding: {
      paddingHorizontal: 18,
    },
    scrollContent: {
      gap: 11,
      paddingBottom: 6,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 10,
    },
    headerText: {
      flex: 1,
    },
    title: {
      color: colors.text.primary,
      fontSize: 18,
      fontWeight: '800',
    },
    subtitle: {
      color: colors.text.muted,
      fontSize: 11.5,
      marginTop: 1,
    },
    closeBtn: {
      width: 32,
      height: 32,
      borderRadius: 16,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignItems: 'center',
      justifyContent: 'center',
    },
    fieldGroup: {
      gap: 5,
    },
    label: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '800',
      letterSpacing: 0.6,
    },
    phonebookBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 8,
      paddingVertical: 10,
      paddingHorizontal: 14,
      borderRadius: 12,
      borderWidth: 1,
    },
    phonebookBtnText: {
      flex: 1,
      fontSize: 13,
      fontWeight: '700',
    },
    input: {
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      borderRadius: 12,
      paddingHorizontal: 12,
      paddingVertical: 10,
      color: colors.text.primary,
      fontSize: 14,
    },
    matchesWrap: {
      gap: 5,
    },
    matchLabel: {
      color: colors.text.muted,
      fontSize: 9.5,
      fontWeight: '700',
      letterSpacing: 0.6,
    },
    matchesScroll: {
      gap: 6,
    },
    matchChip: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 5,
      paddingHorizontal: 10,
      paddingVertical: 6,
      borderRadius: 9,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    matchChipText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '600',
      maxWidth: 130,
    },
    openingRow: {
      flexDirection: 'row',
      gap: 8,
    },
    openingPill: {
      flex: 1,
      alignItems: 'center',
      paddingVertical: 8,
      borderRadius: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    openingPillText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '700',
    },
    openingFields: {
      gap: 8,
    },
    amountWrap: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      borderRadius: 12,
      borderWidth: 1.5,
      backgroundColor: colors.glass.card,
      paddingHorizontal: 12,
      height: 48,
    },
    currencyTag: {
      fontSize: 18,
      fontWeight: '800',
    },
    amountInput: {
      flex: 1,
      color: colors.text.primary,
      fontSize: 20,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    errorText: {
      color: colors.accent.red,
      fontSize: 12,
      fontWeight: '600',
    },
  });
