import React from 'react';
import { StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../hooks/useTheme';
import { MotionSheet } from './MotionSheet';

export type SortOption = {
  id: string;
  label: string;
  icon: string;
};

interface SortFilterSheetProps {
  visible: boolean;
  onClose: () => void;
  title: string;
  options: SortOption[];
  selectedOptionId: string;
  onSelect: (id: string) => void;
}

export const SortFilterSheet: React.FC<SortFilterSheetProps> = ({
  visible,
  onClose,
  title,
  options,
  selectedOptionId,
  onSelect,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);

  const handleSelect = (id: string) => {
    Haptics.selectionAsync();
    onSelect(id);
    onClose();
  };

  return (
    <MotionSheet
      visible={visible}
      onClose={onClose}
      accessibilityLabel={title}
      avoidKeyboard={false}
      sheetStyle={styles.sheetSurface}
    >
      <View style={styles.header}>
        <Text style={styles.title}>{title}</Text>
        <TouchableOpacity
          onPress={onClose}
          style={styles.closeBtn}
          accessibilityRole="button"
          accessibilityLabel={`Close ${title}`}
          hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
        >
          <Ionicons name="close" size={20} color={colors.text.secondary} />
        </TouchableOpacity>
      </View>

      <View style={styles.optionsContainer} accessibilityRole="radiogroup">
        {options.map((opt) => {
          const isSelected = opt.id === selectedOptionId;
          return (
            <TouchableOpacity
              key={opt.id}
              style={[styles.optionRow, isSelected && styles.optionRowSelected]}
              onPress={() => handleSelect(opt.id)}
              activeOpacity={0.75}
              accessibilityRole="radio"
              accessibilityState={{ checked: isSelected }}
              accessibilityLabel={opt.label}
            >
              <View style={styles.optionLeft}>
                <View style={[styles.iconWrap, isSelected && styles.iconWrapSelected]}>
                  <Ionicons
                    name={opt.icon as any}
                    size={18}
                    color={isSelected ? colors.accent.blue : colors.text.muted}
                  />
                </View>
                <Text style={[styles.optionLabel, isSelected && styles.optionLabelSelected]}>
                  {opt.label}
                </Text>
              </View>

              {isSelected ? (
                <Ionicons name="checkmark-circle" size={22} color={colors.accent.blue} />
              ) : null}
            </TouchableOpacity>
          );
        })}
      </View>
    </MotionSheet>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    sheetSurface: {
      backgroundColor: isDark ? colors.glass.card : colors.background.primary,
    },
    header: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      alignItems: 'center',
      paddingHorizontal: 24,
      marginBottom: 14,
    },
    title: {
      color: colors.text.primary,
      fontSize: 20,
      fontWeight: '700',
      letterSpacing: -0.5,
    },
    closeBtn: {
      width: 34,
      height: 34,
      borderRadius: 17,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      justifyContent: 'center',
      alignItems: 'center',
    },
    optionsContainer: {
      paddingHorizontal: 16,
      paddingBottom: 6,
    },
    optionRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingVertical: 12,
      paddingHorizontal: 16,
      borderRadius: 16,
      marginBottom: 8,
      borderWidth: 1,
      borderColor: 'transparent',
    },
    optionRowSelected: {
      backgroundColor: colors.accent.alpha(isDark ? 0.14 : 0.08),
      borderColor: colors.accent.alpha(isDark ? 0.36 : 0.24),
    },
    optionLeft: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 14,
    },
    iconWrap: {
      width: 36,
      height: 36,
      borderRadius: 12,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      justifyContent: 'center',
      alignItems: 'center',
    },
    iconWrapSelected: {
      backgroundColor: colors.accent.alpha(isDark ? 0.18 : 0.12),
    },
    optionLabel: {
      color: colors.text.secondary,
      fontSize: 16,
      fontWeight: '500',
    },
    optionLabelSelected: {
      color: colors.text.primary,
      fontWeight: '700',
    },
  });
