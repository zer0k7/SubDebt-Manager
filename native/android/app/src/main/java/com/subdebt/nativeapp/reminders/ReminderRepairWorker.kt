package com.subdebt.nativeapp.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.subdebt.nativeapp.SubDebtApplication

class ReminderRepairWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? SubDebtApplication ?: return Result.failure()
        val outcome = app.reminderReconciler.reconcile(forceReregister = true)
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<ReminderRepairWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ReminderConstants.REPAIR_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
