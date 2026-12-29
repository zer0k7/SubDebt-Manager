package com.subdebt.nativeapp.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.state.AppPhase
import com.subdebt.nativeapp.state.AppShellViewModel
import com.subdebt.nativeapp.state.MoneyEntryTab
import com.subdebt.nativeapp.ui.adaptive.AdaptiveAppScaffold
import com.subdebt.nativeapp.ui.adaptive.FoldPosture
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.screens.AboutUpdatesSheet
import com.subdebt.nativeapp.ui.screens.AccountsScreen
import com.subdebt.nativeapp.ui.screens.LockScreen
import com.subdebt.nativeapp.ui.screens.OnboardingScreen
import com.subdebt.nativeapp.ui.screens.OverviewScreen
import com.subdebt.nativeapp.ui.screens.PeopleScreen
import com.subdebt.nativeapp.ui.screens.PersonDetailScreen
import com.subdebt.nativeapp.ui.screens.PlansScreen
import com.subdebt.nativeapp.ui.screens.SpendScreen
import com.subdebt.nativeapp.ui.screens.StartupErrorScreen
import com.subdebt.nativeapp.ui.screens.StartupLoadingScreen
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.updates.UpdateCheckState
import com.subdebt.nativeapp.updates.UpdateSource

@Composable
fun SubDebtAppRoot(
    viewModel: AppShellViewModel,
    preferences: AppPreferences,
    foldPostureOverride: FoldPosture? = null,
    updateState: UpdateCheckState = UpdateCheckState(),
    onCheckUpdatesNow: () -> Unit = {},
    onSelectUpdateSource: (UpdateSource) -> Unit = {},
    onToggleAutoUpdateCheck: (Boolean) -> Unit = {},
    onSkipUpdateCandidate: () -> Unit = {},
    onWhatsNewOpened: () -> Unit = {},
    canUseBiometrics: Boolean = false,
    onRequestBiometrics: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lockState by viewModel.appLockManager.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val palette = SubDebtThemeDefaults.palette
    var showAboutUpdates by remember { mutableStateOf(false) }

    if (lockState.isLocked && viewModel.security != null) {
        LockScreen(
            lockState = lockState,
            canUseBiometrics = canUseBiometrics,
            onUnlockPin = viewModel.security::tryUnlockWithPin,
            onRequestBiometrics = onRequestBiometrics,
        )
        return
    }

    LaunchedEffect(state.bannerMessage) {
        val message = state.bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.dismissBanner()
    }

    when (state.appPhase) {
        AppPhase.STARTING, AppPhase.LOADING_PREFS -> {
            StartupLoadingScreen("Loading preferences…")
            return
        }
        AppPhase.OPENING_DB -> {
            StartupLoadingScreen("Opening local ledger…")
            return
        }
        AppPhase.RECOVERABLE_ERROR -> {
            StartupErrorScreen(
                state.startupErrorMessage ?: "Unable to read the local database.",
            ) { viewModel.initialize(forceRetry = true) }
            return
        }
        AppPhase.ONBOARDING -> {
            OnboardingScreen(
                selectedGoal = state.onboarding.selectedGoal,
                onSelectGoal = viewModel::selectOnboardingGoal,
                onContinue = { viewModel.finishOnboarding(false, true) },
                onSkip = { viewModel.finishOnboarding(true) },
                onRestoreBackup = {
                    viewModel.finishOnboarding(skip = true)
                    viewModel.security?.setBackupSheetOpen(true)
                },
            )
            SecuritySheetsHost(viewModel, preferences)
            return
        }
        AppPhase.READY -> Unit
    }

    val hasDetailOpen =
        (state.activeDestination == AppDestination.PEOPLE && state.selectedPersonId != null) ||
            (state.activeDestination == AppDestination.ACCOUNTS && state.accounts.selectedAccountId != null)

    BackHandler(enabled = hasDetailOpen || state.activeDestination != AppDestination.OVERVIEW) {
        when {
            state.activeDestination == AppDestination.PEOPLE && state.selectedPersonId != null -> viewModel.people.closePerson()
            state.activeDestination == AppDestination.ACCOUNTS && state.accounts.selectedAccountId != null ->
                viewModel.accounts
                    .closeAccountPassbook()
            else -> viewModel.navigateTo(AppDestination.OVERVIEW)
        }
    }

    val hideGlobalAddOnPersonDetail = state.activeDestination == AppDestination.PEOPLE && state.selectedPersonId != null
    val attentionPlans =
        remember(state.plans.snapshot) {
            val p = state.plans.snapshot
            if (p == null) emptyList() else p.overdue + p.dueToday + p.upcoming.take(2)
        }

    Box(modifier = Modifier.fillMaxSize()) {
        AdaptiveAppScaffold(
            activeDestination = state.activeDestination,
            onSelectDestination = viewModel::navigateTo,
            onQuickAdd = viewModel::onGlobalAddClick,
            onOpenMore = { viewModel.setMoreSheetOpen(true) },
            onOpenCustomize = { viewModel.setCustomizeSheetOpen(true) },
            showGlobalAdd = !hideGlobalAddOnPersonDetail,
            isAddSheetOpen = state.showQuickAddChooser,
            foldPostureOverride = foldPostureOverride,
        ) { spec ->
            when (state.activeDestination) {
                AppDestination.OVERVIEW ->
                    OverviewScreen(
                        state = state.overview,
                        todaySpentMinor = state.spendDiary.dailyDiary?.netSpentMinor ?: 0L,
                        todayExpenseCount = state.spendDiary.dailyDiary?.expenseCount ?: 0,
                        attentionPlans = attentionPlans,
                        privacyMasked = preferences.privacyMaskEnabled,
                        hiddenSections = preferences.hiddenHomeSections,
                        onTogglePrivacyMask = { viewModel.updatePrivacyMask(!preferences.privacyMaskEnabled) },
                        onAddAccount = viewModel.accounts::openNewAccountSheet,
                        onOpenSpentToday = viewModel::openSpendToday,
                        onOpenAccounts = { viewModel.navigateTo(AppDestination.ACCOUNTS) },
                        onOpenMonthSpend = {
                            viewModel.reports.setSpendTab(com.subdebt.nativeapp.state.SpendTab.INSIGHTS)
                            viewModel.navigateTo(AppDestination.ACTIVITY)
                        },
                        onOpenAllActivity = viewModel::openSpendAllTransactions,
                        onOpenPeople = { viewModel.navigateTo(AppDestination.PEOPLE) },
                        onOpenPlan = { pid ->
                            viewModel.navigateTo(AppDestination.PLANS)
                            viewModel.plans.openPlanDetail(pid)
                        },
                        onOpenTools = viewModel.reports::openToolsScreen,
                        onOpenReports = { viewModel.reports.openReportsSheet(maskDefault = preferences.privacyMaskEnabled) },
                        onOpenEvent = viewModel.money::openEventDetail,
                        onOpenSettings = { viewModel.setCustomizeSheetOpen(true) },
                        showTelegramCard = !preferences.telegramHomeDismissed && !preferences.telegramOpenedOnce,
                        onTelegramOpened = viewModel::markTelegramOpened,
                        onDismissTelegramCard = { viewModel.setTelegramHomeDismissed(true) },
                        onRestoreBackup = { viewModel.security?.setBackupSheetOpen(true) },
                    )
                AppDestination.ACCOUNTS ->
                    AccountsScreen(
                        state.accounts,
                        viewModel.accounts::openNewAccountSheet,
                        viewModel.accounts::openAccount,
                        viewModel.accounts::closeAccountPassbook,
                        viewModel.accounts::onPassbookSearchChanged,
                        viewModel.accounts::openEditAccountSheet,
                        viewModel.accounts::toggleAccountArchived,
                        { viewModel.money.openMoneyEventSheet(MoneyEntryTab.TRANSFER) },
                        viewModel.money::openEventDetail,
                        { id -> viewModel.accounts.refreshAccountPassbook(id, append = true) },
                    )
                AppDestination.ACTIVITY ->
                    SpendScreen(
                        diaryState = state.spendDiary,
                        activityState = state.activity,
                        onSelectTab = viewModel.reports::setSpendTab,
                        onShiftDay = viewModel.reports::shiftDiaryDay,
                        onSelectDate = { d -> viewModel.reports.selectDiaryDate(d) },
                        onSelectToday = viewModel::openSpendToday,
                        onAddExpense = viewModel::onGlobalAddClick,
                        onOpenEvent = viewModel.money::openEventDetail,
                        onFilterChange = viewModel.money::updateActivityFilter,
                        onResetFilters = viewModel.money::resetActivityFilter,
                        onEditMonthlyBudget = { existing -> viewModel.money.openBudgetSheet(null, existing) },
                        onEditCategoryBudget = { cat, existing -> viewModel.money.openBudgetSheet(cat, existing) },
                        onAddCategoryBudget = { viewModel.money.openBudgetSheet("", null) },
                        onDrillDownCategory = { cat -> viewModel.money.drillDownBudgetCategory(cat) },
                        onLoadMoreAll = { viewModel.money.refreshActivity(append = true) },
                        onExportFiltered = { viewModel.reports.openReportsSheet(maskDefault = preferences.privacyMaskEnabled) },
                    )
                AppDestination.PEOPLE ->
                    PeopleDestinationHost(
                        state,
                        spec.useTwoPane,
                        spec.foldPosture.isBookMode,
                        spec.foldPosture.hingeThicknessDp,
                        viewModel,
                    )
                AppDestination.PLANS ->
                    PlansScreen(
                        state.plans,
                        viewModel.plans::onPlansSearchChanged,
                        viewModel.plans::openNewPlanSheet,
                        viewModel.plans::openPlanDetail,
                        viewModel.reminders::openRemindersSheet,
                    )
            }
        }

        SnackbarHost(
            snackbarHostState,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp, start = 16.dp, end = 16.dp),
        ) { data ->
            Snackbar(data, containerColor = palette.surfaceElevated, contentColor = palette.textPrimary)
        }
    }

    AppSheetsHost(state, preferences, viewModel, { showAboutUpdates = true })
    AboutUpdatesSheet(
        isOpen = showAboutUpdates,
        updateState = updateState,
        showTelegramHomeToggle = preferences.telegramHomeDismissed || preferences.telegramOpenedOnce,
        onCheckNow = onCheckUpdatesNow,
        onSelectSource = onSelectUpdateSource,
        onToggleAutoCheck = onToggleAutoUpdateCheck,
        onSkipCandidate = onSkipUpdateCandidate,
        onShowWhatsNewOpened = onWhatsNewOpened,
        onShowTelegramHomeAgain = { viewModel.setTelegramHomeDismissed(false) },
        onTelegramOpened = viewModel::markTelegramOpened,
        onDismiss = { showAboutUpdates = false },
    )
}

@Composable
private fun PeopleDestinationHost(
    state: com.subdebt.nativeapp.state.RootUiState,
    useTwoPane: Boolean,
    isBookMode: Boolean,
    hingeDp: androidx.compose.ui.unit.Dp,
    viewModel: AppShellViewModel,
) {
    val palette = SubDebtThemeDefaults.palette
    val openDetail: @Composable (String, Boolean) -> Unit = { pid, showBack ->
        PersonDetailScreen(
            state.personDetail,
            showBack,
            viewModel.people::closePerson,
            viewModel.people::toggleOpenBreakdown,
            { name, cur -> viewModel.people.openEntrySheet(pid, name, DomainDirection.GAVE, cur) },
            { name, cur -> viewModel.people.openEntrySheet(pid, name, DomainDirection.GOT, cur) },
            { ob, name ->
                viewModel.people.openEntrySheet(
                    pid,
                    name,
                    if (ob.direction ==
                        DomainDirection.GAVE
                    ) {
                        DomainDirection.GOT
                    } else {
                        DomainDirection.GAVE
                    },
                    ob.currency,
                    ob.id,
                )
            },
            viewModel.people::openEntryDetail,
            { viewModel.people.refreshPersonDetail(pid, append = true) },
        )
    }
    if (useTwoPane) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(0.45f).fillMaxHeight()) {
                PeopleScreen(
                    state.people,
                    viewModel.people::onSearchQueryChanged,
                    viewModel.people::onFilterChanged,
                    viewModel.people::resetSearchAndFilter,
                    viewModel.people::openNewPersonSheet,
                    viewModel.people::openPerson,
                    {
                        viewModel.people.refreshPeople(append = true)
                    },
                    { viewModel.setCustomizeSheetOpen(true) },
                )
            }
            Box(
                modifier =
                    Modifier
                        .width(
                            if (isBookMode) hingeDp.coerceAtLeast(16.dp) else 1.dp,
                        ).fillMaxHeight()
                        .background(palette.divider),
            )
            Box(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                val pid = state.selectedPersonId
                if (pid ==
                    null
                ) {
                    EmptyStateView(
                        "Select a person",
                        "Choose a contact to inspect their khata balance and repayment history.",
                        "Add person",
                        viewModel.people::openNewPersonSheet,
                    )
                } else {
                    openDetail(pid, false)
                }
            }
        }
    } else if (state.selectedPersonId != null) {
        openDetail(state.selectedPersonId, true)
    } else {
        PeopleScreen(
            state.people,
            viewModel.people::onSearchQueryChanged,
            viewModel.people::onFilterChanged,
            viewModel.people::resetSearchAndFilter,
            viewModel.people::openNewPersonSheet,
            viewModel.people::openPerson,
            {
                viewModel.people.refreshPeople(append = true)
            },
            { viewModel.setCustomizeSheetOpen(true) },
        )
    }
}
