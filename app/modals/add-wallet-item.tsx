import React, { useState, useEffect, useMemo } from 'react';
import {
  View,
  Text,
  StyleSheet,
  TextInput,
  TouchableOpacity,
  ScrollView,
  Image,
  Switch,
  Platform,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import * as Crypto from 'expo-crypto';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { useWallet } from '../../hooks/useWallet';
import {
  WalletCategory,
  WalletCustomField,
  WalletItem,
  WALLET_CATEGORIES,
  WALLET_CARD_THEMES,
  ID_DOCUMENT_PRESETS,
  CARD_NETWORK_LABELS,
  getWalletCategoryMeta,
} from '../../constants/wallet';
import { detectCardNetwork, formatExpiryInput } from '../../utils/walletHelpers';
import { pickWalletPhotoFromGallery, takeWalletPhoto } from '../../utils/walletPhotos';
import { AmbientBackground } from '../../components/AmbientBackground';
import { FormScrollView } from '../../components/FormScrollView';
import { GlassButton } from '../../components/GlassButton';
import { AppPopup } from '../../components/AppPopup';
import { WalletCardVisual } from '../../components/wallet/WalletCardVisual';

export default function AddWalletItemModal() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const { itemId, initialCategory } = useLocalSearchParams<{
    itemId?: string;
    initialCategory?: WalletCategory;
  }>();
  const { items, addItem, editItem } = useWallet();

  const existingItem = useMemo(
    () => (itemId ? items.find((i) => i.id === itemId) : undefined),
    [items, itemId]
  );

  const [category, setCategory] = useState<WalletCategory>(
    existingItem?.category || initialCategory || 'debit_card'
  );
  const [label, setLabel] = useState(existingItem?.label || '');
  const [issuerName, setIssuerName] = useState(existingItem?.issuerName || '');
  const [holderName, setHolderName] = useState(existingItem?.holderName || '');
  const [cardNumber, setCardNumber] = useState(existingItem?.cardNumber || '');
  const [expiryDate, setExpiryDate] = useState(existingItem?.expiryDate || '');
  const [cvv, setCvv] = useState(existingItem?.cvv || '');
  const [atmPin, setAtmPin] = useState(existingItem?.atmPin || '');
  const [secondarySecretLabel, setSecondarySecretLabel] = useState(
    existingItem?.secondarySecretLabel || ''
  );
  const [secondarySecret, setSecondarySecret] = useState(existingItem?.secondarySecret || '');
  const [creditLimit, setCreditLimit] = useState(existingItem?.creditLimit || '');
  const [statementDay, setStatementDay] = useState(existingItem?.statementDay || '');
  const [cardThemeColor, setCardThemeColor] = useState(
    existingItem?.cardThemeColor || WALLET_CARD_THEMES[0].id
  );
  const [frontImageUri, setFrontImageUri] = useState<string | undefined>(
    existingItem?.frontImageUri
  );
  const [backImageUri, setBackImageUri] = useState<string | undefined>(
    existingItem?.backImageUri
  );
  const [customFields, setCustomFields] = useState<WalletCustomField[]>(
    existingItem?.customFields || []
  );
  const [notes, setNotes] = useState(existingItem?.notes || '');

  const [showCvv, setShowCvv] = useState(false);
  const [showPin, setShowPin] = useState(false);
  const [showSecondary, setShowSecondary] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [hydratedEditId, setHydratedEditId] = useState<string | null>(null);

  useEffect(() => {
    if (existingItem && hydratedEditId !== existingItem.id) {
      setCategory(existingItem.category);
      setLabel(existingItem.label);
      setIssuerName(existingItem.issuerName);
      setHolderName(existingItem.holderName || '');
      setCardNumber(existingItem.cardNumber || '');
      setExpiryDate(existingItem.expiryDate || '');
      setCvv(existingItem.cvv || '');
      setAtmPin(existingItem.atmPin || '');
      setSecondarySecretLabel(existingItem.secondarySecretLabel || '');
      setSecondarySecret(existingItem.secondarySecret || '');
      setCreditLimit(existingItem.creditLimit || '');
      setStatementDay(existingItem.statementDay || '');
      setCardThemeColor(existingItem.cardThemeColor || WALLET_CARD_THEMES[0].id);
      setFrontImageUri(existingItem.frontImageUri);
      setBackImageUri(existingItem.backImageUri);
      setCustomFields(existingItem.customFields || []);
      setNotes(existingItem.notes || '');
      setHydratedEditId(existingItem.id);
    }
  }, [existingItem, hydratedEditId]);

  const catMeta = getWalletCategoryMeta(category);
  const detectedNetwork = useMemo(() => detectCardNetwork(cardNumber), [cardNumber]);

  const previewItem: WalletItem = useMemo(
    () => ({
      id: existingItem?.id || 'preview',
      category,
      label: label.trim() || catMeta.label,
      issuerName: issuerName.trim() || catMeta.issuerPlaceholder.replace(/^e\.g\.\s*/i, ''),
      holderName: holderName.trim() || undefined,
      network: catMeta.isPaymentCard ? detectedNetwork : 'other',
      cardNumber: cardNumber.trim() || undefined,
      expiryDate: expiryDate.trim() || undefined,
      cardThemeColor,
      createdAt: '',
      updatedAt: '',
    }),
    [existingItem?.id, category, label, catMeta, issuerName, holderName, detectedNetwork, cardNumber, expiryDate, cardThemeColor]
  );

  const handlePhotoAction = async (side: 'front' | 'back', source: 'camera' | 'gallery') => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const res =
      source === 'camera' ? await takeWalletPhoto() : await pickWalletPhotoFromGallery();
    if (res.error) {
      setErrorMessage(res.error);
      return;
    }
    if (res.uri) {
      if (side === 'front') setFrontImageUri(res.uri);
      else setBackImageUri(res.uri);
    }
  };

  const addCustomFieldRow = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setCustomFields((prev) => [
      ...prev,
      { id: Crypto.randomUUID(), label: '', value: '', sensitive: false },
    ]);
  };

  const updateCustomField = (id: string, patch: Partial<WalletCustomField>) => {
    setCustomFields((prev) =>
      prev.map((field) => (field.id === id ? { ...field, ...patch } : field))
    );
  };

  const removeCustomField = (id: string) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    setCustomFields((prev) => prev.filter((f) => f.id !== id));
  };

  const handleSave = async () => {
    if (!label.trim() && !issuerName.trim()) {
      setErrorMessage('Please enter at least a Card / Document Name or Issuer.');
      return;
    }

    setSaving(true);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);

    try {
      const payload = {
        category,
        label: label.trim() || issuerName.trim() || catMeta.label,
        issuerName: issuerName.trim() || label.trim() || catMeta.label,
        holderName,
        network: catMeta.isPaymentCard ? detectedNetwork : ('other' as const),
        cardNumber,
        expiryDate,
        cvv,
        atmPin,
        secondarySecretLabel,
        secondarySecret,
        creditLimit,
        statementDay,
        frontImageUri,
        backImageUri,
        customFields,
        notes,
        cardThemeColor,
      };

      if (existingItem) {
        await editItem(existingItem.id, payload);
      } else {
        await addItem(payload);
      }
      router.back();
    } catch {
      setErrorMessage('Unable to save vault item securely. Please try again.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <SafeAreaView style={styles.container}>
      <AmbientBackground />

      <View style={styles.header}>
        <TouchableOpacity style={styles.closeBtn} onPress={() => router.back()}>
          <Ionicons name="close" size={20} color={colors.text.primary} />
        </TouchableOpacity>
        <Text style={styles.headerTitle}>
          {existingItem ? 'Edit Wallet Item' : 'Add to Wallet Vault'}
        </Text>
        <View style={{ width: 38 }} />
      </View>

      <FormScrollView contentContainerStyle={styles.scrollContent} extraKeyboardSpace={32}>
        <WalletCardVisual item={previewItem} revealed compact hideActions style={styles.livePreview} />

        <Text style={styles.sectionLabel}>CATEGORY</Text>
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.catScroll}
        >
          {WALLET_CATEGORIES.map((cat) => {
            const active = category === cat.id;
            return (
              <TouchableOpacity
                key={cat.id}
                style={[styles.catChip, active && styles.catChipActive]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setCategory(cat.id);
                }}
              >
                <Ionicons
                  name={cat.icon as any}
                  size={15}
                  color={active ? '#FFFFFF' : colors.text.secondary}
                />
                <Text style={[styles.catChipText, active && styles.catChipTextActive]}>
                  {cat.label}
                </Text>
              </TouchableOpacity>
            );
          })}
        </ScrollView>

        {category === 'id_doc' ? (
          <View style={styles.presetBlock}>
            <Text style={styles.inputLabel}>QUICK ID TEMPLATES</Text>
            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.presetScroll}
            >
              {ID_DOCUMENT_PRESETS.map((preset) => (
                <TouchableOpacity
                  key={preset.label}
                  style={styles.presetPill}
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    setLabel(preset.label);
                    setIssuerName(preset.issuerName);
                  }}
                >
                  <Text style={styles.presetPillText}>{preset.label}</Text>
                </TouchableOpacity>
              ))}
            </ScrollView>
          </View>
        ) : null}

        <Text style={styles.sectionLabel}>CARD FINISH</Text>
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.themeScroll}
        >
          {WALLET_CARD_THEMES.map((theme) => {
            const selected = cardThemeColor === theme.id;
            return (
              <TouchableOpacity
                key={theme.id}
                style={[
                  styles.swatchChip,
                  selected && { borderColor: colors.accent.blue, backgroundColor: `${colors.accent.blue}15` },
                ]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setCardThemeColor(theme.id);
                }}
              >
                <View style={[styles.swatchDot, { backgroundColor: theme.primary }]} />
                <Text style={styles.swatchName}>{theme.name}</Text>
              </TouchableOpacity>
            );
          })}
        </ScrollView>

        <View style={styles.formCard}>
          <Text style={styles.inputLabel}>{catMeta.issuerLabel}</Text>
          <TextInput
            style={styles.input}
            placeholder={catMeta.issuerPlaceholder}
            placeholderTextColor={colors.text.muted}
            value={issuerName}
            onChangeText={setIssuerName}
          />

          <Text style={styles.inputLabel}>CARD / DOCUMENT NICKNAME</Text>
          <TextInput
            style={styles.input}
            placeholder={
              catMeta.isPaymentCard
                ? 'e.g. Millennia Debit, Platinum Credit'
                : 'e.g. Personal PAN, Office Access'
            }
            placeholderTextColor={colors.text.muted}
            value={label}
            onChangeText={setLabel}
          />

          <View style={styles.labelRow}>
            <Text style={styles.inputLabel}>{catMeta.numberLabel.toUpperCase()}</Text>
            {catMeta.isPaymentCard && detectedNetwork !== 'other' ? (
              <View style={styles.networkPill}>
                <Text style={styles.networkPillText}>{CARD_NETWORK_LABELS[detectedNetwork]}</Text>
              </View>
            ) : null}
          </View>
          <TextInput
            style={styles.input}
            placeholder={catMeta.numberPlaceholder}
            placeholderTextColor={colors.text.muted}
            keyboardType={catMeta.isPaymentCard ? 'number-pad' : 'default'}
            value={cardNumber}
            onChangeText={(val) =>
              setCardNumber(catMeta.isPaymentCard ? val.replace(/[^\d\s]/g, '').slice(0, 23) : val)
            }
          />

          <View style={styles.twoColRow}>
            <View style={styles.halfCol}>
              <Text style={styles.inputLabel}>
                {catMeta.isPaymentCard ? 'EXPIRY (MM/YY)' : 'VALID UNTIL / YEAR'}
              </Text>
              <TextInput
                style={styles.input}
                placeholder={catMeta.isPaymentCard ? 'MM/YY' : 'Optional'}
                placeholderTextColor={colors.text.muted}
                keyboardType={catMeta.isPaymentCard ? 'number-pad' : 'default'}
                value={expiryDate}
                onChangeText={(val) =>
                  setExpiryDate(catMeta.isPaymentCard ? formatExpiryInput(val) : val)
                }
              />
            </View>

            <View style={styles.halfCol}>
              <Text style={styles.inputLabel}>HOLDER NAME</Text>
              <TextInput
                style={styles.input}
                placeholder="Name on card / ID"
                placeholderTextColor={colors.text.muted}
                value={holderName}
                onChangeText={setHolderName}
              />
            </View>
          </View>
        </View>

        <View style={styles.formCard}>
          <Text style={styles.cardGroupHeader}>SECURITY PINS & CREDENTIALS (ENCRYPTED)</Text>

          <View style={styles.twoColRow}>
            <View style={styles.halfCol}>
              <Text style={styles.inputLabel}>CVV / CVC</Text>
              <View style={styles.secretInputWrap}>
                <TextInput
                  style={styles.secretInput}
                  placeholder="Optional"
                  placeholderTextColor={colors.text.muted}
                  keyboardType="number-pad"
                  secureTextEntry={!showCvv}
                  maxLength={6}
                  value={cvv}
                  onChangeText={setCvv}
                />
                <TouchableOpacity onPress={() => setShowCvv((prev) => !prev)}>
                  <Ionicons
                    name={showCvv ? 'eye-off-outline' : 'eye-outline'}
                    size={17}
                    color={colors.text.muted}
                  />
                </TouchableOpacity>
              </View>
            </View>

            <View style={styles.halfCol}>
              <Text style={styles.inputLabel}>ATM PIN</Text>
              <View style={styles.secretInputWrap}>
                <TextInput
                  style={styles.secretInput}
                  placeholder="4-6 digits"
                  placeholderTextColor={colors.text.muted}
                  keyboardType="number-pad"
                  secureTextEntry={!showPin}
                  maxLength={8}
                  value={atmPin}
                  onChangeText={setAtmPin}
                />
                <TouchableOpacity onPress={() => setShowPin((prev) => !prev)}>
                  <Ionicons
                    name={showPin ? 'eye-off-outline' : 'eye-outline'}
                    size={17}
                    color={colors.text.muted}
                  />
                </TouchableOpacity>
              </View>
            </View>
          </View>

          <Text style={styles.inputLabel}>EXTRA PIN / PASSCODE (OPTIONAL)</Text>
          <View style={styles.twoColRow}>
            <TextInput
              style={[styles.input, { flex: 1 }]}
              placeholder="Label (e.g. UPI PIN)"
              placeholderTextColor={colors.text.muted}
              value={secondarySecretLabel}
              onChangeText={setSecondarySecretLabel}
            />
            <View style={[styles.secretInputWrap, { flex: 1 }]}>
              <TextInput
                style={styles.secretInput}
                placeholder="Value / PIN"
                placeholderTextColor={colors.text.muted}
                secureTextEntry={!showSecondary}
                value={secondarySecret}
                onChangeText={setSecondarySecret}
              />
              <TouchableOpacity onPress={() => setShowSecondary((prev) => !prev)}>
                <Ionicons
                  name={showSecondary ? 'eye-off-outline' : 'eye-outline'}
                  size={17}
                  color={colors.text.muted}
                />
              </TouchableOpacity>
            </View>
          </View>

          {category === 'credit_card' ? (
            <View style={styles.twoColRow}>
              <View style={styles.halfCol}>
                <Text style={styles.inputLabel}>CREDIT LIMIT</Text>
                <TextInput
                  style={styles.input}
                  placeholder="e.g. ₹2,50,000"
                  placeholderTextColor={colors.text.muted}
                  value={creditLimit}
                  onChangeText={setCreditLimit}
                />
              </View>
              <View style={styles.halfCol}>
                <Text style={styles.inputLabel}>BILLING / DUE DAY</Text>
                <TextInput
                  style={styles.input}
                  placeholder="e.g. Bill 15th · Due 4th"
                  placeholderTextColor={colors.text.muted}
                  value={statementDay}
                  onChangeText={setStatementDay}
                />
              </View>
            </View>
          ) : null}
        </View>

        <View style={styles.formCard}>
          <View style={styles.labelRow}>
            <Text style={styles.cardGroupHeader}>CUSTOM FIELDS</Text>
            <TouchableOpacity style={styles.inlineAddBtn} onPress={addCustomFieldRow}>
              <Ionicons name="add-circle-outline" size={16} color={colors.accent.blue} />
              <Text style={styles.inlineAddBtnText}>Add Field</Text>
            </TouchableOpacity>
          </View>

          {customFields.length === 0 ? (
            <Text style={styles.helperHint}>
              Add extra fields like Customer ID, IFSC, Passport File No., DOB, or Locker No.
            </Text>
          ) : (
            <View style={styles.customFieldsList}>
              {customFields.map((field) => (
                <View key={field.id} style={styles.customFieldItem}>
                  <View style={styles.twoColRow}>
                    <TextInput
                      style={[styles.input, { flex: 1, marginBottom: 0 }]}
                      placeholder="Field Name"
                      placeholderTextColor={colors.text.muted}
                      value={field.label}
                      onChangeText={(txt) => updateCustomField(field.id, { label: txt })}
                    />
                    <TextInput
                      style={[styles.input, { flex: 1.2, marginBottom: 0 }]}
                      placeholder="Value"
                      placeholderTextColor={colors.text.muted}
                      value={field.value}
                      onChangeText={(txt) => updateCustomField(field.id, { value: txt })}
                    />
                  </View>
                  <View style={styles.customFieldFooter}>
                    <View style={styles.maskToggleWrap}>
                      <Switch
                        value={Boolean(field.sensitive)}
                        onValueChange={(val) => updateCustomField(field.id, { sensitive: val })}
                        trackColor={{ false: 'rgba(128,128,128,0.25)', true: `${colors.accent.blue}80` }}
                        thumbColor={field.sensitive ? colors.accent.blue : '#CBD5E1'}
                      />
                      <Text style={styles.maskToggleLabel}>Mask as sensitive</Text>
                    </View>
                    <TouchableOpacity onPress={() => removeCustomField(field.id)}>
                      <Ionicons name="trash-outline" size={17} color={colors.accent.red} />
                    </TouchableOpacity>
                  </View>
                </View>
              ))}
            </View>
          )}
        </View>

        <View style={styles.formCard}>
          <Text style={styles.cardGroupHeader}>CARD / DOCUMENT PHOTOS (OPTIONAL)</Text>
          <View style={styles.photoSlotsRow}>
            {(
              [
                { side: 'front', title: 'Front Side', uri: frontImageUri, clear: () => setFrontImageUri(undefined) },
                { side: 'back', title: 'Back Side', uri: backImageUri, clear: () => setBackImageUri(undefined) },
              ] as const
            ).map((slot) => (
              <View key={slot.side} style={styles.photoSlot}>
                <Text style={styles.photoSlotTitle}>{slot.title}</Text>
                {slot.uri ? (
                  <View style={styles.photoPreviewBox}>
                    <Image source={{ uri: slot.uri }} style={styles.photoPreviewImg} resizeMode="cover" />
                    <TouchableOpacity style={styles.removePhotoBtn} onPress={slot.clear}>
                      <Ionicons name="close" size={14} color="#FFFFFF" />
                    </TouchableOpacity>
                  </View>
                ) : (
                  <View style={styles.photoButtonsCol}>
                    <TouchableOpacity
                      style={styles.photoActionBtn}
                      onPress={() => handlePhotoAction(slot.side, 'camera')}
                    >
                      <Ionicons name="camera-outline" size={16} color={colors.accent.blue} />
                      <Text style={styles.photoActionText}>Camera</Text>
                    </TouchableOpacity>
                    <TouchableOpacity
                      style={styles.photoActionBtn}
                      onPress={() => handlePhotoAction(slot.side, 'gallery')}
                    >
                      <Ionicons name="images-outline" size={16} color={colors.accent.purple} />
                      <Text style={styles.photoActionText}>Gallery</Text>
                    </TouchableOpacity>
                  </View>
                )}
              </View>
            ))}
          </View>
        </View>

        <View style={styles.formCard}>
          <Text style={styles.inputLabel}>NOTES (OPTIONAL)</Text>
          <TextInput
            style={[styles.input, styles.notesInput]}
            placeholder="Branch address, emergency helpline, benefits, locker hint..."
            placeholderTextColor={colors.text.muted}
            multiline
            textAlignVertical="top"
            value={notes}
            onChangeText={setNotes}
          />
        </View>

        <GlassButton
          title={saving ? 'Encrypting & Saving...' : existingItem ? 'Save Changes' : 'Save to Wallet Vault'}
          onPress={handleSave}
          disabled={saving}
          style={styles.saveBtn}
        />
      </FormScrollView>

      <AppPopup
        visible={!!errorMessage}
        title="Check Details"
        message={errorMessage || ''}
        icon="alert-circle-outline"
        iconColor={colors.accent.amber}
        confirmText="OK"
        onConfirm={() => setErrorMessage(null)}
        onCancel={() => setErrorMessage(null)}
      />
    </SafeAreaView>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: {
      flex: 1,
      backgroundColor: colors.background.primary,
    },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingHorizontal: 16,
      paddingVertical: 12,
    },
    closeBtn: {
      width: 38,
      height: 38,
      borderRadius: 19,
      backgroundColor: colors.glass.card,
      alignItems: 'center',
      justifyContent: 'center',
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    headerTitle: {
      color: colors.text.primary,
      fontSize: 17,
      fontWeight: '800',
    },
    scrollContent: {
      paddingHorizontal: 16,
      paddingBottom: 40,
      gap: 14,
    },
    livePreview: {
      marginBottom: 4,
    },
    sectionLabel: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '800',
      letterSpacing: 0.8,
      marginLeft: 2,
      marginBottom: -6,
    },
    catScroll: {
      gap: 8,
      paddingVertical: 4,
    },
    catChip: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      paddingHorizontal: 12,
      paddingVertical: 8,
      borderRadius: 12,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    catChipActive: {
      backgroundColor: colors.accent.blue,
      borderColor: colors.accent.blue,
    },
    catChipText: {
      color: colors.text.secondary,
      fontSize: 12.5,
      fontWeight: '700',
    },
    catChipTextActive: {
      color: '#FFFFFF',
    },
    presetBlock: {
      gap: 6,
    },
    presetScroll: {
      gap: 8,
    },
    presetPill: {
      paddingHorizontal: 12,
      paddingVertical: 6,
      borderRadius: 10,
      backgroundColor: `${colors.accent.amber}18`,
      borderWidth: 1,
      borderColor: `${colors.accent.amber}40`,
    },
    presetPillText: {
      color: colors.accent.amber,
      fontSize: 12,
      fontWeight: '700',
    },
    themeScroll: {
      gap: 8,
      paddingVertical: 4,
    },
    swatchChip: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      paddingHorizontal: 10,
      paddingVertical: 6,
      borderRadius: 10,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    swatchDot: {
      width: 14,
      height: 14,
      borderRadius: 7,
    },
    swatchName: {
      color: colors.text.primary,
      fontSize: 11.5,
      fontWeight: '600',
    },
    formCard: {
      backgroundColor: colors.glass.card,
      borderRadius: 18,
      padding: 14,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 8,
    },
    cardGroupHeader: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '800',
      letterSpacing: 0.7,
    },
    labelRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
    },
    inputLabel: {
      color: colors.text.secondary,
      fontSize: 10.5,
      fontWeight: '700',
      letterSpacing: 0.5,
    },
    networkPill: {
      paddingHorizontal: 8,
      paddingVertical: 2,
      borderRadius: 6,
      backgroundColor: `${colors.accent.blue}1A`,
    },
    networkPillText: {
      color: colors.accent.blue,
      fontSize: 10,
      fontWeight: '800',
    },
    input: {
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : '#F8FAFC',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(255,255,255,0.1)' : '#CBD5E1',
      borderRadius: 12,
      paddingHorizontal: 12,
      paddingVertical: Platform.OS === 'ios' ? 11 : 9,
      color: colors.text.primary,
      fontSize: 14,
      fontWeight: '600',
    },
    twoColRow: {
      flexDirection: 'row',
      gap: 10,
    },
    halfCol: {
      flex: 1,
      minWidth: 0,
      gap: 6,
    },
    secretInputWrap: {
      flexDirection: 'row',
      alignItems: 'center',
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : '#F8FAFC',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(255,255,255,0.1)' : '#CBD5E1',
      borderRadius: 12,
      paddingHorizontal: 12,
      paddingVertical: Platform.OS === 'ios' ? 9 : 4,
      gap: 8,
    },
    secretInput: {
      flex: 1,
      color: colors.text.primary,
      fontSize: 14,
      fontWeight: '600',
      minWidth: 0,
    },
    inlineAddBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
    },
    inlineAddBtnText: {
      color: colors.accent.blue,
      fontSize: 12,
      fontWeight: '700',
    },
    helperHint: {
      color: colors.text.muted,
      fontSize: 12,
      lineHeight: 17,
    },
    customFieldsList: {
      gap: 10,
    },
    customFieldItem: {
      padding: 10,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255,255,255,0.03)' : 'rgba(0,0,0,0.02)',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      gap: 8,
    },
    customFieldFooter: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
    },
    maskToggleWrap: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    maskToggleLabel: {
      color: colors.text.secondary,
      fontSize: 11.5,
      fontWeight: '600',
    },
    photoSlotsRow: {
      flexDirection: 'row',
      gap: 10,
      marginTop: 2,
    },
    photoSlot: {
      flex: 1,
      gap: 6,
    },
    photoSlotTitle: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '700',
    },
    photoPreviewBox: {
      aspectRatio: 1.58,
      borderRadius: 12,
      overflow: 'hidden',
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    photoPreviewImg: {
      width: '100%',
      height: '100%',
    },
    removePhotoBtn: {
      position: 'absolute',
      top: 6,
      right: 6,
      width: 24,
      height: 24,
      borderRadius: 12,
      backgroundColor: 'rgba(239, 68, 68, 0.9)',
      alignItems: 'center',
      justifyContent: 'center',
    },
    photoButtonsCol: {
      gap: 6,
    },
    photoActionBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 6,
      paddingVertical: 10,
      borderRadius: 11,
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : '#F8FAFC',
      borderWidth: 1,
      borderColor: isDark ? 'rgba(255,255,255,0.1)' : '#CBD5E1',
    },
    photoActionText: {
      color: colors.text.primary,
      fontSize: 12,
      fontWeight: '700',
    },
    notesInput: {
      minHeight: 84,
      paddingTop: 10,
    },
    saveBtn: {
      marginTop: 4,
    },
  });
