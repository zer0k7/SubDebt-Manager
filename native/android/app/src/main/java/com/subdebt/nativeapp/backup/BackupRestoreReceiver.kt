package com.subdebt.nativeapp.backup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.subdebt.nativeapp.SubDebtApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BackupRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pending = goAsync()
        val app =
            context.applicationContext as? SubDebtApplication ?: run {
                pending.finish()
                return
            }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val prefs = app.backupPreferencesStore.snapshot()
                BackupScheduler.scheduleDailyFolder(context.applicationContext, prefs)
                BackupScheduler.scheduleDriveAuto(context.applicationContext, prefs)
            }
            pending.finish()
        }
    }
}
