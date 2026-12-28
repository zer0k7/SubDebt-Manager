import React, { useState } from 'react';
import {
  ActivityIndicator,
  Platform,
  StyleSheet,
  Switch,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import DateTimePicker, { DateTimePickerEvent } from '@react-native-community/datetimepicker';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useRouter } from 'expo-router';
import {
  CHANNEL_DEFINITIONS,
  NOTIFICATION_CHANNELS,
  REMINDER_TIME_PRESETS,
} from '../../constants/notifications';
import { useNotifications } from '../../hooks/useNotifications';
import { useTheme } from '../../hooks/useTheme';
import { NotificationChannelId, NotificationPreferences } from '../../types/notifications';
import { formatTime24, formatTimeLabel, parseTimeString } from '../../utils/notificationDate';

interface ReminderSettingsSectionProps {
  onShowMessage?: (title: string, message: string, isError?: boolean) => void;
}

const CATEGORY_ROWS: Array<{
  key: keyof NotificationPreferences['categories'];
  title: string;
  subtitle: string;
  icon: string;
  colorKey: 'blue' | 'purple' | 'red' | 'green' | 'amber';
}> = [
  {
    key: 'billsRecharges',
    title: 'Bills & recharges',
    subtitle: 'Due dates for bills and expiring prepaid plans',
    icon: 'flash-outline',
    colorKey: 'blue',
  },
  {
    key: 'subscriptionsTrials',
    title: 'Subscriptions & trials',
    subtitle: 'Upcoming renewals and ending free trials',
    icon: 'card-outline',
    colorKey: 'purple',
  },
  {
    key: 'debts',
    title: 'Money I owe',
    subtitle: 'Due dates for unpaid borrowed balances',
    icon: 'arrow-up-circle-outline',
    colorKey: 'red',
  },
  {
    key: 'credits',
    title: 'Money owed to me',
    subtitle: 'Expected return dates for lent money',
    icon: 'arrow-down-circle-outline',
    colorKey: 'green',
  },
  {
    key: 'monthlyBudget',
    title: 'Monthly budget',
    subtitle: 'Alert once at 80% and once at 100% per month',
    icon: 'pie-chart-outline',
    colorKey: 'amber',
  },
  {
    key: 'categoryBudgets',
    title: 'Category budgets',
    subtitle: 'Separate 80% and 100% alerts for category limits',
    icon: 'layers-outline',
    colorKey: 'amber',
  },
];

export const ReminderSettingsSection: React.FC<ReminderSettingsSectionProps> = ({
  onShowMessage,
}) => {
  const { colors, isDark } = useTheme();
  const styles = getStyles(colors, isDark);
  const router = useRouter();

  const {
    preferences,
    diagnostics,
    loading,
    busy,
    setMasterEnabled,
    setCategoryEnabled,
    setReminderTime,
    setPrivatePreview,
    requestPermission,
    repairReminders,
    sendTestReminder,
    cancelTestReminder,
    openSystemSettings,
  } = useNotifications();

  const [showTimePicker, setShowTimePicker] = useState(false);
  const [showUpcoming, setShowUpcoming] = useState(false);
  const [showStatus, setShowStatus] = useState(false);
  const [testChannel, setTestChannel] = useState<NotificationChannelId>(NOTIFICATION_CHANNELS.DEFAULT);

  const permission = diagnostics?.permission || 'undetermined';
  const isBlockedByOS = permission === 'denied';
  const isUndetermined = permission === 'undetermined';
  const blockedChannels = (diagnostics?.channels || []).filter((c) => c.blocked);

  const timeParts = parseTimeString(preferences.reminderTime);
  const pickerDate = new Date();
  pickerDate.setHours(timeParts.hour, timeParts.minute, 0, 0);

  const handleTimeChange = async (event: DateTimePickerEvent, selected?: Date) => {
    if (Platform.OS === 'android') {
      setShowTimePicker(false);
    }
    if (event.type === 'set' && selected) {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
      const nextTime = formatTime24(selected.getHours(), selected.getMinutes());
      await setReminderTime(nextTime);
    }
  };

  const handleSendTest = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
    const res = await sendTestReminder(testChannel);
    if (res.success) {
      onShowMessage?.(
        'Test reminder scheduled',
        'A private test reminder will arrive in about 5 seconds.',
        false
      );
    } else {
      onShowMessage?.('Unable to send test', res.error || 'Please check notification settings.', true);
    }
  };

  const handleRepair = async () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    const res = await repairReminders();
    if (res.success) {
      onShowMessage?.(
        'Reminders repaired',
        `Scheduled ${res.status.pendingCount} future reminder(s).`,
        false
      );
    } else {
      onShowMessage?.(
        'Repair incomplete',
        res.status.lastError || 'Some reminders could not be rebuilt.',
        true
      );
    }
  };

  const handleOpenUpcomingItem = (item: NonNullable<typeof diagnostics>['upcoming'][number]) => {
    if (item.isGroup || !item.itemId) {
      if (item.category === 'debts' || item.category === 'credits') {
        router.push('/(tabs)/owed');
      } else {
        router.push('/(tabs)/subscriptions');
      }
      return;
    }
    if (item.itemKind === 'debt') {
      router.push({ pathname: '/modals/edit-debt', params: { id: item.itemId } });
    } else if (item.itemKind === 'credit') {
      router.push({ pathname: '/modals/edit-credit', params: { id: item.itemId } });
    } else {
      router.push({ pathname: '/modals/edit-subscription', params: { id: item.itemId } });
    }
  };

  const masterStatusBadge = !preferences.masterEnabled
    ? { label: 'Off in SubDebt', color: colors.text.muted }
    : isBlockedByOS
    ? { label: 'Blocked by phone settings', color: colors.accent.red }
    : isUndetermined
    ? { label: 'Permission needed', color: colors.accent.amber }
    : blockedChannels.length > 0
    ? { label: `${blockedChannels.length} channel muted`, color: colors.accent.amber }
    : { label: 'Active', color: colors.accent.green };

  const nextText = diagnostics?.status.nextFireAtMs
    ? new Date(diagnostics.status.nextFireAtMs).toLocaleString(undefined, {
        day: 'numeric',
        month: 'short',
        hour: 'numeric',
        minute: '2-digit',
      })
    : 'None scheduled';

  const lastSyncText = diagnostics?.status.lastSyncedAt
    ? new Date(diagnostics.status.lastSyncedAt).toLocaleString(undefined, {
        day: 'numeric',
        month: 'short',
        hour: 'numeric',
        minute: '2-digit',
      })
    : 'Not synced yet';

  return (
    <View style={styles.sectionCard}>
      <View style={styles.sectionHeaderRow}>
        <Ionicons name="notifications-outline" size={18} color={colors.accent.amber} />
        <Text style={styles.sectionTitle}>REMINDERS & ALERTS</Text>
        <View style={[styles.statusPill, { borderColor: masterStatusBadge.color }]}>
          <Text style={[styles.statusPillText, { color: masterStatusBadge.color }]}>
            {masterStatusBadge.label}
          </Text>
        </View>
      </View>

      <View style={styles.settingRow}>
        <View style={styles.settingMeta}>
          <Text style={styles.settingTitle}>Notifications</Text>
          <Text style={styles.settingSub}>
            Event-based offline reminders only. No daily filler alerts.
          </Text>
        </View>
        <Switch
          value={preferences.masterEnabled}
          disabled={loading}
          onValueChange={(val) => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            setMasterEnabled(val);
          }}
          trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.primary }}
          thumbColor="#FFFFFF"
        />
      </View>

      {preferences.masterEnabled && (isBlockedByOS || isUndetermined) && (
        <View style={styles.alertBanner}>
          <Ionicons
            name={isBlockedByOS ? 'ban-outline' : 'alert-circle-outline'}
            size={16}
            color={isBlockedByOS ? colors.accent.red : colors.accent.amber}
          />
          <Text style={styles.alertBannerText}>
            {isBlockedByOS
              ? 'Reminders are enabled in SubDebt, but blocked by phone settings.'
              : 'Allow notification permission so scheduled reminders can appear.'}
          </Text>
          <TouchableOpacity
            style={styles.bannerActionBtn}
            onPress={() => (isBlockedByOS ? openSystemSettings() : requestPermission())}
          >
            <Text style={styles.bannerActionText}>
              {isBlockedByOS ? 'Open settings' : 'Allow'}
            </Text>
          </TouchableOpacity>
        </View>
      )}

      {diagnostics?.status.unsynced && (
        <View style={styles.alertBanner}>
          <Ionicons name="warning-outline" size={16} color={colors.accent.amber} />
          <Text style={styles.alertBannerText}>
            {diagnostics.status.lastError || 'Reminders need attention.'}
          </Text>
          <TouchableOpacity style={styles.bannerActionBtn} onPress={handleRepair}>
            <Text style={styles.bannerActionText}>Retry</Text>
          </TouchableOpacity>
        </View>
      )}

      <View style={[styles.groupBox, !preferences.masterEnabled && styles.groupDisabled]}>
        {CATEGORY_ROWS.map((row, index) => {
          const tint = colors.accent[row.colorKey];
          const isLast = index === CATEGORY_ROWS.length - 1;
          return (
            <View key={row.key} style={[styles.subRow, isLast && { borderBottomWidth: 0 }]}>
              <View style={[styles.subIconBox, { backgroundColor: `${tint}20` }]}>
                <Ionicons name={row.icon as any} size={15} color={tint} />
              </View>
              <View style={styles.settingMeta}>
                <Text style={styles.subTitle}>{row.title}</Text>
                <Text style={styles.subDesc}>{row.subtitle}</Text>
              </View>
              <Switch
                value={preferences.categories[row.key]}
                disabled={!preferences.masterEnabled || loading}
                onValueChange={(val) => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setCategoryEnabled(row.key, val);
                }}
                trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: tint }}
                thumbColor="#FFFFFF"
              />
            </View>
          );
        })}
      </View>

      <View style={[styles.subBlock, !preferences.masterEnabled && styles.groupDisabled]}>
        <View style={styles.subBlockHeader}>
          <View style={styles.settingMeta}>
            <Text style={styles.settingTitle}>Preferred reminder time</Text>
            <Text style={styles.settingSub}>
              Target time {formatTimeLabel(preferences.reminderTime)}. Android may delay slightly in battery saver.
            </Text>
          </View>
          <TouchableOpacity
            style={styles.timeButton}
            disabled={!preferences.masterEnabled}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowTimePicker(true);
            }}
          >
            <Ionicons name="time-outline" size={14} color={colors.accent.primary} />
            <Text style={styles.timeButtonText}>{formatTimeLabel(preferences.reminderTime)}</Text>
          </TouchableOpacity>
        </View>

        <View style={styles.presetRow}>
          {REMINDER_TIME_PRESETS.map((preset) => {
            const active = preferences.reminderTime === preset.value;
            return (
              <TouchableOpacity
                key={preset.value}
                style={[styles.presetChip, active && styles.presetChipActive]}
                disabled={!preferences.masterEnabled}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setReminderTime(preset.value);
                }}
              >
                <Text style={[styles.presetChipText, active && styles.presetChipTextActive]}>
                  {preset.label}
                </Text>
              </TouchableOpacity>
            );
          })}
        </View>

        {showTimePicker && (
          <DateTimePicker
            value={pickerDate}
            mode="time"
            is24Hour={false}
            display={Platform.OS === 'ios' ? 'spinner' : 'default'}
            onChange={handleTimeChange}
          />
        )}
      </View>

      <View style={[styles.settingRow, !preferences.masterEnabled && styles.groupDisabled]}>
        <View style={styles.settingMeta}>
          <Text style={styles.settingTitle}>Private previews</Text>
          <Text style={styles.settingSub}>
            Hide names and amounts on notifications. Recommended for lock-screen privacy.
          </Text>
        </View>
        <Switch
          value={preferences.privatePreview}
          disabled={!preferences.masterEnabled || loading}
          onValueChange={(val) => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            setPrivatePreview(val);
          }}
          trackColor={{ false: isDark ? '#2A2A3C' : '#E2E8F0', true: colors.accent.green }}
          thumbColor="#FFFFFF"
        />
      </View>

      <TouchableOpacity
        style={styles.expandHeader}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          setShowUpcoming((prev) => !prev);
        }}
      >
        <View style={styles.settingMeta}>
          <Text style={styles.settingTitle}>
            Upcoming reminders ({diagnostics?.status.pendingCount || 0})
          </Text>
          <Text style={styles.settingSub}>Next: {nextText}</Text>
        </View>
        <Ionicons
          name={showUpcoming ? 'chevron-up' : 'chevron-down'}
          size={18}
          color={colors.text.muted}
        />
      </TouchableOpacity>

      {showUpcoming && (
        <View style={styles.expandBody}>
          {!preferences.masterEnabled ? (
            <Text style={styles.emptyText}>Off in SubDebt. Turn on Notifications to schedule reminders.</Text>
          ) : isBlockedByOS ? (
            <Text style={styles.emptyText}>Blocked by phone settings.</Text>
          ) : (diagnostics?.upcoming || []).length === 0 ? (
            <Text style={styles.emptyText}>
              No future reminders scheduled. Add a due date or expiry date on a bill, recharge, subscription, debt, or credit.
            </Text>
          ) : (
            (diagnostics?.upcoming || []).slice(0, 12).map((item) => (
              <TouchableOpacity
                key={item.identifier}
                style={styles.upcomingRow}
                onPress={() => handleOpenUpcomingItem(item)}
              >
                <View style={styles.settingMeta}>
                  <Text style={styles.upcomingTitle} numberOfLines={1}>
                    {item.displayLabel}
                  </Text>
                  <Text style={styles.upcomingSub}>
                    {item.sourceLabel} · {item.localDateKey} at {item.localTimeLabel}
                    {item.adjustedFromPreferred ? ' (adjusted)' : ''}
                  </Text>
                </View>
                <Ionicons name="chevron-forward" size={14} color={colors.text.muted} />
              </TouchableOpacity>
            ))
          )}
          {(diagnostics?.deferred.length || 0) > 0 && (
            <Text style={styles.deferredNote}>
              {diagnostics?.deferred.length} later reminder(s) waiting for a scheduling slot. SubDebt refills them automatically when opened.
            </Text>
          )}
        </View>
      )}

      <View style={styles.actionBlock}>
        <Text style={styles.miniLabel}>Test channel</Text>
        <View style={styles.presetRow}>
          {CHANNEL_DEFINITIONS.filter((c) => c.id !== NOTIFICATION_CHANNELS.SPENDING).map((ch) => {
            const active = testChannel === ch.id;
            return (
              <TouchableOpacity
                key={ch.id}
                style={[styles.presetChip, active && styles.presetChipActive]}
                onPress={() => setTestChannel(ch.id)}
              >
                <Text style={[styles.presetChipText, active && styles.presetChipTextActive]}>
                  {ch.name}
                </Text>
              </TouchableOpacity>
            );
          })}
        </View>

        <View style={styles.actionRow}>
          <TouchableOpacity
            style={[styles.actionBtn, (!preferences.masterEnabled || busy) && styles.actionBtnDisabled]}
            disabled={!preferences.masterEnabled || busy}
            onPress={handleSendTest}
          >
            {busy ? (
              <ActivityIndicator size="small" color={colors.accent.primary} />
            ) : (
              <Ionicons name="paper-plane-outline" size={14} color={colors.accent.primary} />
            )}
            <Text style={styles.actionBtnText}>Send test reminder</Text>
          </TouchableOpacity>

          {diagnostics?.testReminderScheduledAtMs && (
            <TouchableOpacity style={styles.actionBtn} onPress={cancelTestReminder}>
              <Ionicons name="close-circle-outline" size={14} color={colors.accent.red} />
              <Text style={[styles.actionBtnText, { color: colors.accent.red }]}>Cancel test</Text>
            </TouchableOpacity>
          )}
        </View>
      </View>

      <TouchableOpacity
        style={[styles.expandHeader, { borderBottomWidth: 0 }]}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
          setShowStatus((prev) => !prev);
        }}
      >
        <View style={styles.settingMeta}>
          <Text style={styles.settingTitle}>Reminder status</Text>
          <Text style={styles.settingSub}>OS access, channels, sync health & repair</Text>
        </View>
        <Ionicons
          name={showStatus ? 'chevron-up' : 'chevron-down'}
          size={18}
          color={colors.text.muted}
        />
      </TouchableOpacity>

      {showStatus && diagnostics && (
        <View style={styles.statusPanel}>
          <Text style={styles.statusLine}>OS permission: {diagnostics.permission}</Text>
          <Text style={styles.statusLine}>Last sync: {lastSyncText}</Text>
          <Text style={styles.statusLine}>Pending requests: {diagnostics.status.pendingCount}</Text>
          <Text style={styles.statusLine}>Deferred requests: {diagnostics.status.deferredCount}</Text>
          <Text style={styles.statusLine}>Next reminder: {nextText}</Text>
          {diagnostics.status.lastError && (
            <Text style={[styles.statusLine, { color: colors.accent.amber }]}>
              Note: {diagnostics.status.lastError}
            </Text>
          )}
          {diagnostics.channels.length > 0 && (
            <View style={styles.channelList}>
              {diagnostics.channels.map((ch) => (
                <Text key={ch.id} style={styles.channelLine}>
                  {ch.name}: {ch.blocked ? 'Blocked' : 'Enabled'}
                </Text>
              ))}
            </View>
          )}
          <View style={styles.actionRow}>
            <TouchableOpacity style={styles.actionBtn} onPress={handleRepair} disabled={busy}>
              <Ionicons name="refresh-outline" size={14} color={colors.accent.primary} />
              <Text style={styles.actionBtnText}>Repair reminders</Text>
            </TouchableOpacity>
            <TouchableOpacity style={styles.actionBtn} onPress={openSystemSettings}>
              <Ionicons name="settings-outline" size={14} color={colors.text.secondary} />
              <Text style={[styles.actionBtnText, { color: colors.text.secondary }]}>
                System settings
              </Text>
            </TouchableOpacity>
          </View>
        </View>
      )}
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    sectionCard: {
      backgroundColor: colors.glass.card,
      borderRadius: 20,
      padding: 16,
      marginBottom: 14,
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    sectionHeaderRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      marginBottom: 12,
    },
    sectionTitle: {
      color: colors.text.secondary,
      fontSize: 12,
      fontWeight: '800',
      letterSpacing: 0.7,
      flex: 1,
    },
    statusPill: {
      paddingHorizontal: 8,
      paddingVertical: 3,
      borderRadius: 999,
      borderWidth: 1,
    },
    statusPillText: {
      fontSize: 10,
      fontWeight: '700',
    },
    settingRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingVertical: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
      gap: 12,
    },
    settingMeta: {
      flex: 1,
    },
    settingTitle: {
      color: colors.text.primary,
      fontSize: 14,
      fontWeight: '600',
    },
    settingSub: {
      color: colors.text.muted,
      fontSize: 11.5,
      marginTop: 2,
    },
    alertBanner: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      marginTop: 10,
      marginBottom: 4,
      padding: 10,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(245,158,11,0.12)' : 'rgba(245,158,11,0.1)',
      borderWidth: 0.5,
      borderColor: 'rgba(245,158,11,0.35)',
    },
    alertBannerText: {
      color: colors.text.primary,
      fontSize: 11.5,
      flex: 1,
    },
    bannerActionBtn: {
      paddingHorizontal: 10,
      paddingVertical: 5,
      borderRadius: 8,
      backgroundColor: colors.accent.alpha(0.16),
    },
    bannerActionText: {
      color: colors.accent.primary,
      fontSize: 11,
      fontWeight: '700',
    },
    groupBox: {
      marginTop: 10,
      borderRadius: 14,
      backgroundColor: isDark ? 'rgba(255,255,255,0.025)' : 'rgba(0,0,0,0.02)',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      paddingHorizontal: 10,
    },
    groupDisabled: {
      opacity: 0.48,
    },
    subRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 10,
      paddingVertical: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
    },
    subIconBox: {
      width: 30,
      height: 30,
      borderRadius: 10,
      alignItems: 'center',
      justifyContent: 'center',
    },
    subTitle: {
      color: colors.text.primary,
      fontSize: 13,
      fontWeight: '600',
    },
    subDesc: {
      color: colors.text.muted,
      fontSize: 11,
      marginTop: 1,
    },
    subBlock: {
      paddingVertical: 12,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
    },
    subBlockHeader: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 10,
    },
    timeButton: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 5,
      paddingHorizontal: 10,
      paddingVertical: 7,
      borderRadius: 10,
      backgroundColor: colors.accent.alpha(0.14),
      borderWidth: 1,
      borderColor: colors.accent.alpha(0.35),
    },
    timeButtonText: {
      color: colors.accent.primary,
      fontSize: 12,
      fontWeight: '700',
    },
    presetRow: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      gap: 6,
      marginTop: 8,
    },
    presetChip: {
      paddingHorizontal: 9,
      paddingVertical: 5,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255,255,255,0.05)' : 'rgba(0,0,0,0.04)',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    presetChipActive: {
      backgroundColor: colors.accent.alpha(0.16),
      borderColor: colors.accent.primary,
    },
    presetChipText: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '600',
    },
    presetChipTextActive: {
      color: colors.accent.primary,
      fontWeight: '700',
    },
    expandHeader: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      paddingVertical: 12,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
    },
    expandBody: {
      paddingBottom: 10,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
    },
    emptyText: {
      color: colors.text.muted,
      fontSize: 12,
      paddingVertical: 6,
    },
    upcomingRow: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 8,
      paddingVertical: 8,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
    },
    upcomingTitle: {
      color: colors.text.primary,
      fontSize: 12.5,
      fontWeight: '600',
    },
    upcomingSub: {
      color: colors.text.muted,
      fontSize: 11,
      marginTop: 1,
    },
    deferredNote: {
      color: colors.accent.amber,
      fontSize: 11,
      marginTop: 8,
    },
    actionBlock: {
      paddingVertical: 12,
      borderBottomWidth: 0.5,
      borderBottomColor: colors.glass.cardBorder,
    },
    miniLabel: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '700',
      textTransform: 'uppercase',
      letterSpacing: 0.5,
    },
    actionRow: {
      flexDirection: 'row',
      flexWrap: 'wrap',
      gap: 8,
      marginTop: 10,
    },
    actionBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 6,
      paddingHorizontal: 12,
      paddingVertical: 8,
      borderRadius: 10,
      backgroundColor: colors.accent.alpha(0.12),
      borderWidth: 0.5,
      borderColor: colors.accent.alpha(0.35),
    },
    actionBtnDisabled: {
      opacity: 0.45,
    },
    actionBtnText: {
      color: colors.accent.primary,
      fontSize: 12,
      fontWeight: '700',
    },
    statusPanel: {
      padding: 12,
      borderRadius: 12,
      backgroundColor: isDark ? 'rgba(255,255,255,0.03)' : 'rgba(0,0,0,0.025)',
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      gap: 4,
    },
    statusLine: {
      color: colors.text.secondary,
      fontSize: 11.5,
    },
    channelList: {
      marginTop: 6,
      paddingTop: 6,
      borderTopWidth: 0.5,
      borderTopColor: colors.glass.cardBorder,
      gap: 2,
    },
    channelLine: {
      color: colors.text.muted,
      fontSize: 11,
    },
  });
