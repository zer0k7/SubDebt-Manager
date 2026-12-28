package com.subdebt.nativeapp.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.subdebt.nativeapp.data.DomainGroupedAlarmSlot

data class ScheduledAlarmRecord(
    val slotKey: String,
    val fireAtEpochMs: Long,
    val generation: Long,
)

interface ReminderSchedulerPort {
    fun scheduleSlot(slot: DomainGroupedAlarmSlot): Result<Unit>

    fun cancelSlot(slotKey: String)

    fun currentScheduledKeys(): Set<String>

    fun canPostNotifications(): Boolean

    fun isChannelMuted(channelId: String): Boolean
}

class AndroidReminderScheduler(
    private val context: Context,
) : ReminderSchedulerPort {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs = context.getSharedPreferences("subdebt_alarm_keys", Context.MODE_PRIVATE)

    override fun scheduleSlot(slot: DomainGroupedAlarmSlot): Result<Unit> =
        runCatching {
            val pi =
                buildPendingIntent(slot, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    ?: error("pending_intent_null")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, slot.fireAtEpochMs, pi)
            val updated = currentScheduledKeys() + slot.slotKey
            prefs.edit().putStringSet(KEY_SLOTS, updated).apply()
        }

    override fun cancelSlot(slotKey: String) {
        val intent =
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_FIRE_SLOT
                data = slotUri(slotKey)
            }
        val pi =
            PendingIntent.getBroadcast(
                context,
                slotKey.hashCode(),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
        val updated = currentScheduledKeys() - slotKey
        prefs.edit().putStringSet(KEY_SLOTS, updated).apply()
    }

    override fun currentScheduledKeys(): Set<String> = prefs.getStringSet(KEY_SLOTS, emptySet())?.toSet().orEmpty()

    override fun canPostNotifications(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (!nm.areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun isChannelMuted(channelId: String): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val ch = nm.getNotificationChannel(channelId) ?: return false
        return ch.importance == android.app.NotificationManager.IMPORTANCE_NONE
    }

    private fun buildPendingIntent(
        slot: DomainGroupedAlarmSlot,
        flags: Int,
    ): PendingIntent? {
        val intent =
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_FIRE_SLOT
                data = slotUri(slot.slotKey)
                putExtra(ReminderConstants.EXTRA_SLOT_KEY, slot.slotKey)
                putStringArrayListExtra(ReminderConstants.EXTRA_LOGICAL_KEYS, ArrayList(slot.logicalKeys))
                putExtra(ReminderConstants.EXTRA_CHANNEL, slot.channel.id)
                putExtra(ReminderConstants.EXTRA_GENERATION, slot.generation)
                putExtra(ReminderConstants.EXTRA_ROUTE_KIND, slot.primaryRouteKind)
                putExtra(ReminderConstants.EXTRA_ITEM_ID, slot.primaryItemId)
            }
        return PendingIntent.getBroadcast(context, slot.slotKey.hashCode(), intent, flags)
    }

    private fun slotUri(slotKey: String): Uri =
        Uri
            .Builder()
            .scheme(ReminderConstants.URI_SCHEME)
            .authority(ReminderConstants.URI_HOST)
            .appendPath("slot")
            .appendPath(slotKey)
            .build()

    companion object {
        private const val KEY_SLOTS = "owned_slot_keys"
    }
}
