package com.subdebt.nativeapp.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.subdebt.nativeapp.SubDebtApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? SubDebtApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    when (action) {
                        ReminderConstants.ACTION_FIRE_SLOT -> {
                            val slotKey = intent.getStringExtra(ReminderConstants.EXTRA_SLOT_KEY) ?: return@withTimeoutOrNull
                            val keys = intent.getStringArrayListExtra(ReminderConstants.EXTRA_LOGICAL_KEYS).orEmpty()
                            val channel = intent.getStringExtra(ReminderConstants.EXTRA_CHANNEL).orEmpty()
                            val gen = intent.getLongExtra(ReminderConstants.EXTRA_GENERATION, 0L)
                            app.reminderReconciler.handleAlarmFired(slotKey, keys, channel, gen)
                            app.reminderReconciler.reconcile(forceReregister = false)
                        }
                        Intent.ACTION_BOOT_COMPLETED,
                        Intent.ACTION_MY_PACKAGE_REPLACED,
                        Intent.ACTION_TIME_CHANGED,
                        Intent.ACTION_TIMEZONE_CHANGED,
                        -> {
                            ReminderRepairWorker.enqueue(context)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
