package com.subdebt.nativeapp.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.BackupPreferencesStore
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.NotificationTapRoute
import com.subdebt.nativeapp.data.OnboardingGoal
import com.subdebt.nativeapp.data.PreferencesRepository
import com.subdebt.nativeapp.data.RowDensity
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.reminders.ReminderNotifierPort
import com.subdebt.nativeapp.reminders.ReminderReconciler
import com.subdebt.nativeapp.reminders.ReminderSchedulerPort
import com.subdebt.nativeapp.security.AppLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

class AppShellViewModel(
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository,
    private val todayProvider: () -> String = { LocalDate.now().toString() },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val reminderReconciler: ReminderReconciler? = null,
    reminderScheduler: ReminderSchedulerPort? = null,
    reminderNotifier: ReminderNotifierPort? = null,
    securityRepository: SecurityRepository? = null,
    private val backupPreferencesStore: BackupPreferencesStore? = null,
    val appLockManager: AppLockManager = AppLockManager(),
    autoInitialize: Boolean = true,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            RootUiState(activity = ActivityUiState(filter = ActivityFilter(monthKey = todayProvider().take(7)))),
        )
    val uiState: StateFlow<RootUiState> = _uiState.asStateFlow()

    val accounts = AccountsController(repository, _uiState, viewModelScope, todayProvider, nowProvider, ::refreshAll, preferencesRepository)
    val money = MoneyController(repository, _uiState, viewModelScope, todayProvider, nowProvider, ::refreshAll, ::onRemindersChanged)
    val people = PeopleController(repository, _uiState, viewModelScope, todayProvider, nowProvider, ::refreshAll, ::onRemindersChanged)
    val plans = PlansController(repository, _uiState, viewModelScope, todayProvider, nowProvider, ::refreshAll, ::onRemindersChanged)
    val reminders =
        RemindersController(
            repository,
            _uiState,
            viewModelScope,
            todayProvider,
            nowProvider,
            reminderReconciler,
            reminderScheduler,
            reminderNotifier,
        )
    val reports = ReportsController(repository, _uiState, viewModelScope, todayProvider, nowProvider, ::refreshAll)
    val security: SecurityController? =
        securityRepository?.let {
            SecurityController(it, appLockManager, viewModelScope, todayProvider, nowProvider, ::afterRestore, backupPreferencesStore)
        }

    private var startupCompleted = false
    private var pendingTapRoute: NotificationTapRoute? = null

    init {
        if (autoInitialize) {
            initialize()
        }
    }

    fun initialize(forceRetry: Boolean = false) {
        if (startupCompleted && !forceRetry) return
        viewModelScope.launch {
            _uiState.update { it.copy(appPhase = AppPhase.LOADING_PREFS, startupErrorMessage = null) }
            val prefs = runCatching { preferencesRepository.preferencesFlow.first() }.getOrNull()
            runCatching { backupPreferencesStore?.snapshot() }.getOrNull()?.let { secPrefs ->
                security?.hydrateBackupAndLockPrefs(secPrefs)
            }
            _uiState.update { it.copy(appPhase = AppPhase.OPENING_DB) }
            repository.loadStartupInfo().fold(
                onSuccess = { info ->
                    startupCompleted = true
                    val skipOnboarding = (prefs?.onboardingDone == true) || info.hasExistingData
                    val nextPhase = if (skipOnboarding) AppPhase.READY else AppPhase.ONBOARDING
                    _uiState.update {
                        it.copy(
                            appPhase = nextPhase,
                            hasExistingData = info.hasExistingData,
                            startupErrorMessage = null,
                            onboarding = it.onboarding.copy(selectedGoal = prefs?.onboardingGoal),
                        )
                    }
                    if (nextPhase == AppPhase.READY) {
                        refreshAll()
                        consumePendingTapRoute()
                        onRemindersChanged()
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(appPhase = AppPhase.RECOVERABLE_ERROR, startupErrorMessage = err.toUserMessage())
                    }
                },
            )
        }
    }

    fun onNotificationTap(route: NotificationTapRoute) {
        pendingTapRoute = route
        if (_uiState.value.appPhase == AppPhase.READY) {
            consumePendingTapRoute()
        }
    }

    private fun consumePendingTapRoute() {
        val route = pendingTapRoute ?: return
        pendingTapRoute = null
        when (route.routeKind) {
            "plan" -> {
                navigateTo(AppDestination.PLANS)
                route.itemId?.let { plans.openPlanDetail(it) }
            }
            "plans" -> navigateTo(AppDestination.PLANS)
            "person" -> {
                navigateTo(AppDestination.PEOPLE)
                route.itemId?.let { people.openPerson(it) }
            }
            "activity" -> navigateTo(AppDestination.ACTIVITY)
            else -> navigateTo(AppDestination.OVERVIEW)
        }
    }

    fun selectOnboardingGoal(goal: OnboardingGoal) {
        _uiState.update { it.copy(onboarding = it.onboarding.copy(selectedGoal = goal)) }
    }

    fun finishOnboarding(
        skip: Boolean,
        startFirstTask: Boolean = false,
    ) {
        val goal = _uiState.value.onboarding.selectedGoal
        val nextDest =
            when {
                skip -> AppDestination.OVERVIEW
                goal == OnboardingGoal.MANAGE_ACCOUNTS -> AppDestination.ACCOUNTS
                goal == OnboardingGoal.KEEP_KHATA -> AppDestination.PEOPLE
                goal == OnboardingGoal.TRACK_SPENDING -> AppDestination.ACTIVITY
                else -> AppDestination.OVERVIEW
            }
        viewModelScope.launch {
            preferencesRepository.setOnboardingDone(true, goal)
            _uiState.update { it.copy(appPhase = AppPhase.READY, activeDestination = nextDest) }
            refreshAll()
            consumePendingTapRoute()
            if (!skip && startFirstTask) {
                when (goal) {
                    OnboardingGoal.MANAGE_ACCOUNTS -> accounts.openNewAccountSheet()
                    OnboardingGoal.KEEP_KHATA -> people.openNewPersonSheet()
                    OnboardingGoal.TRACK_SPENDING -> money.openMoneyEventSheet(MoneyEntryTab.EXPENSE)
                    null -> Unit
                }
            }
        }
    }

    fun showIntroductionAgain() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingDone(false, _uiState.value.onboarding.selectedGoal)
            _uiState.update { it.copy(appPhase = AppPhase.ONBOARDING, showCustomizeSheet = false) }
        }
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update { it.copy(activeDestination = destination, showQuickAddChooser = false, showMoreSheet = false) }
        when (destination) {
            AppDestination.OVERVIEW -> money.refreshOverview()
            AppDestination.ACCOUNTS -> accounts.refreshAccounts()
            AppDestination.PEOPLE -> people.refreshPeople()
            AppDestination.PLANS -> plans.refreshPlans()
            AppDestination.ACTIVITY -> {
                reports.ensureLiveToday()
                money.refreshActivity()
            }
        }
    }

    fun openSpendToday() {
        reports.selectDiaryDate(todayProvider())
        reports.setSpendTab(SpendTab.DAILY)
        navigateTo(AppDestination.ACTIVITY)
    }

    fun openSpendAllTransactions() {
        reports.setSpendTab(SpendTab.ALL)
        navigateTo(AppDestination.ACTIVITY)
    }

    fun setMoreSheetOpen(open: Boolean) {
        _uiState.update { it.copy(showMoreSheet = open) }
    }

    fun onGlobalAddClick() {
        val st = _uiState.value
        when (st.activeDestination) {
            AppDestination.ACTIVITY -> {
                if (st.spendDiary.activeTab != SpendTab.ALL) {
                    val targetDate = st.spendDiary.selectedDate.ifBlank { todayProvider() }
                    money.openMoneyEventSheet(MoneyEntryTab.EXPENSE)
                    money.onMoneyEventFormChanged { it.copy(effectiveDate = targetDate) }
                } else {
                    setQuickAddChooserOpen(true)
                }
            }
            AppDestination.PEOPLE -> if (st.people.people.isEmpty()) people.openNewPersonSheet() else setQuickAddChooserOpen(true)
            AppDestination.ACCOUNTS -> if (st.accounts.accounts.isEmpty()) accounts.openNewAccountSheet() else setQuickAddChooserOpen(true)
            AppDestination.PLANS -> setQuickAddChooserOpen(true)
            AppDestination.OVERVIEW -> setQuickAddChooserOpen(true)
        }
    }

    fun setQuickAddChooserOpen(open: Boolean) {
        _uiState.update { it.copy(showQuickAddChooser = open) }
    }

    private fun afterRestore() {
        if (_uiState.value.appPhase == AppPhase.ONBOARDING) finishOnboarding(skip = true) else refreshAll()
        onRemindersChanged()
    }

    fun refreshAll() {
        money.refreshOverview()
        accounts.refreshAccounts()
        people.refreshPeople()
        plans.refreshPlans()
        money.refreshActivity()
        reports.ensureLiveToday()
        reports.refreshDailyDiary()
        reports.refreshSpendPeriod()
        _uiState.value.selectedPersonId?.let { people.refreshPersonDetail(it) }
    }

    private fun onRemindersChanged() {
        reminders.triggerReconcile(forceReregister = false)
    }

    fun setCustomizeSheetOpen(open: Boolean) {
        _uiState.update { it.copy(showCustomizeSheet = open) }
    }

    fun updateAppearance(mode: AppearanceMode) {
        viewModelScope.launch { preferencesRepository.setAppearanceMode(mode) }
    }

    fun updateAccent(accent: AccentOption) {
        viewModelScope.launch { preferencesRepository.setAccentOption(accent) }
    }

    fun updateDensity(density: RowDensity) {
        viewModelScope.launch { preferencesRepository.setRowDensity(density) }
    }

    fun updateGlassRenderMode(mode: GlassRenderMode) {
        viewModelScope.launch { preferencesRepository.setGlassRenderMode(mode) }
    }

    fun updateReducedEffects(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReducedEffects(enabled) }
    }

    fun updateReduceMotion(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReduceMotion(enabled) }
    }

    fun updatePrivacyMask(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setPrivacyMaskEnabled(enabled) }
    }

    fun toggleHomeSectionHidden(
        sectionKey: String,
        currentHidden: Set<String>,
    ) {
        val next = if (sectionKey in currentHidden) currentHidden - sectionKey else currentHidden + sectionKey
        viewModelScope.launch { preferencesRepository.setHiddenHomeSections(next) }
    }

    fun restoreHomeSections() {
        viewModelScope.launch { preferencesRepository.setHiddenHomeSections(emptySet()) }
    }

    fun setTelegramHomeDismissed(dismissed: Boolean) {
        viewModelScope.launch { preferencesRepository.setTelegramHomeDismissed(dismissed) }
    }

    fun markTelegramOpened() {
        viewModelScope.launch {
            preferencesRepository.setTelegramOpenedOnce(true)
            preferencesRepository.setTelegramHomeDismissed(true)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    companion object {
        const val DEFAULT_CURRENCY = "INR"
    }
}

class LedgerViewModelFactory(
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository,
    private val reminderReconciler: ReminderReconciler? = null,
    private val reminderScheduler: ReminderSchedulerPort? = null,
    private val reminderNotifier: ReminderNotifierPort? = null,
    private val securityRepository: SecurityRepository? = null,
    private val backupPreferencesStore: BackupPreferencesStore? = null,
    private val appLockManager: AppLockManager = AppLockManager(),
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        AppShellViewModel(
            repository = repository,
            preferencesRepository = preferencesRepository,
            reminderReconciler = reminderReconciler,
            reminderScheduler = reminderScheduler,
            reminderNotifier = reminderNotifier,
            securityRepository = securityRepository,
            backupPreferencesStore = backupPreferencesStore,
            appLockManager = appLockManager,
        ) as T
}
