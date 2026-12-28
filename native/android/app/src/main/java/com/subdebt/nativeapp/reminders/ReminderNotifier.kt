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

class AndroidReminderNotifier(
    private val context: Context,
) : ReminderNotifierPort {
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun ensureChannels() {
        DomainReminderChannel.entries.forEach { ch ->
            val id = ReminderCopy.channelId(ch)
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(id, ReminderCopy.channelTitle(ch), NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = ReminderCopy.channelDescription(ch)
                        lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                    },
                )
            }
        }
        if (nm.getNotificationChannel(ReminderConstants.CHANNEL_TEST) == null) {
            nm.createNotificationChannel(
                NotificationChannel(ReminderConstants.CHANNEL_TEST, "Diagnostics", NotificationManager.IMPORTANCE_DEFAULT).apply {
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
        val notification =
            NotificationCompat
                .Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(buildTapIntent(slot.primaryRouteKind, slot.primaryItemId, slot.slotKey.hashCode()))
                .build()
        nm.notify(slot.slotKey.hashCode(), notification)
    }

    override fun postBudgetAlert(
        alert: DomainPendingBudgetAlert,
        title: String,
        body: String,
    ) {
        ensureChannels()
        val notifId = ReminderConstants.BUDGET_NOTIFICATION_BASE + alert.logicalKey.hashCode().and(0x0FFF)
        val notification =
            NotificationCompat
                .Builder(context, ReminderConstants.CHANNEL_BUDGETS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(buildTapIntent("activity", null, notifId))
                .build()
        nm.notify(notifId, notification)
    }

    override fun postTestReminder(): Boolean {
        ensureChannels()
        if (!nm.areNotificationsEnabled()) return false
        val (title, body) = ReminderCopy.privatePreview()
        val notification =
            NotificationCompat
                .Builder(context, ReminderConstants.CHANNEL_TEST)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(buildTapIntent("plans", null, ReminderConstants.TEST_NOTIFICATION_ID))
                .build()
        nm.notify(ReminderConstants.TEST_NOTIFICATION_ID, notification)
        return true
    }

    override fun dismiss(slotKey: String) {
        nm.cancel(slotKey.hashCode())
    }

    override fun dismissTestReminder() {
        nm.cancel(ReminderConstants.TEST_NOTIFICATION_ID)
    }

    override fun dismissAllOwned() {
        nm.cancelAll()
    }

    private fun buildTapIntent(
        routeKind: String,
        itemId: String?,
        requestCode: Int,
    ): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java).apply {
                action = ReminderConstants.ACTION_NOTIFICATION_TAP
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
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
