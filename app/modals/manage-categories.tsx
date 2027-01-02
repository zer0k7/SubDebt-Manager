import { useTheme } from '../../hooks/useTheme';
import React, { useState, useMemo } from 'react';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TouchableOpacity,
  TextInput,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useRouter } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';
import { AmbientBackground } from '../../components/AmbientBackground';
import { AppPopup } from '../../components/AppPopup';
import { useCategoryManager } from '../../hooks/useCategoryManager';
import { CategoryDefinition } from '../../constants/categories';
import { CategoryEditor } from '../../components/categories/CategoryEditor';
import { CategoryBadge, CategorySheet } from '../../components/categories/CategoryControls';

type FilterTab = 'all' | 'custom' | 'system' | 'removed';

export default function ManageCategoriesModal() {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const {
    allCategories,
    customCategories,
    defaultCategories,
    deletedDefaultCategories,
    deleteCategory,
    restoreDefaultCategory,
    moveCategoryUp,
    moveCategoryDown,
    resetToDefaults,
  } = useCategoryManager();

  const [popupConfig, setPopupConfig] = useState<any>(null);
  const showPopup = (config: any) => setPopupConfig(config);
  const closePopup = () => setPopupConfig(null);

  const [showAddForm, setShowAddForm] = useState(false);
  const [editingCategory, setEditingCategory] = useState<CategoryDefinition | null>(null);
  const [activeTab, setActiveTab] = useState<FilterTab>('all');
  const [searchQuery, setSearchQuery] = useState('');

  const filteredCategories = useMemo(() => {
    let list = allCategories;
    if (activeTab === 'custom') {
      list = customCategories;
    } else if (activeTab === 'system') {
      list = defaultCategories;
    }

    const q = searchQuery.toLowerCase().trim();
    if (!q) return list;

    return list.filter(
      (c) =>
        c.name.toLowerCase().includes(q) ||
        (c.group && c.group.toLowerCase().includes(q))
    );
  }, [allCategories, customCategories, defaultCategories, activeTab, searchQuery]);

  const openEditor = (item: CategoryDefinition | null = null) => {
    setEditingCategory(item);
    setShowAddForm(true);
    Haptics.selectionAsync();
  };

  const closeEditor = () => setShowAddForm(false);

  const handleDelete = (cat: CategoryDefinition) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    const isCustom = cat.isCustom;
    showPopup({
      title: isCustom ? 'Delete Custom Category' : 'Remove Default Category',
      message: isCustom
        ? `Are you sure you want to delete "${cat.name}"? Existing transactions will keep this category.`
        : `Are you sure you want to remove "${cat.name}" from your categories list? You can restore it anytime.`,
      icon: 'trash-outline',
      iconColor: colors.accent.red,
      cancelText: 'Cancel',
      confirmText: isCustom ? 'Delete' : 'Remove',
      isDestructive: true,
      onCancel: closePopup,
      onConfirm: () => {
        closePopup();
        deleteCategory(cat.name);
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      },
    });
  };

  const handleRestore = (catName: string) => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    restoreDefaultCategory(catName);
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
  };

  const handleResetDefaults = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    showPopup({
      title: 'Reset to Default Categories',
      message: 'Restore all built-in default categories and their standard order? Your custom categories will be preserved.',
      icon: 'refresh-outline',
      iconColor: colors.accent.blue,
      cancelText: 'Cancel',
      confirmText: 'Reset Defaults',
      onCancel: closePopup,
      onConfirm: () => {
        closePopup();
        resetToDefaults(false);
        Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      },
    });
  };

  return (
    <SafeAreaView style={styles.container} edges={['top', 'bottom']}>
      <AmbientBackground />

      {/* Header */}
      <View style={styles.header}>
        <TouchableOpacity onPress={() => router.back()} style={styles.closeBtn}>
          <Ionicons name="close" size={24} color={colors.text.secondary} />
        </TouchableOpacity>
        <Text style={styles.headerTitle}>Manage categories</Text>
        <View style={styles.headerActions}>
          <TouchableOpacity
            onPress={handleResetDefaults}
            style={styles.resetHeaderBtn}
            hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
          >
            <Ionicons name="refresh-outline" size={20} color={colors.text.secondary} />
          </TouchableOpacity>
          <TouchableOpacity accessibilityRole="button" accessibilityLabel="New category" onPress={() => openEditor()} style={styles.addHeaderBtn}>
            <Ionicons
              name="add"
              size={24}
              color={(isDark ? colors.accent.primary : colors.accent.primaryDark)}
            />
          </TouchableOpacity>
        </View>
      </View>

      <ScrollView
        contentContainerStyle={[
          styles.content,
          { paddingBottom: Math.max(insets.bottom + 120, 150) },
        ]}
        showsVerticalScrollIndicator={false}
        keyboardShouldPersistTaps="handled"
      >
        {/* Filter Pills & Search for Category List */}
        <View style={styles.listSectionHeader}>
          <View style={styles.tabsRow}>
            <TouchableOpacity
              style={[styles.tabBtn, activeTab === 'all' && styles.tabBtnActive]}
              onPress={() => {
                setActiveTab('all');
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              }}
            >
              <Text style={[styles.tabText, activeTab === 'all' && styles.tabTextActive]}>
                All ({allCategories.length})
              </Text>
            </TouchableOpacity>

            <TouchableOpacity
              style={[styles.tabBtn, activeTab === 'custom' && styles.tabBtnActive]}
              onPress={() => {
                setActiveTab('custom');
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              }}
            >
              <Text style={[styles.tabText, activeTab === 'custom' && styles.tabTextActive]}>
                Custom ({customCategories.length})
              </Text>
            </TouchableOpacity>

            <TouchableOpacity
              style={[styles.tabBtn, activeTab === 'system' && styles.tabBtnActive]}
              onPress={() => {
                setActiveTab('system');
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              }}
            >
              <Text style={[styles.tabText, activeTab === 'system' && styles.tabTextActive]}>
                Default ({defaultCategories.length})
              </Text>
            </TouchableOpacity>

            {deletedDefaultCategories.length > 0 && (
              <TouchableOpacity
                style={[styles.tabBtn, activeTab === 'removed' && styles.tabBtnActive]}
                onPress={() => {
                  setActiveTab('removed');
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                }}
              >
                <Text style={[styles.tabText, activeTab === 'removed' && styles.tabTextActive, { color: colors.accent.red }]}>
                  Removed ({deletedDefaultCategories.length})
                </Text>
              </TouchableOpacity>
            )}
          </View>

          {activeTab !== 'removed' && (
            <View style={styles.listSearchWrap}>
              <Ionicons name="search-outline" size={16} color={colors.text.muted} style={{ marginRight: 8 }} />
              <TextInput
                style={styles.listSearchInput}
                value={searchQuery}
                onChangeText={setSearchQuery}
                placeholder="Filter categories by name or group..."
                placeholderTextColor={colors.text.muted}
              />
              {searchQuery.length > 0 && (
                <TouchableOpacity onPress={() => setSearchQuery('')}>
                  <Ionicons name="close-circle" size={16} color={colors.text.muted} />
                </TouchableOpacity>
              )}
            </View>
          )}
        </View>

        {/* Existing Categories List */}
        {activeTab !== 'removed' ? (
          <View style={styles.listCard}>
            <View style={styles.listHeaderRow}>
              <Text style={styles.cardSectionTitle}>
                CATEGORIES ({filteredCategories.length})
              </Text>
              {!showAddForm && (
                <TouchableOpacity style={styles.quickAddPill} onPress={() => openEditor()}>
                  <Ionicons name="add" size={14} color={(isDark ? colors.accent.primary : colors.accent.primaryDark)} />
                  <Text style={styles.quickAddPillText}>New Custom</Text>
                </TouchableOpacity>
              )}
            </View>

            {filteredCategories.length === 0 ? (
              <View style={styles.emptyListWrap}>
                <Ionicons name="search-outline" size={32} color={colors.text.muted} />
                <Text style={styles.emptyListText}>No categories match your filter</Text>
              </View>
            ) : (
              filteredCategories.map((cat, index) => {
                const isCustom = cat.isCustom;
                const globalIndex = allCategories.findIndex(
                  (c) => c.name.toLowerCase().trim() === cat.name.toLowerCase().trim()
                );
                const isFirst = globalIndex === 0;
                const isLast = globalIndex === allCategories.length - 1;

                return (
                  <View key={cat.id || cat.name} style={styles.catRow}>
                    {/* Arrange Up/Down Buttons */}
                    <View style={styles.arrangeCol}>
                      <TouchableOpacity
                        disabled={isFirst}
                        onPress={() => {
                          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                          moveCategoryUp(globalIndex);
                        }}
                        style={[styles.arrowBtn, isFirst && styles.arrowBtnDisabled]}
                        hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
                      >
                        <Ionicons
                          name="chevron-up"
                          size={15}
                          color={isFirst ? colors.text.muted : colors.text.primary}
                        />
                      </TouchableOpacity>
                      <TouchableOpacity
                        disabled={isLast}
                        onPress={() => {
                          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                          moveCategoryDown(globalIndex);
                        }}
                        style={[styles.arrowBtn, isLast && styles.arrowBtnDisabled]}
                        hitSlop={{ top: 6, bottom: 6, left: 6, right: 6 }}
                      >
                        <Ionicons
                          name="chevron-down"
                          size={15}
                          color={isLast ? colors.text.muted : colors.text.primary}
                        />
                      </TouchableOpacity>
                    </View>

                    <View style={{ marginRight: 10 }}>
                      <CategoryBadge icon={cat.icon} color={cat.color} />
                    </View>
                    <View style={styles.catInfo}>
                      <Text style={styles.catName}>{cat.name}</Text>
                      <Text style={styles.catGroup}>{cat.group || 'General'}</Text>
                    </View>

                    {/* Right Wrap: Badges, Edit, Delete */}
                    <View style={styles.catRightWrap}>
                      <View style={[styles.badgePill, isCustom ? styles.badgeCustom : styles.badgeSystem]}>
                        <Text style={[styles.badgeText, isCustom ? styles.badgeCustomText : styles.badgeSystemText]}>
                          {isCustom ? 'Custom' : 'System'}
                        </Text>
                      </View>

                      <TouchableOpacity
                        style={styles.editBtn}
                        onPress={() => openEditor(cat)}
                        hitSlop={{ top: 10, bottom: 10, left: 8, right: 8 }}
                      >
                        <Ionicons name="pencil-outline" size={16} color={colors.accent.blue} />
                      </TouchableOpacity>

                      <TouchableOpacity
                        style={styles.deleteBtn}
                        onPress={() => handleDelete(cat)}
                        hitSlop={{ top: 10, bottom: 10, left: 8, right: 8 }}
                      >
                        <Ionicons name="trash-outline" size={16} color={colors.accent.red} />
                      </TouchableOpacity>
                    </View>
                  </View>
                );
              })
            )}
          </View>
        ) : (
          /* Removed Default Categories View */
          <View style={styles.listCard}>
            <Text style={styles.cardSectionTitle}>
              REMOVED DEFAULT CATEGORIES ({deletedDefaultCategories.length})
            </Text>
            <Text style={styles.removedSubText}>
              These default categories are currently hidden from Spending choices. Tap restore to add them back.
            </Text>

            {deletedDefaultCategories.map((cat) => (
              <View key={cat.name} style={styles.catRow}>
                <View
                  style={[
                    styles.catIconCircle,
                    { backgroundColor: `${cat.color}18`, borderColor: `${cat.color}35` },
                  ]}
                >
                  <Ionicons name={cat.icon as any} size={18} color={cat.color} />
                </View>

                <View style={styles.catInfo}>
                  <Text style={styles.catName}>{cat.name}</Text>
                  <Text style={styles.catGroup}>{cat.group}</Text>
                </View>

                <TouchableOpacity
                  style={styles.restoreBtn}
                  onPress={() => handleRestore(cat.name)}
                  activeOpacity={0.8}
                >
                  <Ionicons name="arrow-undo-outline" size={14} color="#FFFFFF" style={{ marginRight: 4 }} />
                  <Text style={styles.restoreBtnText}>Restore</Text>
                </TouchableOpacity>
              </View>
            ))}
          </View>
        )}
      </ScrollView>

      {showAddForm && (
        <CategorySheet close={closeEditor}>
          <CategoryEditor initial={editingCategory ?? undefined} close={closeEditor} onSaved={() => {
            setSearchQuery('');
            setActiveTab('all');
            closeEditor();
          }} />
        </CategorySheet>
      )}

      <AppPopup
        visible={!!popupConfig}
        title={popupConfig?.title || ''}
        message={popupConfig?.message || ''}
        icon={popupConfig?.icon || 'information-circle-outline'}
        iconColor={popupConfig?.iconColor}
        cancelText={popupConfig?.cancelText}
        confirmText={popupConfig?.confirmText || 'OK'}
        isDestructive={popupConfig?.isDestructive || false}
        onCancel={popupConfig?.onCancel || closePopup}
        onConfirm={popupConfig?.onConfirm || closePopup}
      />
    </SafeAreaView>
  );
}

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    container: { flex: 1, backgroundColor: colors.background.primary },
    header: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingHorizontal: 16,
      paddingVertical: 12,
    },
    headerTitle: {
      color: colors.text.primary,
      flex: 1,
      textAlign: 'center',
      fontSize: 16,
      paddingHorizontal: 6,
      fontWeight: '700',
    },
    closeBtn: {
      width: 38,
      height: 38,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(0, 0, 0, 0.05)',
      alignItems: 'center',
      justifyContent: 'center',
    },
    headerActions: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
    },
    resetHeaderBtn: {
      width: 38,
      height: 38,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(0, 0, 0, 0.05)',
      alignItems: 'center',
      justifyContent: 'center',
    },
    addHeaderBtn: {
      width: 38,
      height: 38,
      borderRadius: 12,
      backgroundColor: colors.accent.alpha(0.12),
      alignItems: 'center',
      justifyContent: 'center',
    },
    content: {
      padding: 16,
      paddingBottom: 50,
      gap: 16,
    },
    cardSectionTitle: {
      color: colors.text.secondary,
      fontSize: 11.5,
      fontWeight: '800',
      letterSpacing: 0.8,
    },
    listSectionHeader: {
      gap: 10,
    },
    tabsRow: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      gap: 8,
    },
    tabBtn: {
      paddingHorizontal: 12,
      paddingVertical: 6,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.05)' : 'rgba(0, 0, 0, 0.04)',
      borderWidth: 1,
      borderColor: 'transparent',
    },
    tabBtnActive: {
      backgroundColor: colors.accent.alpha(0.15),
      borderColor: (isDark ? colors.accent.primary : colors.accent.primaryDark),
    },
    tabText: {
      color: colors.text.secondary,
      fontSize: 11.5,
      fontWeight: '600',
    },
    tabTextActive: {
      color: (isDark ? colors.accent.primary : colors.accent.primaryDark),
      fontWeight: '700',
    },
    listSearchWrap: {
      flexDirection: 'row',
      alignItems: 'center',
      borderRadius: 14,
      backgroundColor: colors.glass.card,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      paddingHorizontal: 12,
      height: 42,
    },
    listSearchInput: {
      flex: 1,
      color: colors.text.primary,
      fontSize: 13,
    },
    listCard: {
      backgroundColor: colors.glass.card,
      borderRadius: 20,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      padding: 16,
      gap: 4,
    },
    listHeaderRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      alignItems: 'center',
      marginBottom: 10,
    },
    quickAddPill: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 4,
      paddingHorizontal: 10,
      paddingVertical: 4,
      borderRadius: 10,
      backgroundColor: colors.accent.alpha(0.12),
    },
    quickAddPillText: {
      color: (isDark ? colors.accent.primary : colors.accent.primaryDark),
      fontSize: 11,
      fontWeight: '700',
    },
    emptyListWrap: {
      alignItems: 'center',
      justifyContent: 'center',
      paddingVertical: 32,
      gap: 8,
    },
    emptyListText: {
      color: colors.text.muted,
      fontSize: 13,
    },
    catRow: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingVertical: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: isDark ? 'rgba(255, 255, 255, 0.05)' : 'rgba(0, 0, 0, 0.04)',
    },
    arrangeCol: {
      alignItems: 'center',
      justifyContent: 'center',
      marginRight: 8,
      gap: 2,
    },
    arrowBtn: {
      padding: 2,
      borderRadius: 6,
      backgroundColor: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(0, 0, 0, 0.04)',
    },
    arrowBtnDisabled: {
      opacity: 0.25,
    },
    catIconCircle: {
      width: 36,
      height: 36,
      borderRadius: 18,
      borderWidth: 1,
      alignItems: 'center',
      justifyContent: 'center',
      marginRight: 10,
    },
    catInfo: { flex: 1, marginRight: 8 },
    catName: { color: colors.text.primary, fontSize: 14, fontWeight: '700' },
    catGroup: { color: colors.text.muted, fontSize: 11, marginTop: 2 },
    catRightWrap: { flexDirection: 'row', alignItems: 'center', gap: 8 },
    badgePill: { paddingHorizontal: 7, paddingVertical: 2.5, borderRadius: 8 },
    badgeSystem: { backgroundColor: isDark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(0, 0, 0, 0.05)' },
    badgeCustom: { backgroundColor: colors.accent.alpha(0.15) },
    badgeText: { fontSize: 9.5, fontWeight: '700' },
    badgeSystemText: { color: colors.text.secondary },
    badgeCustomText: { color: (isDark ? colors.accent.primary : colors.accent.primaryDark) },
    editBtn: { padding: 4 },
    deleteBtn: { padding: 4 },
    removedSubText: {
      color: colors.text.muted,
      fontSize: 12,
      marginBottom: 10,
    },
    restoreBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      paddingHorizontal: 10,
      paddingVertical: 5,
      borderRadius: 10,
      backgroundColor: colors.accent.blue,
    },
    restoreBtnText: {
      color: '#FFFFFF',
      fontSize: 11.5,
      fontWeight: '700',
    },
  });
