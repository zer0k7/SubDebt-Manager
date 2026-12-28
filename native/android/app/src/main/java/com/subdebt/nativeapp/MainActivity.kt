package com.subdebt.nativeapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subdebt.nativeapp.backup.BackupScheduler
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.NotificationTapRoute
import com.subdebt.nativeapp.reminders.ReminderConstants
import com.subdebt.nativeapp.security.BiometricAuthHelper
import com.subdebt.nativeapp.state.AppPhase
import com.subdebt.nativeapp.state.AppShellViewModel
import com.subdebt.nativeapp.state.LedgerViewModelFactory
import com.subdebt.nativeapp.ui.navigation.SubDebtAppRoot
import com.subdebt.nativeapp.ui.theme.SubDebtTheme

class MainActivity : FragmentActivity() {
    private lateinit var viewModel: AppShellViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val app = application as SubDebtApplication
        val factory =
            LedgerViewModelFactory(
                repository = app.ledgerRepository,
                preferencesRepository = app.preferencesStore,
                reminderReconciler = app.reminderReconciler,
                reminderScheduler = app.reminderScheduler,
                reminderNotifier = app.reminderNotifier,
                securityRepository = app.securityRepository,
                backupPreferencesStore = app.backupPreferencesStore,
                appLockManager = app.appLockManager,
            )
        viewModel = ViewModelProvider(this, factory)[AppShellViewModel::class.java]
        dispatchTapIntent(intent)

        var keepSplash = true
        splashScreen.setKeepOnScreenCondition { keepSplash }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            keepSplash = uiState.appPhase == AppPhase.STARTING || uiState.appPhase == AppPhase.LOADING_PREFS
            val preferences by app.preferencesStore.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = AppPreferences(),
            )
            LaunchedEffect(uiState.appPhase) {
                if (uiState.appPhase == AppPhase.READY) {
                    app.reminderReconciler.reconcile(forceReregister = false)
                    val secPrefs = app.backupPreferencesStore.snapshot()
                    BackupScheduler.scheduleDailyFolder(applicationContext, secPrefs)
                    BackupScheduler.scheduleDriveAuto(applicationContext, secPrefs)
                    if (!viewModel.appLockManager.state.value.isLocked) {
                        app.updateCoordinator.maybeAutoCheckOnForeground()
                    }
                }
            }
            val updateState by app.updateCoordinator.state.collectAsStateWithLifecycle()
            val canBio = BiometricAuthHelper.canAuthenticate(this)
            SubDebtTheme(preferences = preferences) {
                SubDebtAppRoot(
                    viewModel = viewModel,
                    preferences = preferences,
                    updateState = updateState,
                    onCheckUpdatesNow = { app.updateCoordinator.checkNow(manual = true) },
                    onSelectUpdateSource = app.updateCoordinator::selectSource,
                    onToggleAutoUpdateCheck = app.updateCoordinator::setAutoCheckEnabled,
                    onSkipUpdateCandidate = app.updateCoordinator::skipCandidate,
                    onWhatsNewOpened = app.updateCoordinator::markWhatsNewSeen,
                    canUseBiometrics = canBio,
                    onRequestBiometrics = {
                        val expectedGen = viewModel.appLockManager.state.value.sessionGeneration
                        BiometricAuthHelper.authenticate(
                            activity = this,
                            title = "Unlock SubDebt",
                            subtitle = "Verify identity to view your ledger",
                            onSuccess = { viewModel.appLockManager.unlockWithGeneration(expectedGen) },
                            onFailure = {},
                        )
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.appLockManager.onAppResumed()
    }

    override fun onStop() {
        super.onStop()
        viewModel.security?.clearReveals()
        viewModel.appLockManager.onAppBackgrounded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchTapIntent(intent)
    }

    private fun dispatchTapIntent(intent: Intent?) {
        if (intent?.action != ReminderConstants.ACTION_NOTIFICATION_TAP) return
        val kind = intent.getStringExtra(ReminderConstants.EXTRA_ROUTE_KIND) ?: return
        val itemId = intent.getStringExtra(ReminderConstants.EXTRA_ITEM_ID)
        viewModel.onNotificationTap(NotificationTapRoute(kind, itemId))
    }
}
