import React, { useMemo, useState } from 'react';
import {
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
  LEAD_DAY_PRESETS,
  NOTIFICATION_CHANNELS,
  REMINDER_TIME_PRESETS,
} from '../../constants/notifications';
import { useNotifications } from '../../hooks/useNotifications';
import { useTheme } from '../../hooks/useTheme';
import { NotificationChannelId, NotificationPreferences } from '../../types/notifications';
import { getContrastInk, getHomePalette } from '../../utils/homeFormat';
import { formatTime24, formatTimeLabel, parseTimeString } from '../../utils/notificationDate';
import {
  SettingsActionButton,
  SettingsBadge,
  SettingsRow,
  SettingsSectionCard,
} from '../settings/SettingsPrimitives';

interface ReminderSettingsSectionProps {
  isCompact?: boolean;
  onShowMessage?: (title: string, message: string, isError?: boolean) => void;
}

const CATEGORY_ROWS: ReadonlyArray<{
  key: keyof NotificationPreferences['categories'];
  title: string;
  subtitle: string;
  icon: keyof typeof Ionicons.glyphMap;
}> = [
  {
    key: 'billsRecharges',
    title: 'Bills & recharges',
    subtitle: 'Due dates and expiring prepaid plans',
    icon: 'flash-outline',
  },
  {
    key: 'subscriptionsTrials',
    title: 'Subscriptions & trials',
    subtitle: 'Upcoming renewals and ending trials',
    icon: 'repeat-outline',
  },
  {
    key: 'debts',
    title: 'Money I owe',
    subtitle: 'Due dates for borrowed balances',
    icon: 'arrow-up-circle-outline',
  },
  {
    key: 'credits',
    title: 'Money owed to me',
    subtitle: 'Expected return dates for lent money',
    icon: 'arrow-down-circle-outline',
  },
  {
    key: 'monthlyBudget',
    title: 'Monthly budget',
    subtitle: 'Alerts at 80% and 100% each month',
    icon: 'pie-chart-outline',
  },
  {
    key: 'categoryBudgets',
    title: 'Category budgets',
    subtitle: 'Separate 80% and 100% limit alerts',
    icon: 'layers-outline',
  },
];

export const ReminderSettingsSection: React.FC<ReminderSettingsSectionProps> = ({
  isCompact = false,
  onShowMessage,
}) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const router = useRouter();
  const trackOff = isDark ? 'rgba(255, 255, 255, 0.14)' : 'rgba(15, 23, 42, 0.14)';

  const {
    preferences,
    diagnostics,
    loading,
    busy,
    setMasterEnabled,
    setCategoryEnabled,
    setReminderTime,
    setDefaultLeadDays,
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

  const handleToggleLeadDay = async (day: number) => {
    Haptics.selectionAsync();
    const current = preferences.defaultLeadDays || [1, 0];
    const exists = current.includes(day);
    if (exists && current.length === 1) {
      return;
    }
    const next = exists ? current.filter((d) => d !== day) : [...current, day];
    await setDefaultLeadDays(next);
  };

  const handleSendTest = async () => {
    const res = await sendTestReminder(testChannel);
    if (res.success) {
      onShowMessage?.(
        'Test reminder scheduled',
        'A test notification will arrive in about 5 seconds.',
        false
      );
    } else {
      onShowMessage?.(
        'Unable to send test',
        res.error || 'Please check notification settings.',
        true
      );
    }
  };

  const handleRepair = async () => {
    const res = await repairReminders();
    if (res.success) {
      onShowMessage?.(
        'Reminders rebuilt',
        `Cleared stale alarms and scheduled ${res.status.pendingCount} dynamic reminder(s).`,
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

  const badge = !preferences.masterEnabled
    ? { label: 'Off', color: colors.text.muted, bg: palette.surfaceMuted }
    : isBlockedByOS
    ? { label: 'Blocked', color: palette.neg, bg: palette.negBg }
    : isUndetermined
    ? { label: 'Permission', color: palette.warn, bg: palette.warnBg }
    : blockedChannels.length > 0
    ? { label: `${blockedChannels.length} muted`, color: palette.warn, bg: palette.warnBg }
    : { label: 'Active', color: palette.pos, bg: palette.posBg };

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

  const activeChipInk = getContrastInk(palette.accent);
  const selectedDays = preferences.defaultLeadDays || [1, 0];

  return (
    <SettingsSectionCard
      title="Reminders & Alerts"
      subtitle="Dynamic one-shot notifications per item"
      palette={palette}
      isCompact={isCompact}
      rightSlot={
        <SettingsBadge label={badge.label} color={badge.color} backgroundColor={badge.bg} />
      }
    >
      <SettingsRow
        icon="notifications-outline"
        title="Notifications"
        subtitle="No daily spam · fires only for real due dates"
        palette={palette}
        rightSlot={
          <Switch
            value={preferences.masterEnabled}
            disabled={loading}
            onValueChange={(val) => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setMasterEnabled(val);
            }}
            trackColor={{ false: trackOff, true: palette.accent }}
            thumbColor="#FFFFFF"
          />
        }
      />

      {preferences.masterEnabled && (isBlockedByOS || isUndetermined) && (
        <View
          style={[
            styles.banner,
            { backgroundColor: isBlockedByOS ? palette.negBg : palette.warnBg },
          ]}
        >
          <Ionicons
            name={isBlockedByOS ? 'ban-outline' : 'alert-circle-outline'}
            size={16}
            color={isBlockedByOS ? palette.neg : palette.warn}
          />
          <Text style={[styles.bannerText, { color: colors.text.primary }]}>
            {isBlockedByOS
              ? 'Blocked by phone settings. Enable notifications in Android.'
              : 'Allow notification permission so reminders can appear.'}
          </Text>
          <TouchableOpacity
            style={[styles.bannerBtn, { backgroundColor: palette.surface }]}
            onPress={() => (isBlockedByOS ? openSystemSettings() : requestPermission())}
          >
            <Text style={[styles.bannerBtnText, { color: palette.accent }]}>
              {isBlockedByOS ? 'Open' : 'Allow'}
            </Text>
          </TouchableOpacity>
        </View>
      )}

      {diagnostics?.status.unsynced && !isBlockedByOS && !isUndetermined && (
        <View style={[styles.banner, { backgroundColor: palette.warnBg }]}>
          <Ionicons name="warning-outline" size={16} color={palette.warn} />
          <Text style={[styles.bannerText, { color: colors.text.primary }]}>
            {diagnostics.status.lastError || 'Reminders need attention.'}
          </Text>
          <TouchableOpacity
            style={[styles.bannerBtn, { backgroundColor: palette.surface }]}
            onPress={handleRepair}
          >
            <Text style={[styles.bannerBtnText, { color: palette.accent }]}>Fix</Text>
          </TouchableOpacity>
        </View>
      )}

      <SettingsRow
        icon="chatbubble-ellipses-outline"
        title="Show names & amounts"
        subtitle={
          preferences.privatePreview
            ? 'Hidden on notifications for lock-screen privacy'
            : 'Shows exact item name, amount & due date'
        }
        palette={palette}
        disabledVisual={!preferences.masterEnabled}
        rightSlot={
          <Switch
            value={!preferences.privatePreview}
            disabled={!preferences.masterEnabled || loading}
            onValueChange={(showDetails) => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setPrivatePreview(!showDetails);
            }}
            trackColor={{ false: trackOff, true: palette.accent }}
            thumbColor="#FFFFFF"
          />
        }
      />

      <View
        style={[
          styles.innerGroup,
          { backgroundColor: palette.surfaceMuted },
          !preferences.masterEnabled && styles.disabled,
        ]}
      >
        {CATEGORY_ROWS.map((row, index) => {
          const isLast = index === CATEGORY_ROWS.length - 1;
          return (
            <View
              key={row.key}
              style={[
                styles.catRow,
                !isLast && { borderBottomWidth: 1, borderBottomColor: palette.divider },
              ]}
            >
              <Ionicons name={row.icon} size={17} color={palette.accent} />
              <View style={styles.catMeta}>
                <Text style={[styles.catTitle, { color: colors.text.primary }]} numberOfLines={1}>
                  {row.title}
                </Text>
                <Text style={[styles.catSub, { color: colors.text.muted }]} numberOfLines={1}>
                  {row.subtitle}
                </Text>
              </View>
              <Switch
                value={preferences.categories[row.key]}
                disabled={!preferences.masterEnabled || loading}
                onValueChange={(val) => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setCategoryEnabled(row.key, val);
                }}
                trackColor={{ false: trackOff, true: palette.accent }}
                thumbColor="#FFFFFF"
              />
            </View>
          );
        })}
      </View>

      <SettingsRow
        icon="calendar-number-outline"
        title="When to remind"
        subtitle="Select one or more days before due date"
        palette={palette}
        disabledVisual={!preferences.masterEnabled}
      >
        <View style={styles.chipRow}>
          {LEAD_DAY_PRESETS.map((preset) => {
            const active = selectedDays.includes(preset.value);
            return (
              <TouchableOpacity
                key={preset.value}
                style={[
                  styles.chip,
                  { backgroundColor: active ? palette.accent : palette.surfaceMuted },
                ]}
                disabled={!preferences.masterEnabled || busy}
                onPress={() => handleToggleLeadDay(preset.value)}
              >
                <Text
                  style={[
                    styles.chipText,
                    { color: active ? activeChipInk : colors.text.secondary },
                  ]}
                >
                  {preset.label}
                </Text>
              </TouchableOpacity>
            );
          })}
        </View>
      </SettingsRow>

      <SettingsRow
        icon="time-outline"
        title="Preferred time"
        subtitle="Due-today items added late catch the next slot"
        palette={palette}
        disabledVisual={!preferences.masterEnabled}
        rightSlot={
          <TouchableOpacity
            style={[styles.timePill, { backgroundColor: palette.accentSoft }]}
            disabled={!preferences.masterEnabled}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              setShowTimePicker(true);
            }}
          >
            <Text style={[styles.timePillText, { color: palette.accent }]}>
              {formatTimeLabel(preferences.reminderTime)}
            </Text>
          </TouchableOpacity>
        }
      >
        <View style={styles.chipRow}>
          {REMINDER_TIME_PRESETS.map((preset) => {
            const active = preferences.reminderTime === preset.value;
            return (
              <TouchableOpacity
                key={preset.value}
                style={[
                  styles.chip,
                  { backgroundColor: active ? palette.accent : palette.surfaceMuted },
                ]}
                disabled={!preferences.masterEnabled}
                onPress={() => {
                  Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                  setReminderTime(preset.value);
                }}
              >
                <Text
                  style={[
                    styles.chipText,
                    { color: active ? activeChipInk : colors.text.secondary },
                  ]}
                >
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
      </SettingsRow>

      <SettingsRow
        icon="calendar-outline"
        title={`Upcoming (${diagnostics?.status.pendingCount || 0})`}
        subtitle={`Next: ${nextText}`}
        palette={palette}
        onPress={() => setShowUpcoming((prev) => !prev)}
        rightSlot={
          <Ionicons
            name={showUpcoming ? 'chevron-up' : 'chevron-down'}
            size={17}
            color={colors.text.muted}
          />
        }
      >
        {showUpcoming && (
          <View style={[styles.detailPanel, { backgroundColor: palette.surfaceMuted }]}>
            {!preferences.masterEnabled ? (
              <Text style={[styles.emptyText, { color: colors.text.muted }]}>
                Turn on Notifications to schedule reminders.
              </Text>
            ) : isBlockedByOS ? (
              <Text style={[styles.emptyText, { color: colors.text.muted }]}>
                Blocked by phone settings.
              </Text>
            ) : isUndetermined ? (
              <Text style={[styles.emptyText, { color: colors.text.muted }]}>
                Allow notification permission first.
              </Text>
            ) : (diagnostics?.upcoming || []).length === 0 ? (
              <Text style={[styles.emptyText, { color: colors.text.muted }]}>
                No future reminders scheduled yet.
              </Text>
            ) : (
              (diagnostics?.upcoming || []).slice(0, 12).map((item, idx) => (
                <TouchableOpacity
                  key={item.identifier}
                  style={[
                    styles.upcomingRow,
                    idx > 0 && { borderTopWidth: 1, borderTopColor: palette.divider },
                  ]}
                  onPress={() => handleOpenUpcomingItem(item)}
                >
                  <View style={styles.catMeta}>
                    <Text
                      style={[styles.upcomingTitle, { color: colors.text.primary }]}
                      numberOfLines={1}
                    >
                      {item.previewTitle || item.displayLabel}
                    </Text>
                    {item.previewBody ? (
                      <Text
                        style={[styles.upcomingBody, { color: colors.text.secondary }]}
                        numberOfLines={1}
                      >
                        {item.previewBody}
                      </Text>
                    ) : null}
                    <Text style={[styles.catSub, { color: colors.text.muted }]} numberOfLines={1}>
                      {item.localDateKey} at {item.localTimeLabel}
                      {item.adjustedFromPreferred ? ' (adjusted)' : ''}
                    </Text>
                  </View>
                  <Ionicons name="chevron-forward" size={14} color={colors.text.muted} />
                </TouchableOpacity>
              ))
            )}
            {(diagnostics?.deferred.length || 0) > 0 && (
              <Text style={[styles.deferredNote, { color: palette.warn }]}>
                {diagnostics?.deferred.length} later reminder(s) queued automatically.
              </Text>
            )}
          </View>
        )}
      </SettingsRow>

      <SettingsRow
        icon="paper-plane-outline"
        title="Test notification"
        subtitle="Pick a channel and send a 5-second test"
        palette={palette}
      >
        <View style={styles.testBlock}>
          <View style={styles.chipRow}>
            {CHANNEL_DEFINITIONS.filter((c) => c.id !== NOTIFICATION_CHANNELS.SPENDING).map((ch) => {
              const active = testChannel === ch.id;
              return (
                <TouchableOpacity
                  key={ch.id}
                  style={[
                    styles.chip,
                    { backgroundColor: active ? palette.accent : palette.surfaceMuted },
                  ]}
                  onPress={() => {
                    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                    setTestChannel(ch.id);
                  }}
                >
                  <Text
                    style={[
                      styles.chipText,
                      { color: active ? activeChipInk : colors.text.secondary },
                    ]}
                  >
                    {ch.name}
                  </Text>
                </TouchableOpacity>
              );
            })}
          </View>

          <View style={styles.buttonRow}>
            <SettingsActionButton
              label="Send test"
              icon="paper-plane-outline"
              palette={palette}
              variant="soft"
              flex
              loading={busy}
              disabled={!preferences.masterEnabled}
              onPress={handleSendTest}
            />
            {diagnostics?.testReminderScheduledAtMs ? (
              <SettingsActionButton
                label="Cancel"
                icon="close-outline"
                palette={palette}
                variant="danger"
                flex
                onPress={cancelTestReminder}
              />
            ) : null}
          </View>
        </View>
      </SettingsRow>

      <SettingsRow
        icon="pulse-outline"
        title="Status & cleanup"
        subtitle="Clear old repeating alarms & inspect channels"
        palette={palette}
        showDivider={false}
        onPress={() => setShowStatus((prev) => !prev)}
        rightSlot={
          <Ionicons
            name={showStatus ? 'chevron-up' : 'chevron-down'}
            size={17}
            color={colors.text.muted}
          />
        }
      >
        {showStatus && diagnostics && (
          <View style={[styles.detailPanel, { backgroundColor: palette.surfaceMuted }]}>
            <View style={styles.statusGrid}>
              <Text style={[styles.statusLine, { color: colors.text.secondary }]}>
                Permission: {diagnostics.permission}
              </Text>
              <Text style={[styles.statusLine, { color: colors.text.secondary }]}>
                Last sync: {lastSyncText}
              </Text>
              <Text style={[styles.statusLine, { color: colors.text.secondary }]}>
                Scheduled: {diagnostics.status.pendingCount} · Queued: {diagnostics.status.deferredCount}
              </Text>
              <Text style={[styles.statusLine, { color: colors.text.secondary }]}>
                Next: {nextText}
              </Text>
              {diagnostics.status.lastError ? (
                <Text style={[styles.statusLine, { color: palette.warn }]}>
                  Note: {diagnostics.status.lastError}
                </Text>
              ) : null}
            </View>

            {diagnostics.channels.length > 0 && (
              <View style={[styles.channelList, { borderTopColor: palette.divider }]}>
                {diagnostics.channels.map((ch) => (
                  <Text key={ch.id} style={[styles.channelLine, { color: colors.text.muted }]}>
                    {ch.name}: {ch.blocked ? 'Blocked' : 'Enabled'}
                  </Text>
                ))}
              </View>
            )}

            <View style={styles.buttonRow}>
              <SettingsActionButton
                label="Rebuild & clean"
                icon="refresh-outline"
                palette={palette}
                variant="soft"
                flex
                disabled={busy}
                onPress={handleRepair}
              />
              <SettingsActionButton
                label="Android settings"
                icon="settings-outline"
                palette={palette}
                variant="neutral"
                flex
                onPress={openSystemSettings}
              />
            </View>
          </View>
        )}
      </SettingsRow>
    </SettingsSectionCard>
  );
};

const styles = StyleSheet.create({
  disabled: {
    opacity: 0.48,
  },
  banner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 12,
    marginVertical: 6,
  },
  bannerText: {
    flex: 1,
    fontSize: 12,
    lineHeight: 16,
    fontWeight: '500',
  },
  bannerBtn: {
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 9,
  },
  bannerBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  innerGroup: {
    borderRadius: 14,
    paddingHorizontal: 12,
    marginVertical: 6,
  },
  catRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingVertical: 8,
  },
  catMeta: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  catTitle: {
    fontSize: 13.5,
    fontWeight: '600',
  },
  catSub: {
    fontSize: 11.5,
    fontWeight: '500',
  },
  timePill: {
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 10,
  },
  timePillText: {
    fontSize: 12.5,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  chipRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  chip: {
    paddingHorizontal: 11,
    paddingVertical: 7,
    borderRadius: 10,
  },
  chipText: {
    fontSize: 12,
    fontWeight: '600',
  },
  testBlock: {
    gap: 10,
  },
  buttonRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  detailPanel: {
    borderRadius: 14,
    padding: 12,
    gap: 10,
  },
  emptyText: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  upcomingRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingVertical: 8,
  },
  upcomingTitle: {
    fontSize: 13,
    fontWeight: '700',
  },
  upcomingBody: {
    fontSize: 12,
    fontWeight: '500',
  },
  deferredNote: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  statusGrid: {
    gap: 4,
  },
  statusLine: {
    fontSize: 12,
    fontWeight: '500',
  },
  channelList: {
    borderTopWidth: 1,
    paddingTop: 8,
    gap: 3,
  },
  channelLine: {
    fontSize: 12,
    fontWeight: '500',
  },
});
