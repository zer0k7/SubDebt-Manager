import React from 'react';
import { StyleSheet, TextInput, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette } from '../../utils/homeFormat';
import {
  SETTINGS_METRICS,
  SettingsActionButton,
  SettingsRow,
  SettingsSectionCard,
} from './SettingsPrimitives';

interface SettingsBudgetSectionProps {
  palette: HomePalette;
  isCompact: boolean;
  currentBudget: number;
  currencyCode: string;
  budgetInput: string;
  onChangeBudgetInput: (value: string) => void;
  onSaveBudget: () => void;
  onOpenCategories: () => void;
}

export const SettingsBudgetSection: React.FC<SettingsBudgetSectionProps> = ({
  palette,
  isCompact,
  currentBudget,
  currencyCode,
  budgetInput,
  onChangeBudgetInput,
  onSaveBudget,
  onOpenCategories,
}) => {
  const { colors } = useTheme();

  return (
    <SettingsSectionCard
      title="Budget & Categories"
      subtitle="Monthly cap and custom groups"
      palette={palette}
      isCompact={isCompact}
    >
      <SettingsRow
        icon="pie-chart-outline"
        title="Monthly budget cap"
        subtitle={
          currentBudget > 0
            ? `Current: ${currentBudget.toLocaleString('en-IN')} ${currencyCode}`
            : 'No monthly cap set yet'
        }
        palette={palette}
      >
        <View style={styles.inputRow}>
          <TextInput
            style={[
              styles.input,
              {
                backgroundColor: palette.surfaceMuted,
                color: colors.text.primary,
                borderColor: palette.border,
              },
            ]}
            value={budgetInput}
            onChangeText={onChangeBudgetInput}
            keyboardType="numeric"
            placeholder={`Amount (${currencyCode})`}
            placeholderTextColor={colors.text.muted}
            accessibilityLabel="Monthly budget cap amount"
          />
          <SettingsActionButton
            label="Save"
            icon="checkmark"
            palette={palette}
            variant="primary"
            onPress={onSaveBudget}
          />
        </View>
      </SettingsRow>

      <SettingsRow
        icon="pricetags-outline"
        title="Manage categories"
        subtitle="Customize icons, colors & spending groups"
        palette={palette}
        showDivider={false}
        onPress={onOpenCategories}
        rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
      />
    </SettingsSectionCard>
  );
};

const styles = StyleSheet.create({
  inputRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  input: {
    flex: 1,
    minWidth: 0,
    height: SETTINGS_METRICS.actionBtnHeight,
    borderRadius: SETTINGS_METRICS.controlRadius,
    borderWidth: 1,
    paddingHorizontal: 14,
    fontSize: 14,
    fontWeight: '600',
    fontVariant: ['tabular-nums'],
  },
});
