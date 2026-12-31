package com.subdebt.nativeapp.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.subdebt.nativeapp.MainActivity
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.data.DomainGroupedAlarmSlot
import com.subdebt.nativeapp.data.DomainPendingBudgetAlert
import com.subdebt.nativeapp.data.DomainReminderChannel
import java.security.MessageDigest

interface ReminderNotifierPort {
    fun ensureChannels()

    fun postSlot(
        slot: DomainGroupedAlarmSlot,
        title: String,
        body: String,
    )

    fun postBudgetAlert(
        alert: DomainPendingBudgetAlert,
        title: String,
        body: String,
    )

    fun postTestReminder(): Boolean

    fun dismiss(slotKey: String)

    fun dismissTestReminder()

    fun dismissAllOwned()
}

object ReminderNotificationIds {
    fun forSlot(slotKey: String): Int = stablePositiveId("slot:$slotKey")

    fun forBudget(logicalKey: String): Int = stablePositiveId("budget:$logicalKey")

    private fun stablePositiveId(raw: String): Int {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val value =
            ((digest[0].toInt() and 0x7F) shl 24) or
                ((digest[1].toInt() and 0xFF) shl 16) or
                ((digest[2].toInt() and 0xFF) shl 8) or
                (digest[3].toInt() and 0xFF)
        val nonZero = if (value == 0) 1 else value
        return if (nonZero == ReminderConstants.TEST_NOTIFICATION_ID) nonZero + 1 else nonZero
    }
}

class AndroidReminderNotifier(
    private val context: Context,
) : ReminderNotifierPort {
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val ownedChannelIds: Set<String> =
        buildSet {
            DomainReminderChannel.entries.forEach { add(ReminderCopy.channelId(it)) }
            add(ReminderConstants.CHANNEL_BUDGETS)
            add(ReminderConstants.CHANNEL_TEST)
        }

    override fun ensureChannels() {
        DomainReminderChannel.entries.forEach { ch ->
            val id = ReminderCopy.channelId(ch)
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        id,
                        ReminderCopy.channelTitle(ch),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = ReminderCopy.channelDescription(ch)
                        lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                    },
                )
            }
        }
        if (nm.getNotificationChannel(ReminderConstants.CHANNEL_TEST) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    ReminderConstants.CHANNEL_TEST,
                    "Diagnostics",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Cancellable local test reminders."
                },
            )
        }
    }

    override fun postSlot(
        slot: DomainGroupedAlarmSlot,
        title: String,
        body: String,
    ) {
        ensureChannels()
        val channelId = ReminderCopy.channelId(slot.channel)
        val notifId = ReminderNotificationIds.forSlot(slot.slotKey)
        val notification =
            NotificationCompat
                .Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(body)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(buildTapIntent(slot.primaryRouteKind, slot.primaryItemId, notifId))
                .build()
        nm.notify(ReminderConstants.NOTIFICATION_TAG, notifId, notification)
    }

    override fun postBudgetAlert(
        alert: DomainPendingBudgetAlert,
        title: String,
        body: String,
    ) {
        ensureChannels()
        val notifId = ReminderNotificationIds.forBudget(alert.logicalKey)
        val notification =
            NotificationCompat
                .Builder(context, ReminderConstants.CHANNEL_BUDGETS)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(body)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(buildTapIntent("activity", null, notifId))
                .build()
        nm.notify(ReminderConstants.NOTIFICATION_TAG, notifId, notification)
    }

    override fun postTestReminder(): Boolean {
        ensureChannels()
        if (!nm.areNotificationsEnabled()) return false
        val (title, body) = ReminderCopy.privatePreview()
        val notification =
            NotificationCompat
                .Builder(context, ReminderConstants.CHANNEL_TEST)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(buildTapIntent("plans", null, ReminderConstants.TEST_NOTIFICATION_ID))
                .build()
        nm.notify(ReminderConstants.NOTIFICATION_TAG, ReminderConstants.TEST_NOTIFICATION_ID, notification)
        return true
    }

    override fun dismiss(slotKey: String) {
        val notifId = ReminderNotificationIds.forSlot(slotKey)
        nm.cancel(ReminderConstants.NOTIFICATION_TAG, notifId)
    }

    override fun dismissTestReminder() {
        nm.cancel(ReminderConstants.NOTIFICATION_TAG, ReminderConstants.TEST_NOTIFICATION_ID)
    }

    override fun dismissAllOwned() {
        val active = runCatching { nm.activeNotifications }.getOrNull().orEmpty()
        active.forEach { sbn ->
            val isTagged = sbn.tag == ReminderConstants.NOTIFICATION_TAG
            val isOwnedChannel = sbn.notification.channelId in ownedChannelIds
            val isTest = sbn.id == ReminderConstants.TEST_NOTIFICATION_ID
            if (isTagged || isOwnedChannel || isTest) {
                nm.cancel(sbn.tag, sbn.id)
            }
        }
    }

    private fun buildTapIntent(
        routeKind: String,
        itemId: String?,
        requestCode: Int,
    ): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java).apply {
                action = ReminderConstants.ACTION_NOTIFICATION_TAP
                flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(ReminderConstants.EXTRA_ROUTE_KIND, routeKind)
                if (!itemId.isNullOrBlank()) {
                    putExtra(ReminderConstants.EXTRA_ITEM_ID, itemId)
                }
            }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
