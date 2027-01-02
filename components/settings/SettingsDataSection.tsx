import React from 'react';
import { ActivityIndicator } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette } from '../../utils/homeFormat';
import {
  SettingsBadge,
  SettingsRow,
  SettingsSectionCard,
} from './SettingsPrimitives';

export interface CloudConnectionSummary {
  providerName: string;
  accountLabel: string;
  lastBackupAt: string;
}

interface SettingsDataSectionProps {
  palette: HomePalette;
  isCompact: boolean;
  cloudConnection: CloudConnectionSummary | null;
  exporting: boolean;
  onOpenVault: () => void;
  onOpenCloudBackup: () => void;
  onExportJson: () => void;
  onOpenManual: () => void;
  onOpenWebPortal: () => void;
}

export const SettingsDataSection: React.FC<SettingsDataSectionProps> = ({
  palette,
  isCompact,
  cloudConnection,
  exporting,
  onOpenVault,
  onOpenCloudBackup,
  onExportJson,
  onOpenManual,
  onOpenWebPortal,
}) => {
  const { colors } = useTheme();

  return (
    <SettingsSectionCard
      title="Data & Guides"
      subtitle="Backups, exports & offline docs"
      palette={palette}
      isCompact={isCompact}
    >
      <SettingsRow
        icon="folder-open-outline"
        title="Local data vault"
        subtitle="On-device snapshots, folder mirror & CSV"
        palette={palette}
        badge={
          <SettingsBadge
            label="10 PM"
            color={palette.accent}
            backgroundColor={palette.accentSoft}
          />
        }
        onPress={onOpenVault}
        rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
      />

      <SettingsRow
        icon={cloudConnection ? 'cloud-done-outline' : 'cloud-outline'}
        title="Cloud backup & sync"
        subtitle={
          cloudConnection
            ? `${cloudConnection.providerName}${cloudConnection.accountLabel ? ` · ${cloudConnection.accountLabel}` : ''}`
            : 'Connect Google Drive or WebDAV'
        }
        palette={palette}
        iconColor={cloudConnection ? palette.pos : palette.warn}
        iconBg={cloudConnection ? palette.posBg : palette.warnBg}
        badge={
          <SettingsBadge
            label={cloudConnection ? 'Linked' : 'Off'}
            color={cloudConnection ? palette.pos : palette.warn}
            backgroundColor={cloudConnection ? palette.posBg : palette.warnBg}
          />
        }
        onPress={onOpenCloudBackup}
        rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
      />

      <SettingsRow
        icon="download-outline"
        title="Export JSON backup"
        subtitle="Generate a portable encrypted backup file"
        palette={palette}
        onPress={exporting ? undefined : onExportJson}
        rightSlot={
          exporting ? (
            <ActivityIndicator size="small" color={palette.accent} />
          ) : (
            <Ionicons name="share-outline" size={17} color={colors.text.muted} />
          )
        }
      />

      <SettingsRow
        icon="book-outline"
        title="User handbook"
        subtitle="Offline guide to all SubDebt features"
        palette={palette}
        badge={
          <SettingsBadge
            label="9 ch."
            color={colors.text.secondary}
            backgroundColor={palette.surfaceMuted}
          />
        }
        onPress={onOpenManual}
        rightSlot={<Ionicons name="chevron-forward" size={16} color={colors.text.muted} />}
      />

      <SettingsRow
        icon="globe-outline"
        title="Online documentation"
        subtitle="subdebt.zer0k7lab.tech"
        palette={palette}
        showDivider={false}
        onPress={onOpenWebPortal}
        rightSlot={<Ionicons name="open-outline" size={16} color={colors.text.muted} />}
      />
    </SettingsSectionCard>
  );
};
