import React, { useState, useMemo, useCallback } from 'react';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TouchableOpacity,
  TextInput,
  useWindowDimensions,
} from 'react-native';
import { useFocusEffect, useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import * as Clipboard from 'expo-clipboard';
import * as Haptics from 'expo-haptics';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTheme } from '../../hooks/useTheme';
import { useWallet } from '../../hooks/useWallet';
import { WALLET_CATEGORIES, WalletCategory, WalletItem } from '../../constants/wallet';
import { AmbientBackground } from '../../components/AmbientBackground';
import { EmptyState } from '../../components/EmptyState';
import { SkeletonLoader } from '../../components/SkeletonLoader';
import { WalletCardVisual } from '../../components/wallet/WalletCardVisual';
import { WalletShareSheet } from '../../components/wallet/WalletShareSheet';

export default function WalletVaultScreen() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: windowWidth } = useWindowDimensions();
  const isCompact = windowWidth < 375;

  const { items, isLoaded, refresh } = useWallet();
  const [selectedCategory, setSelectedCategory] = useState<'all' | WalletCategory>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [globalRevealed, setGlobalRevealed] = useState(false);
  const [revealedIds, setRevealedIds] = useState<Record<string, boolean>>({});
  const [copiedBadge, setCopiedBadge] = useState<string | null>(null);
  const [shareItem, setShareItem] = useState<WalletItem | null>(null);

  useFocusEffect(
    useCallback(() => {
      refresh();
    }, [refresh])
  );

  const filteredItems = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return items.filter((item) => {
      if (selectedCategory !== 'all' && item.category !== selectedCategory) return false;
      if (!query) return true;
      return (
        item.label.toLowerCase().includes(query) ||
        item.issuerName.toLowerCase().includes(query) ||
        (item.holderName && item.holderName.toLowerCase().includes(query)) ||
        (item.notes && item.notes.toLowerCase().includes(query)) ||
        (item.cardNumber && item.cardNumber.slice(-4).toLowerCase().includes(query))
      );
    });
  }, [items, selectedCategory, searchQuery]);

  const toggleCardReveal = (id: string) => {
    setRevealedIds((prev) => ({ ...prev, [id]: !(prev[id] ?? globalRevealed) }));
  };

  const handleGlobalToggle = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const next = !globalRevealed;
    setGlobalRevealed(next);
    setRevealedIds({});
  };

  const copyQuickField = async (key: string, value?: string) => {
    if (!value) return;
    await Clipboard.setStringAsync(value);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    setCopiedBadge(key);
    setTimeout(() => setCopiedBadge((prev) => (prev === key ? null : prev)), 1500);
  };

  const getCategoryCount = (cat: 'all' | WalletCategory) => {
    if (cat === 'all') return items.length;
    return items.filter((i) => i.category === cat).length;
  };

  return (
    <View style={[styles.container, { paddingTop: insets.top }]}>
      <AmbientBackground />

      <View style={styles.header}>
        <TouchableOpacity style={styles.headerIconBtn} onPress={() => router.back()} activeOpacity={0.8}>
          <Ionicons name="arrow-back" size={20} color={colors.text.primary} />
        </TouchableOpacity>

        <View style={styles.headerCenter}>
          <Text style={styles.headerTitle} numberOfLines={1}>
            Card & ID Wallet
          </Text>
          <Text style={styles.headerSub} numberOfLines={1}>
            {items.length} encrypted {items.length === 1 ? 'item' : 'items'} stored offline
          </Text>
        </View>

        <View style={styles.headerRight}>
          <TouchableOpacity
            style={[styles.headerIconBtn, globalRevealed && styles.headerIconBtnActive]}
            onPress={handleGlobalToggle}
            activeOpacity={0.8}
          >
            <Ionicons
              name={globalRevealed ? 'eye-off-outline' : 'eye-outline'}
              size={18}
              color={globalRevealed ? colors.accent.blue : colors.text.primary}
            />
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.addBtn}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              router.push('/modals/add-wallet-item');
            }}
            activeOpacity={0.85}
          >
            <Ionicons name="add" size={20} color="#FFFFFF" />
          </TouchableOpacity>
        </View>
      </View>

      <View style={[styles.controlsWrap, { paddingHorizontal: isCompact ? 14 : 18 }]}>
        <View style={styles.searchBox}>
          <Ionicons name="search-outline" size={16} color={colors.text.muted} />
          <TextInput
            style={styles.searchInput}
            placeholder="Search cards, banks, Aadhaar, PAN..."
            placeholderTextColor={colors.text.muted}
            value={searchQuery}
            onChangeText={setSearchQuery}
          />
          {searchQuery.length > 0 && (
            <TouchableOpacity onPress={() => setSearchQuery('')}>
              <Ionicons name="close-circle" size={16} color={colors.text.muted} />
            </TouchableOpacity>
          )}
        </View>

        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.filterRow}
        >
          <TouchableOpacity
            style={[styles.filterPill, selectedCategory === 'all' && styles.filterPillActive]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setSelectedCategory('all');
            }}
          >
            <Text style={[styles.filterPillText, selectedCategory === 'all' && styles.filterPillTextActive]}>
              All ({getCategoryCount('all')})
            </Text>
          </TouchableOpacity>

          {WALLET_CATEGORIES.map((cat) => {
            const count = getCategoryCount(cat.id);
            const active = selectedCategory === cat.id;
            return (
              <TouchableOpacity
                key={cat.id}
                style={[styles.filterPill, active && styles.filterPillActive]}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setSelectedCategory(cat.id);
                }}
              >
                <Ionicons
                  name={cat.icon as any}
                  size={13}
                  color={active ? colors.accent.blue : colors.text.muted}
                />
                <Text style={[styles.filterPillText, active && styles.filterPillTextActive]}>
                  {cat.shortLabel}
                  {count > 0 ? ` (${count})` : ''}
                </Text>
              </TouchableOpacity>
            );
          })}
        </ScrollView>
      </View>

      {!isLoaded ? (
        <SkeletonLoader variant="debts" />
      ) : filteredItems.length === 0 ? (
        <ScrollView
          contentContainerStyle={styles.emptyWrap}
          showsVerticalScrollIndicator={false}
        >
          <EmptyState
            icon="wallet-outline"
            title={searchQuery ? 'No Matching Cards' : 'Your Vault is Empty'}
            subtitle={
              searchQuery
                ? `No stored cards or documents match "${searchQuery}".`
                : 'Securely save Debit/Credit cards, CVV, ATM PINs, Aadhaar, PAN, Passport, and memberships offline.'
            }
            actionLabel={searchQuery ? 'Clear Search' : 'Add Card or Document'}
            onAction={() => {
              if (searchQuery) {
                setSearchQuery('');
              } else {
                router.push('/modals/add-wallet-item');
              }
            }}
          />
        </ScrollView>
      ) : (
        <ScrollView
          contentContainerStyle={[
            styles.deckContent,
            {
              paddingHorizontal: isCompact ? 14 : 18,
              paddingBottom: Math.max(insets.bottom, 20) + 20,
            },
          ]}
          showsVerticalScrollIndicator={false}
        >
          {filteredItems.map((item) => {
            const isRevealed = revealedIds[item.id] ?? globalRevealed;
            const numCopiedKey = `${item.id}:num`;
            const cvvCopiedKey = `${item.id}:cvv`;
            const pinCopiedKey = `${item.id}:pin`;

            return (
              <View key={item.id} style={styles.cardBlock}>
                <WalletCardVisual
                  item={item}
                  revealed={isRevealed}
                  onToggleReveal={() => toggleCardReveal(item.id)}
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    router.push({
                      pathname: '/modals/wallet-card-detail',
                      params: { itemId: item.id },
                    });
                  }}
                />

                <View style={styles.quickActionBar}>
                  <View style={styles.copyChipsWrap}>
                    {item.cardNumber ? (
                      <TouchableOpacity
                        style={[
                          styles.quickChip,
                          copiedBadge === numCopiedKey && styles.quickChipCopied,
                        ]}
                        onPress={() => copyQuickField(numCopiedKey, item.cardNumber)}
                        activeOpacity={0.75}
                      >
                        <Ionicons
                          name={copiedBadge === numCopiedKey ? 'checkmark' : 'copy-outline'}
                          size={12}
                          color={copiedBadge === numCopiedKey ? colors.accent.green : colors.accent.blue}
                        />
                        <Text
                          style={[
                            styles.quickChipText,
                            copiedBadge === numCopiedKey && { color: colors.accent.green },
                          ]}
                        >
                          {copiedBadge === numCopiedKey ? 'Copied No.' : 'Number'}
                        </Text>
                      </TouchableOpacity>
                    ) : null}

                    {item.cvv ? (
                      <TouchableOpacity
                        style={[
                          styles.quickChip,
                          copiedBadge === cvvCopiedKey && styles.quickChipCopied,
                        ]}
                        onPress={() => copyQuickField(cvvCopiedKey, item.cvv)}
                        activeOpacity={0.75}
                      >
                        <Ionicons
                          name={copiedBadge === cvvCopiedKey ? 'checkmark' : 'key-outline'}
                          size={12}
                          color={copiedBadge === cvvCopiedKey ? colors.accent.green : colors.text.secondary}
                        />
                        <Text
                          style={[
                            styles.quickChipText,
                            copiedBadge === cvvCopiedKey && { color: colors.accent.green },
                          ]}
                        >
                          {copiedBadge === cvvCopiedKey
                            ? 'Copied CVV'
                            : isRevealed
                            ? `CVV ${item.cvv}`
                            : 'CVV'}
                        </Text>
                      </TouchableOpacity>
                    ) : null}

                    {item.atmPin ? (
                      <TouchableOpacity
                        style={[
                          styles.quickChip,
                          copiedBadge === pinCopiedKey && styles.quickChipCopied,
                        ]}
                        onPress={() => copyQuickField(pinCopiedKey, item.atmPin)}
                        activeOpacity={0.75}
                      >
                        <Ionicons
                          name={copiedBadge === pinCopiedKey ? 'checkmark' : 'lock-closed-outline'}
                          size={12}
                          color={copiedBadge === pinCopiedKey ? colors.accent.green : colors.text.secondary}
                        />
                        <Text
                          style={[
                            styles.quickChipText,
                            copiedBadge === pinCopiedKey && { color: colors.accent.green },
                          ]}
                        >
                          {copiedBadge === pinCopiedKey
                            ? 'Copied PIN'
                            : isRevealed
                            ? `PIN ${item.atmPin}`
                            : 'PIN'}
                        </Text>
                      </TouchableOpacity>
                    ) : null}
                  </View>

                  <View style={styles.barIconRow}>
                    <TouchableOpacity
                      style={styles.barIconBtn}
                      onPress={() => toggleCardReveal(item.id)}
                      activeOpacity={0.75}
                    >
                      <Ionicons
                        name={isRevealed ? 'eye-off-outline' : 'eye-outline'}
                        size={16}
                        color={isRevealed ? colors.accent.blue : colors.text.secondary}
                      />
                    </TouchableOpacity>

                    <TouchableOpacity
                      style={styles.barIconBtn}
                      onPress={() => {
                        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                        setShareItem(item);
                      }}
                      activeOpacity={0.75}
                    >
                      <Ionicons name="share-social-outline" size={16} color={colors.accent.blue} />
                    </TouchableOpacity>

                    <TouchableOpacity
                      style={styles.barIconBtn}
                      onPress={() => {
                        Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                        router.push({
                          pathname: '/modals/add-wallet-item',
                          params: { itemId: item.id },
                        });
                      }}
                      activeOpacity={0.75}
                    >
                      <Ionicons name="pencil-outline" size={15} color={colors.text.secondary} />
                    </TouchableOpacity>
                  </View>
                </View>
              </View>
            );
          })}
        </ScrollView>
      )}

      <WalletShareSheet
        visible={!!shareItem}
        item={shareItem}
        onClose={() => setShareItem(null)}
      />
    </View>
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
      paddingTop: 10,
      paddingBottom: 10,
      gap: 10,
    },
    headerIconBtn: {
      width: 38,
      height: 38,
      borderRadius: 19,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      alignItems: 'center',
      justifyContent: 'center',
    },
    headerIconBtnActive: {
      borderColor: colors.accent.blue,
      backgroundColor: `${colors.accent.blue}18`,
    },
    headerCenter: {
      flex: 1,
      minWidth: 0,
    },
    headerTitle: {
      color: colors.text.primary,
      fontSize: 18,
      fontWeight: '800',
      letterSpacing: -0.3,
    },
    headerSub: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '500',
      marginTop: 1,
    },
    headerRight: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    addBtn: {
      width: 38,
      height: 38,
      borderRadius: 19,
      backgroundColor: colors.accent.blue,
      alignItems: 'center',
      justifyContent: 'center',
    },
    controlsWrap: {
      gap: 10,
      marginBottom: 8,
    },
    searchBox: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      paddingHorizontal: 12,
      height: 42,
      borderRadius: 14,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    searchInput: {
      flex: 1,
      color: colors.text.primary,
      fontSize: 13.5,
      fontWeight: '500',
    },
    filterRow: {
      gap: 8,
      paddingVertical: 2,
    },
    filterPill: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 5,
      paddingHorizontal: 12,
      paddingVertical: 7,
      borderRadius: 12,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    filterPillActive: {
      backgroundColor: `${colors.accent.blue}18`,
      borderColor: colors.accent.blue,
    },
    filterPillText: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '600',
    },
    filterPillTextActive: {
      color: colors.accent.blue,
      fontWeight: '700',
    },
    emptyWrap: {
      flexGrow: 1,
      justifyContent: 'center',
      paddingBottom: 60,
    },
    deckContent: {
      paddingTop: 6,
      gap: 16,
    },
    cardBlock: {
      gap: 8,
    },
    quickActionBar: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      backgroundColor: colors.glass.card,
      borderRadius: 14,
      paddingHorizontal: 10,
      paddingVertical: 8,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 8,
    },
    copyChipsWrap: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      alignItems: 'center',
      gap: 6,
      flex: 1,
      minWidth: 0,
    },
    quickChip: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 9,
      paddingVertical: 5,
      borderRadius: 9,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.04)',
      borderWidth: 0.5,
      borderColor: isDark ? 'rgba(255,255,255,0.1)' : 'rgba(0,0,0,0.08)',
    },
    quickChipCopied: {
      backgroundColor: 'rgba(16, 185, 129, 0.14)',
      borderColor: 'rgba(16, 185, 129, 0.35)',
    },
    quickChipText: {
      color: colors.text.primary,
      fontSize: 11,
      fontWeight: '700',
    },
    barIconRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      flexShrink: 0,
    },
    barIconBtn: {
      width: 30,
      height: 30,
      borderRadius: 9,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.04)',
      alignItems: 'center',
      justifyContent: 'center',
    },
  });
