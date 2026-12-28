package com.subdebt.nativeapp

import android.app.Application
import com.subdebt.nativeapp.data.BackupPreferencesStore
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.data.UniFfiLedgerPort
import com.subdebt.nativeapp.data.UserPreferencesStore
import com.subdebt.nativeapp.reminders.AndroidReminderNotifier
import com.subdebt.nativeapp.reminders.AndroidReminderScheduler
import com.subdebt.nativeapp.reminders.ReminderReconciler
import com.subdebt.nativeapp.security.AppLockManager
import com.subdebt.nativeapp.updates.AppUpdateCoordinator
import com.subdebt.nativeapp.updates.DistributionPolicy
import com.subdebt.nativeapp.updates.PlayInAppUpdatesAdapter
import com.subdebt.nativeapp.updates.UpdatePreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class SubDebtApplication : Application() {
    lateinit var preferencesStore: UserPreferencesStore
        private set

    lateinit var backupPreferencesStore: BackupPreferencesStore
        private set

    lateinit var ledgerRepository: LedgerRepository
        private set

    lateinit var securityRepository: SecurityRepository
        private set

    lateinit var appLockManager: AppLockManager
        private set

    lateinit var reminderScheduler: AndroidReminderScheduler
        private set

    lateinit var reminderNotifier: AndroidReminderNotifier
        private set

    lateinit var reminderReconciler: ReminderReconciler
        private set

    lateinit var updatePreferencesStore: UpdatePreferencesStore
        private set

    lateinit var updateCoordinator: AppUpdateCoordinator
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        preferencesStore = UserPreferencesStore(applicationContext)
        backupPreferencesStore = BackupPreferencesStore(applicationContext)
        val dbFile = File(noBackupFilesDir, LEDGER_DB_FILE_NAME)
        val sharedPort by lazy { UniFfiLedgerPort.openAtPath(dbFile.absolutePath) }
        ledgerRepository = LedgerRepository(portFactory = { sharedPort })
        securityRepository = SecurityRepository(portFactory = { sharedPort })
        appLockManager = AppLockManager()
        reminderScheduler = AndroidReminderScheduler(applicationContext)
        reminderNotifier = AndroidReminderNotifier(applicationContext)
        reminderNotifier.ensureChannels()
        reminderReconciler =
            ReminderReconciler(
                repository = ledgerRepository,
                scheduler = reminderScheduler,
                notifier = reminderNotifier,
            )
        updatePreferencesStore = UpdatePreferencesStore(applicationContext)
        val installerPkg =
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    packageManager.getInstallSourceInfo(packageName).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getInstallerPackageName(packageName)
                }
            }.getOrNull()
        val dist = DistributionPolicy.detectDistribution(packageName, BuildConfig.DEBUG, installerPkg)
        updateCoordinator =
            AppUpdateCoordinator(
                installedPackage = packageName,
                installedVersionName = BuildConfig.VERSION_NAME,
                installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                distribution = dist,
                prefsStore = updatePreferencesStore,
                playAdapter = PlayInAppUpdatesAdapter(applicationContext),
                scope = appScope,
            )
        updateCoordinator.hydrate()
    }

    companion object {
        const val LEDGER_DB_FILE_NAME = "subdebt_ledger_v1.db"
    }
}
