import { useTheme } from '../../hooks/useTheme';
import React, { useState, useEffect } from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useRouter, useLocalSearchParams } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { SafeAreaView } from 'react-native-safe-area-context';
import { GlassInput } from '../../components/GlassInput';
import { GlassButton } from '../../components/GlassButton';
import { FormScrollView } from '../../components/FormScrollView';
import { AppPopup } from '../../components/AppPopup';
import { AmbientBackground } from '../../components/AmbientBackground';
import { CurrencyPicker } from '../../components/CurrencyPicker';
import { SpendingDetailsFields } from '../../components/spending/SpendingDetailsFields';
import { useDailySpending } from '../../hooks/useDailySpending';
import { pickReceiptFromGallery, takeReceiptPhoto } from '../../utils/receiptHelper';
import { ReceiptVaultModal } from '../../components/ReceiptVaultModal';
import { ReceiptAttachmentCard } from '../../components/ReceiptAttachmentCard';

export default function EditSpendingModal() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { updateEntry, deleteEntry, getEntryById, entries } = useDailySpending();
  const entry = getEntryById(id);

  const [title, setTitle] = useState('');
  const [amount, setAmount] = useState('');
  const [currency, setCurrency] = useState('INR');
  const [category, setCategory] = useState('');
  const [spentAt, setSpentAt] = useState(new Date());
  const [notes, setNotes] = useState('');
  const [receiptImage, setReceiptImage] = useState<string | null>(null);
  const [showReceiptVault, setShowReceiptVault] = useState(false);
  const [showCurrencyPicker, setShowCurrencyPicker] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [popupVisible, setPopupVisible] = useState(false);

  useEffect(() => {
    if (entry) {
      setTitle(entry.title);
      setAmount(entry.amount.toString());
      setCurrency(entry.currency);
      setCategory(entry.category);
      setSpentAt(new Date(entry.spentAt));
      setNotes(entry.notes || '');
      setReceiptImage(entry.receiptImage || null);
    }
  }, [entry]);

  if (!entry) {
    return (
      <SafeAreaView style={styles.container}>
        <AmbientBackground />
        <View style={styles.center}>
          <Text style={styles.notFound}>Spending entry not found</Text>
          <GlassButton title="Go Back" onPress={() => router.back()} />
        </View>
      </SafeAreaView>
    );
  }

  const validate = () => {
    const e: Record<string, string> = {};
    if (!title.trim()) e.title = 'What you spent on is required';
    if (!amount.trim() || isNaN(Number(amount)) || Number(amount) <= 0) e.amount = 'Valid amount is required';
    setErrors(e);
    return Object.keys(e).length === 0;
  };

  const handlePickGallery = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const uri = await pickReceiptFromGallery();
    if (uri) setReceiptImage(uri);
  };

  const handleTakePhoto = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const uri = await takeReceiptPhoto();
    if (uri) setReceiptImage(uri);
  };

  const handleSave = () => {
    if (!validate()) {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error);
      return;
    }
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    updateEntry(id, {
      title: title.trim(),
      amount: Number(amount),
      currency,
      category,
      spentAt: spentAt.toISOString(),
      notes: notes.trim() || undefined,
      receiptImage: receiptImage || undefined,
      paidFromAccountId: entry.paidFromAccountId,
      paidFromAccountName: entry.paidFromAccountName,
    });
    router.back();
  };

  const confirmDelete = () => {
    setPopupVisible(false);
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    deleteEntry(id);
    router.back();
  };

  return (
    <SafeAreaView style={styles.container}>
      <AmbientBackground />
      <View style={styles.header}>
        <TouchableOpacity onPress={() => router.back()} style={styles.closeBtn}>
          <Ionicons name="close" size={26} color={colors.text.secondary} />
        </TouchableOpacity>
        <Text style={styles.title}>Edit Spending</Text>
        <TouchableOpacity onPress={() => setPopupVisible(true)} style={styles.deleteBtn}>
          <Ionicons name="trash-outline" size={22} color={colors.accent.red} />
        </TouchableOpacity>
      </View>
      <FormScrollView contentContainerStyle={styles.content}>
          <GlassInput label="Spent On" placeholder="Tea, groceries, fuel..." value={title} onChangeText={setTitle} error={errors.title} />
          <GlassInput label="Amount" placeholder="0.00" value={amount} onChangeText={setAmount} keyboardType="decimal-pad" error={errors.amount} />
          <SpendingDetailsFields
            entries={entries}
            category={category}
            onCategory={setCategory}
            spentAt={spentAt}
            onDate={setSpentAt}
          />

          <Text style={styles.sectionLabel}>Receipt Photo Vault</Text>
          <ReceiptAttachmentCard
            receiptImage={receiptImage}
            onTakePhoto={handleTakePhoto}
            onPickGallery={handlePickGallery}
            onRemove={() => setReceiptImage(null)}
            onInspect={() => setShowReceiptVault(true)}
          />

          <GlassInput label="Notes (Optional)" placeholder="Additional details..." value={notes} onChangeText={setNotes} multiline numberOfLines={3} />
          <View style={styles.btns}>
            <GlassButton title="Save Changes" onPress={handleSave} size="large" />
            <GlassButton title="Cancel" variant="ghost" onPress={() => router.back()} size="large" />
          </View>
      </FormScrollView>
      <CurrencyPicker visible={showCurrencyPicker} selectedCode={currency} onSelect={setCurrency} onClose={() => setShowCurrencyPicker(false)} />
      <AppPopup visible={popupVisible} title="Delete Spending" message={`Are you sure you want to delete ${entry.title}?`} icon="trash-outline" iconColor={colors.accent.red} cancelText="Cancel" confirmText="Delete" isDestructive={true} onCancel={() => setPopupVisible(false)} onConfirm={confirmDelete} />

      <ReceiptVaultModal
        visible={showReceiptVault}
        onClose={() => setShowReceiptVault(false)}
        imageUri={receiptImage || undefined}
        title={title || entry.title}
        amount={Number(amount) || entry.amount}
        currency={currency}
        category={category}
        date={spentAt.toISOString()}
        notes={notes}
      />
    </SafeAreaView>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: { flex: 1, backgroundColor: colors.background.primary },
    center: { flex: 1, justifyContent: 'center', alignItems: 'center', padding: 24 },
    notFound: { color: colors.text.secondary, fontSize: 18, marginBottom: 16 },
    header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: 16, paddingTop: 8, paddingBottom: 8 },
    closeBtn: { width: 36, height: 36, borderRadius: 18, backgroundColor: colors.glass.card, justifyContent: 'center', alignItems: 'center' },
    deleteBtn: { width: 36, height: 36, borderRadius: 18, backgroundColor: 'rgba(239,83,80,0.1)', justifyContent: 'center', alignItems: 'center' },
    title: { color: colors.text.primary, fontSize: 18, fontWeight: '700' },
    content: { padding: 16, paddingBottom: 40 },
    row: { flexDirection: 'row', gap: 12, alignItems: 'flex-start' },
    amountCol: { flex: 1 },
    currBox: { width: 110, marginBottom: 14 },
    fieldLabel: { color: colors.text.secondary, fontSize: 13, marginBottom: 8, fontWeight: '500' },
    currPill: { alignItems: 'center', justifyContent: 'center', backgroundColor: colors.glass.card, borderWidth: 0.5, borderColor: colors.glass.cardBorder, borderRadius: 14, height: 48 },
    currText: { color: colors.text.primary, fontSize: 15 },
    sectionLabel: { color: colors.text.secondary, fontSize: 13, fontWeight: '600', textTransform: 'uppercase', letterSpacing: 0.5 },

    // Receipt Attachment Styles
    receiptPickerBox: {
      flexDirection: 'row',
      gap: 12,
      marginBottom: 10,
    },
    receiptUploadBtn: {
      flex: 1,
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 8,
      height: 48,
      borderRadius: 14,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      borderStyle: 'dashed',
    },
    receiptUploadBtnText: {
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '600',
    },
    receiptAttachedCard: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 14,
      padding: 12,
      borderRadius: 16,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: isDark ? 'rgba(79, 195, 247, 0.3)' : 'rgba(2, 132, 199, 0.25)',
      marginBottom: 10,
    },
    receiptThumbWrap: {
      position: 'relative',
      width: 64,
      height: 64,
      borderRadius: 12,
      overflow: 'hidden',
      backgroundColor: '#000',
    },
    receiptThumb: {
      width: '100%',
      height: '100%',
      resizeMode: 'cover',
    },
    viewBadge: {
      position: 'absolute',
      bottom: 0,
      left: 0,
      right: 0,
      backgroundColor: 'rgba(0,0,0,0.65)',
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'center',
      gap: 2,
      paddingVertical: 2,
    },
    viewBadgeText: {
      color: '#FFFFFF',
      fontSize: 8,
      fontWeight: '800',
      letterSpacing: 0.5,
    },
    receiptActions: {
      flex: 1,
      gap: 6,
    },
    receiptStatusText: {
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '700',
    },
    receiptActionBtns: {
      flexDirection: 'row',
      gap: 8,
    },
    receiptMiniBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 5,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(79, 195, 247, 0.15)' : 'rgba(2, 132, 199, 0.1)',
    },
    receiptMiniBtnText: {
      color: colors.accent.blue,
      fontSize: 11.5,
      fontWeight: '700',
    },

    btns: { gap: 10, marginTop: 24 },
  });
