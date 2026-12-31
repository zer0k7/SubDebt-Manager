package com.subdebt.nativeapp

import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.ClearBudgetRequest
import com.subdebt.nativeapp.data.CorrectObligationRequest
import com.subdebt.nativeapp.data.CreateAccountRequest
import com.subdebt.nativeapp.data.CreatePersonRequest
import com.subdebt.nativeapp.data.CreatePlanRequest
import com.subdebt.nativeapp.data.DomainAccountPassbook
import com.subdebt.nativeapp.data.DomainAccountStatement
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.DomainAccountsSnapshot
import com.subdebt.nativeapp.data.DomainActivitySnapshot
import com.subdebt.nativeapp.data.DomainBackupBundle
import com.subdebt.nativeapp.data.DomainBackupSnapshot
import com.subdebt.nativeapp.data.DomainBudgetStatus
import com.subdebt.nativeapp.data.DomainCloudSyncState
import com.subdebt.nativeapp.data.DomainCommandResult
import com.subdebt.nativeapp.data.DomainCsvImportRequest
import com.subdebt.nativeapp.data.DomainCsvImportResult
import com.subdebt.nativeapp.data.DomainDailyDiarySnapshot
import com.subdebt.nativeapp.data.DomainDeliveryEligibility
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainEmiResult
import com.subdebt.nativeapp.data.DomainEvenSplitPreview
import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainLegacyImportPreview
import com.subdebt.nativeapp.data.DomainLegacyImportResult
import com.subdebt.nativeapp.data.DomainManualFxRate
import com.subdebt.nativeapp.data.DomainOverviewSnapshot
import com.subdebt.nativeapp.data.DomainPayoffResult
import com.subdebt.nativeapp.data.DomainPeopleFilter
import com.subdebt.nativeapp.data.DomainPeopleSnapshot
import com.subdebt.nativeapp.data.DomainPerson
import com.subdebt.nativeapp.data.DomainPersonDetail
import com.subdebt.nativeapp.data.DomainPersonStatement
import com.subdebt.nativeapp.data.DomainPlanDetailSnapshot
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.data.DomainPlansSnapshot
import com.subdebt.nativeapp.data.DomainReceiptAttachment
import com.subdebt.nativeapp.data.DomainReminderPlanSnapshot
import com.subdebt.nativeapp.data.DomainReminderPreferences
import com.subdebt.nativeapp.data.DomainReminderRegistryEntry
import com.subdebt.nativeapp.data.DomainReportPreset
import com.subdebt.nativeapp.data.DomainReportRequest
import com.subdebt.nativeapp.data.DomainReportSnapshot
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.data.DomainSettlementPreview
import com.subdebt.nativeapp.data.DomainStartupInfo
import com.subdebt.nativeapp.data.DomainUpsertWalletItemRequest
import com.subdebt.nativeapp.data.DomainWalletItem
import com.subdebt.nativeapp.data.DomainWalletMedia
import com.subdebt.nativeapp.data.LedgerEnginePort
import com.subdebt.nativeapp.data.LedgerFailure
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.LinkExpenseToOccurrenceRequest
import com.subdebt.nativeapp.data.OnboardingGoal
import com.subdebt.nativeapp.data.PlanLifecycleRequest
import com.subdebt.nativeapp.data.PreferencesRepository
import com.subdebt.nativeapp.data.RecordAdjustmentRequest
import com.subdebt.nativeapp.data.RecordEntryRequest
import com.subdebt.nativeapp.data.RecordExpenseRequest
import com.subdebt.nativeapp.data.RecordIncomeRequest
import com.subdebt.nativeapp.data.RecordLinkedPersonEntryRequest
import com.subdebt.nativeapp.data.RecordPlanPaymentRequest
import com.subdebt.nativeapp.data.RecordRefundRequest
import com.subdebt.nativeapp.data.RecordSharedBillRequest
import com.subdebt.nativeapp.data.RecordTransferRequest
import com.subdebt.nativeapp.data.ReverseFinancialEventRequest
import com.subdebt.nativeapp.data.ReversePaymentRequest
import com.subdebt.nativeapp.data.RowDensity
import com.subdebt.nativeapp.data.SetAccountArchivedRequest
import com.subdebt.nativeapp.data.SetBudgetRequest
import com.subdebt.nativeapp.data.SkipOccurrenceRequest
import com.subdebt.nativeapp.data.UnlinkPlanExpenseRequest
import com.subdebt.nativeapp.data.UpdateAccountRequest
import com.subdebt.nativeapp.data.UpdatePlanRequest
import com.subdebt.nativeapp.data.UpdateReminderPreferencesRequest
import com.subdebt.nativeapp.data.VoidObligationRequest
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.state.AppPhase
import com.subdebt.nativeapp.state.AppShellViewModel
import com.subdebt.nativeapp.state.EntryAccountSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun freshInstallShowsOnboardingAndSkipReachesOverview() =
        runTest {
            val prefs = FakePreferencesRepo(AppPreferences(onboardingDone = false))
            val repo = LedgerRepository({ FakeLedgerPort(hasExistingData = false) }, testDispatcher)
            val vm = AppShellViewModel(repo, prefs, { "2026-12-28" }, { 100L })
            advanceUntilIdle()

            assertEquals(AppPhase.ONBOARDING, vm.uiState.value.appPhase)
            vm.finishOnboarding(skip = true)
            advanceUntilIdle()

            assertEquals(AppPhase.READY, vm.uiState.value.appPhase)
            assertEquals(AppDestination.OVERVIEW, vm.uiState.value.activeDestination)
            assertTrue(prefs.current.onboardingDone)
        }

    @Test
    fun existingV1UserSkipsOnboardingAutomatically() =
        runTest {
            val prefs = FakePreferencesRepo(AppPreferences(onboardingDone = false))
            val repo = LedgerRepository({ FakeLedgerPort(hasExistingData = true) }, testDispatcher)
            val vm = AppShellViewModel(repo, prefs, { "2026-12-28" }, { 100L })
            advanceUntilIdle()

            assertEquals(AppPhase.READY, vm.uiState.value.appPhase)
            assertTrue(vm.uiState.value.hasExistingData)
        }

    @Test
    fun startupErrorOffersRetryWithoutResetingData() =
        runTest {
            val fake = FakeLedgerPort(failStartup = true)
            val repo = LedgerRepository({ fake }, testDispatcher)
            val vm = AppShellViewModel(repo, FakePreferencesRepo(), { "2026-12-28" }, { 100L })
            advanceUntilIdle()

            assertEquals(AppPhase.RECOVERABLE_ERROR, vm.uiState.value.appPhase)
            fake.failStartup = false
            vm.initialize(forceRetry = true)
            advanceUntilIdle()

            assertEquals(AppPhase.ONBOARDING, vm.uiState.value.appPhase)
        }

    @Test
    fun warmResumeInitializeDoesNotResetActiveDestination() =
        runTest {
            val prefs = FakePreferencesRepo(AppPreferences(onboardingDone = true))
            val repo = LedgerRepository({ FakeLedgerPort() }, testDispatcher)
            val vm = AppShellViewModel(repo, prefs, { "2026-12-28" }, { 100L })
            advanceUntilIdle()

            vm.navigateTo(AppDestination.PEOPLE)
            advanceUntilIdle()
            vm.initialize()
            advanceUntilIdle()

            assertEquals(AppPhase.READY, vm.uiState.value.appPhase)
            assertEquals(AppDestination.PEOPLE, vm.uiState.value.activeDestination)
        }

    @Test
    fun failedWritePreservesFormInputAndOperationId() =
        runTest {
            val fakePort = FakeLedgerPort(failRecord = true)
            val repo = LedgerRepository({ fakePort }, testDispatcher)
            val vm = AppShellViewModel(repo, FakePreferencesRepo(AppPreferences(onboardingDone = true)), { "2026-12-28" }, { 100L })
            advanceUntilIdle()

            vm.people.openEntrySheet("p1", "Person A", DomainDirection.GAVE, "INR")
            vm.people.onEntryChanged({ it.copy(amountInput = "500", note = "Lunch") }, refreshPreview = true)
            val opBefore = vm.uiState.value.entryForm.operationId
            vm.people.submitEntry()
            advanceUntilIdle()

            val form = vm.uiState.value.entryForm
            assertTrue(form.isOpen)
            assertFalse(form.isSubmitting)
            assertEquals("500", form.amountInput)
            assertEquals("Lunch", form.note)
            assertEquals(opBefore, form.operationId)
        }

    @Test
    fun resetSearchClearsQueryAndFilter() =
        runTest {
            val fakePort = FakeLedgerPort()
            val repo = LedgerRepository({ fakePort }, testDispatcher)
            val vm = AppShellViewModel(repo, FakePreferencesRepo(AppPreferences(onboardingDone = true)), { "2026-12-28" }, { 100L })
            advanceUntilIdle()

            vm.people.onSearchQueryChanged("missing")
            vm.people.onFilterChanged(DomainPeopleFilter.TO_PAY)
            advanceUntilIdle()

            vm.people.resetSearchAndFilter()
            advanceUntilIdle()

            assertEquals("", vm.uiState.value.people.searchQuery)
            assertEquals(DomainPeopleFilter.ALL, vm.uiState.value.people.filter)
        }

    @Test
    fun inlineCreationRetainsDraftAndIgnoresRepeatedSaves() =
        runTest {
            val fake = FakeLedgerPort()
            val accounts = mutableListOf<DomainAccountSummary>()
            val expenses = mutableListOf<RecordExpenseRequest>()
            val port =
                object : LedgerEnginePort by fake {
                    override fun createAccount(request: CreateAccountRequest): DomainCommandResult {
                        val result = fake.createAccount(request)
                        accounts +=
                            DomainAccountSummary(
                                result.createdEntityId!!,
                                request.name,
                                request.accountType,
                                request.currency,
                                request.maskedIdentifier,
                                1_000_000L,
                                1_000_000L,
                                0L,
                                0L,
                                false,
                                false,
                                1L,
                                1L,
                            )
                        return result
                    }

                    override fun queryAccounts() = DomainAccountsSnapshot(fake.currentRevision(), accounts.toList(), emptyList())

                    override fun recordExpense(request: RecordExpenseRequest): DomainCommandResult {
                        expenses += request
                        return fake.recordExpense(request)
                    }

                    override fun queryDailyDiary(
                        currency: String,
                        date: String,
                        tzId: String,
                    ): DomainDailyDiarySnapshot {
                        val diary = fake.queryDailyDiary(currency, date, tzId)
                        return if (date == "2026-12-28" &&
                            expenses.isNotEmpty()
                        ) {
                            diary.copy(netSpentMinor = 25_000L, expenseCount = 1)
                        } else {
                            diary
                        }
                    }
                }
            val repo = LedgerRepository({ port }, testDispatcher)
            val prefs = FakePreferencesRepo(AppPreferences(onboardingDone = true))
            val vm = AppShellViewModel(repo, prefs, { "2026-12-28" }, { 100L })
            advanceUntilIdle()
            vm.money.openMoneyEventSheet()
            vm.money.onMoneyEventFormChanged { it.copy(amountInput = "250", note = "Lunch") }
            val draft = vm.uiState.value.moneyEventForm
            vm.accounts.createForEntry(EntryAccountSlot.SOURCE)
            vm.accounts.dismissAccountForm()
            assertEquals(draft, vm.uiState.value.moneyEventForm)
            assertTrue(accounts.isEmpty())

            vm.accounts.createForEntry(EntryAccountSlot.SOURCE)
            vm.accounts.chooseBrand("bank_sbi")
            vm.accounts.onAccountFormChanged(name = "Household", openingBalance = "10000")
            repeat(2) { vm.accounts.submitAccountForm() }
            advanceUntilIdle()
            val id = accounts.single().id
            assertEquals("bank_sbi", prefs.current.accountBrands[id])
            assertEquals(id, vm.uiState.value.moneyEventForm.accountId)
            repeat(2) { vm.money.submitMoneyEvent() }
            advanceUntilIdle()
            assertEquals(id, expenses.single().accountId)
            assertEquals("250", expenses.single().amountInput)
            assertEquals("Lunch", expenses.single().note)
            vm.money.openMoneyEventSheet()
            vm.money.dismissMoneyEventSheet()
            vm.money.submitMoneyEvent()
            vm.reports.selectDiaryDate("2026-12-27")
            advanceUntilIdle()
            vm.money.refreshOverview()
            advanceUntilIdle()
            assertEquals(1, expenses.size)
            assertEquals(
                0L,
                vm.uiState.value.spendDiary.dailyDiary
                    ?.netSpentMinor,
            )
            assertEquals(25_000L, vm.uiState.value.overview.todaySpentMinor)
        }

    private class FakePreferencesRepo(
        initial: AppPreferences = AppPreferences(),
    ) : PreferencesRepository {
        private val flow = MutableStateFlow(initial)
        val current: AppPreferences get() = flow.value
        override val preferencesFlow: Flow<AppPreferences> = flow

        override suspend fun setAccountBrand(
            accountId: String,
            brandId: String?,
        ) {
            val brands = current.accountBrands
            flow.value = current.copy(accountBrands = if (brandId == null) brands - accountId else brands + (accountId to brandId))
        }

        override suspend fun setAppearanceMode(mode: AppearanceMode) {
            flow.value = flow.value.copy(appearanceMode = mode)
        }

        override suspend fun setAccentOption(accent: AccentOption) {
            flow.value = flow.value.copy(accentOption = accent)
        }

        override suspend fun setRowDensity(density: RowDensity) {
            flow.value = flow.value.copy(rowDensity = density)
        }

        override suspend fun setReducedEffects(enabled: Boolean) {
            flow.value = flow.value.copy(reducedEffects = enabled)
        }

        override suspend fun setReduceMotion(enabled: Boolean) {
            flow.value = flow.value.copy(reduceMotion = enabled)
        }

        override suspend fun setPrivacyMaskEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(privacyMaskEnabled = enabled)
        }

        override suspend fun setHiddenHomeSections(hidden: Set<String>) {
            flow.value = flow.value.copy(hiddenHomeSections = hidden)
        }

        override suspend fun setOnboardingDone(
            done: Boolean,
            goal: OnboardingGoal?,
        ) {
            flow.value = flow.value.copy(onboardingDone = done, onboardingGoal = goal)
        }
    }

    internal class FakeLedgerPort(
        private val hasExistingData: Boolean = false,
        var failStartup: Boolean = false,
        private val failRecord: Boolean = false,
    ) : LedgerEnginePort {
        private var rev = 0L
        private var prefs = DomainReminderPreferences()
        private val unconfiguredBudget = DomainBudgetStatus("INR", "2026-12", "Monthly", true, false, 0L, 0L, 0L, 0L, 0)
        private val samplePlan =
            DomainPlanRecord(
                "pl1",
                "Fiber",
                DomainPlanKind.BILL,
                DomainPlanScheduleKind.MONTHLY,
                null,
                10,
                "INR",
                69900L,
                69900L,
                false,
                "self",
                true,
                false,
                null,
                null,
                "2027-01-10",
                null,
                "Bills",
                null,
                DomainPlanStatus.ACTIVE,
                DomainItemReminderMode.DEFAULT,
                listOf(1),
                69900L,
                "occ1",
                false,
                false,
            )

        override fun startupInfo(): DomainStartupInfo {
            if (failStartup) throw LedgerFailure.Storage("Simulated migration failure")
            return DomainStartupInfo(3L, rev, hasExistingData, if (hasExistingData) 1 else 0, 0, 0)
        }

        override fun currentRevision(): Long = rev

        override fun createPerson(request: CreatePersonRequest): DomainCommandResult = ok(request.operationId, "p1")

        override fun previewEntry(
            personId: String,
            direction: DomainDirection,
            currency: String,
            amountInput: String,
            settlementMode: DomainSettlementMode,
            targetObligationId: String?,
            todayDate: String,
        ): DomainSettlementPreview =
            DomainSettlementPreview(personId, direction, currency, 50000L, 0L, 50000L, 0L, 50000L, 0, emptyList(), "Preview")

        override fun recordEntry(request: RecordEntryRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun recordLinkedPersonEntry(request: RecordLinkedPersonEntryRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun correctObligation(request: CorrectObligationRequest): DomainCommandResult =
            ok(request.operationId, request.obligationId)

        override fun reversePayment(request: ReversePaymentRequest): DomainCommandResult = ok(request.operationId, request.paymentId)

        override fun voidObligation(request: VoidObligationRequest): DomainCommandResult = ok(request.operationId, request.obligationId)

        override fun queryPeople(
            search: String?,
            filter: DomainPeopleFilter,
            todayDate: String,
            limit: Int,
            offset: Int,
        ): DomainPeopleSnapshot = DomainPeopleSnapshot(rev, emptyList(), emptyList(), 0, false)

        override fun queryPersonDetail(
            personId: String,
            todayDate: String,
            timelineLimit: Int,
            timelineOffset: Int,
        ): DomainPersonDetail =
            DomainPersonDetail(
                rev,
                DomainPerson(personId, "Person A", null, 1L, 1L),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                0,
                false,
            )

        override fun createAccount(request: CreateAccountRequest): DomainCommandResult = ok(request.operationId, "a1")

        override fun updateAccount(request: UpdateAccountRequest): DomainCommandResult = ok(request.operationId, request.accountId)

        override fun setAccountArchived(request: SetAccountArchivedRequest): DomainCommandResult =
            ok(request.operationId, request.accountId)

        override fun recordIncome(request: RecordIncomeRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun recordExpense(request: RecordExpenseRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun recordTransfer(request: RecordTransferRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun recordAdjustment(request: RecordAdjustmentRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun recordSharedBill(request: RecordSharedBillRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun recordRefund(request: RecordRefundRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun reverseFinancialEvent(request: ReverseFinancialEventRequest): DomainCommandResult =
            ok(request.operationId, request.eventId)

        override fun setBudget(request: SetBudgetRequest): DomainCommandResult = ok(request.operationId, "b1")

        override fun clearBudget(request: ClearBudgetRequest): DomainCommandResult = ok(request.operationId, null)

        override fun queryAccounts(): DomainAccountsSnapshot = DomainAccountsSnapshot(rev, emptyList(), emptyList())

        override fun queryAccountPassbook(
            accountId: String,
            search: String?,
            limit: Int,
            offset: Int,
        ): DomainAccountPassbook =
            DomainAccountPassbook(
                rev,
                DomainAccountSummary(accountId, "Bank", DomainAccountType.BANK, "INR", null, 0L, 0L, 0L, 0L, false, false, 1L, 1L),
                emptyList(),
                0,
                false,
            )

        override fun queryActivity(
            filter: ActivityFilter,
            limit: Int,
            offset: Int,
        ): DomainActivitySnapshot =
            DomainActivitySnapshot(rev, "2026-12", "INR", 0L, 0L, false, unconfiguredBudget, emptyList(), emptyList(), 0, false)

        override fun queryOverview(
            currency: String,
            monthKey: String,
            todayDate: String,
        ): DomainOverviewSnapshot =
            DomainOverviewSnapshot(rev, monthKey, currency, 0L, 0, 0L, 0L, false, unconfiguredBudget, emptyList(), emptyList(), emptyList())

        override fun createPlan(request: CreatePlanRequest): DomainCommandResult = ok(request.operationId, "pl1")

        override fun updatePlan(request: UpdatePlanRequest): DomainCommandResult = ok(request.operationId, request.planId)

        override fun setPlanStatus(request: PlanLifecycleRequest): DomainCommandResult = ok(request.operationId, request.planId)

        override fun skipPlanOccurrence(request: SkipOccurrenceRequest): DomainCommandResult = ok(request.operationId, request.occurrenceId)

        override fun recordPlanPayment(request: RecordPlanPaymentRequest): DomainCommandResult = maybeFail(request.operationId)

        override fun linkExpenseToOccurrence(request: LinkExpenseToOccurrenceRequest): DomainCommandResult =
            ok(request.operationId, request.eventId)

        override fun unlinkPlanExpense(request: UnlinkPlanExpenseRequest): DomainCommandResult =
            ok(request.operationId, request.occurrenceId)

        override fun queryPlans(todayDate: String): DomainPlansSnapshot =
            DomainPlansSnapshot(rev, emptyList(), emptyList(), emptyList(), listOf(samplePlan), emptyList())

        override fun queryPlanDetail(
            planId: String,
            todayDate: String,
        ): DomainPlanDetailSnapshot = DomainPlanDetailSnapshot(rev, samplePlan, emptyList(), emptyList())

        override fun getReminderPreferences(): DomainReminderPreferences = prefs

        override fun updateReminderPreferences(request: UpdateReminderPreferencesRequest): DomainReminderPreferences {
            prefs =
                DomainReminderPreferences(
                    request.masterEnabled,
                    request.billsRechargesEnabled,
                    request.subscriptionsTrialsEnabled,
                    request.debtsIOweEnabled,
                    request.creditsOwedToMeEnabled,
                    request.monthlyBudgetEnabled,
                    request.categoryBudgetEnabled,
                    request.preferredHour,
                    request.preferredMinute,
                    request.timezoneId,
                    prefs.generation + 1,
                    request.updatedAtEpochMs,
                )
            return prefs
        }

        override fun planReminders(
            nowEpochMs: Long,
            todayDate: String,
            tzOverride: String?,
        ): DomainReminderPlanSnapshot =
            DomainReminderPlanSnapshot(rev, prefs.generation, prefs, emptyList(), emptyList(), emptyList(), emptyList())

        override fun replaceReminderRegistry(
            entries: List<DomainReminderRegistryEntry>,
            updatedAtEpochMs: Long,
        ) = Unit

        override fun markReminderDelivered(
            logicalKey: String,
            deliveredAtEpochMs: Long,
        ) = Unit

        override fun checkDeliveryEligibility(
            logicalKey: String,
            expectedGeneration: Long,
            nowEpochMs: Long,
            todayDate: String,
            tzOverride: String?,
        ): DomainDeliveryEligibility = DomainDeliveryEligibility(false, "fake", prefs.generation, null, 0)

        override fun consumeBudgetAlert(
            currency: String,
            monthKey: String,
            category: String,
            stage: Int,
        ) = Unit

        override fun queryReport(request: DomainReportRequest): DomainReportSnapshot =
            DomainReportSnapshot(
                rev,
                request.currency,
                request.dateFrom,
                request.dateTo,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                false,
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
            )

        override fun queryDailyDiary(
            currency: String,
            date: String,
            tzId: String,
        ): DomainDailyDiarySnapshot = DomainDailyDiarySnapshot(rev, date, currency, 0L, 0L, 0L, 0, false, emptyList(), emptyList())

        override fun queryPersonStatement(
            personId: String,
            currency: String,
            dateFrom: String,
            dateTo: String,
        ): DomainPersonStatement =
            DomainPersonStatement(rev, personId, "Person", currency, dateFrom, dateTo, 0L, 0L, 0L, 0L, emptyList(), emptyList())

        override fun queryAccountStatement(
            accountId: String,
            dateFrom: String,
            dateTo: String,
        ): DomainAccountStatement =
            DomainAccountStatement(
                rev,
                DomainAccountSummary(accountId, "Bank", DomainAccountType.BANK, "INR", null, 0L, 0L, 0L, 0L, false, false, 1L, 1L),
                dateFrom,
                dateTo,
                0L,
                0L,
                0L,
                0L,
                0L,
                0L,
                emptyList(),
            )

        override fun addReceiptAttachment(
            eventId: String,
            relativePath: String,
            mimeType: String,
            byteSize: Long,
            displayName: String,
            createdAtEpochMs: Long,
        ): DomainReceiptAttachment = DomainReceiptAttachment("r1", eventId, relativePath, mimeType, byteSize, displayName, createdAtEpochMs)

        override fun listReceiptAttachments(eventId: String): List<DomainReceiptAttachment> = emptyList()

        override fun deleteReceiptAttachment(attachmentId: String) = Unit

        override fun upsertManualFxRate(rate: DomainManualFxRate) = Unit

        override fun listManualFxRates(): List<DomainManualFxRate> = emptyList()

        override fun saveReportPreset(
            name: String,
            configJson: String,
            ts: Long,
        ): DomainReportPreset = DomainReportPreset("p1", name, configJson, ts)

        override fun listReportPresets(): List<DomainReportPreset> = emptyList()

        override fun exportReportCsv(
            request: DomainReportRequest,
            maskNames: Boolean,
        ): String = "Date,Type\n"

        override fun importCsvBatch(request: DomainCsvImportRequest): DomainCsvImportResult =
            DomainCsvImportResult(request.batchId, request.rows.size, 0, 0, emptyList(), 0L)

        override fun calculateEmi(
            principalMinor: Long,
            annualRateBps: Int,
            months: Int,
        ): DomainEmiResult = DomainEmiResult(principalMinor / months, principalMinor, 0L, principalMinor / months, months)

        override fun calculatePayoff(
            principalMinor: Long,
            annualRateBps: Int,
            monthlyPaymentMinor: Long,
        ): DomainPayoffResult = DomainPayoffResult(1, principalMinor, 0L, principalMinor)

        override fun convertManualFx(
            amountMinor: Long,
            rateScaled: Long,
        ): Long = amountMinor

        override fun upsertWalletItem(request: DomainUpsertWalletItemRequest): DomainWalletItem =
            DomainWalletItem(
                request.id ?: "w1",
                request.category,
                request.nickname,
                request.issuer,
                request.maskedLast4,
                request.ciphertextB64,
                request.ivB64,
                request.keyAlias,
                request.aadVersion,
                false,
                request.needsLegacyReview,
                request.timestampEpochMs,
                request.timestampEpochMs,
            )

        override fun listWalletItems(
            search: String?,
            category: String?,
            includeArchived: Boolean,
        ): List<DomainWalletItem> = emptyList()

        override fun setWalletItemArchived(
            id: String,
            archived: Boolean,
            ts: Long,
        ) = Unit

        override fun deleteWalletItem(id: String) = Unit

        override fun addWalletMedia(record: DomainWalletMedia) = Unit

        override fun listWalletMedia(walletItemId: String): List<DomainWalletMedia> = emptyList()

        override fun buildBackupBundle(
            includesWallet: Boolean,
            todayDate: String,
        ): DomainBackupBundle = DomainBackupBundle("{}", "0".repeat(64), 7L, rev, 0)

        override fun recordBackupSnapshot(record: DomainBackupSnapshot) = Unit

        override fun listBackupSnapshots(): List<DomainBackupSnapshot> = emptyList()

        override fun upsertCloudSyncState(record: DomainCloudSyncState) = Unit

        override fun listCloudSyncStates(): List<DomainCloudSyncState> = emptyList()

        override fun previewLegacyExpoBackup(rawJson: String): DomainLegacyImportPreview =
            DomainLegacyImportPreview("2.24.0", 7L, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, emptyList(), false)

        override fun importLegacyExpoMerge(
            rawJson: String,
            ts: Long,
        ): DomainLegacyImportResult = DomainLegacyImportResult(0, 0, 0, 0, emptyList())

        override fun previewNativeBackupBundle(rawJson: String): com.subdebt.nativeapp.data.DomainNativeBackupPreview =
            com.subdebt.nativeapp.data.DomainNativeBackupPreview(
                "subdebt_native_backup_v2",
                7L,
                rev,
                false,
                true,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                emptyList(),
            )

        override fun restoreNativeBackupBundle(
            rawJson: String,
            mode: String,
            ts: Long,
        ): com.subdebt.nativeapp.data.DomainNativeRestoreResult =
            com.subdebt.nativeapp.data
                .DomainNativeRestoreResult(mode, 0, 0, 0, rev, emptyList())

        override fun recordAutoBackupRun(record: com.subdebt.nativeapp.data.DomainAutoBackupRun) = Unit

        override fun listAutoBackupRuns(destinationKind: String): List<com.subdebt.nativeapp.data.DomainAutoBackupRun> = emptyList()

        override fun listAutoBackupRunsForDestination(destinationId: String): List<com.subdebt.nativeapp.data.DomainAutoBackupRun> =
            emptyList()

        override fun markInterruptedAutoBackupRuns(olderThanEpochMs: Long): Int = 0

        override fun markAutoBackupPruned(id: String) = Unit

        override fun formatMinor(
            amountMinor: Long,
            currency: String,
        ): String = "$currency $amountMinor"

        override fun parsePositiveMinor(
            amountInput: String,
            currency: String,
        ): Long = 100L

        override fun previewSplit(
            totalAmountInput: String,
            currency: String,
            shareCount: Int,
        ): DomainEvenSplitPreview = DomainEvenSplitPreview(currency, 10000L, shareCount, listOf(3334L, 3333L, 3333L), true, "Split")

        private fun ok(
            opId: String,
            entityId: String?,
        ): DomainCommandResult {
            rev += 1
            return DomainCommandResult(rev, opId, false, entityId, null, 0L, 0L)
        }

        private fun maybeFail(opId: String): DomainCommandResult {
            if (failRecord) throw LedgerFailure.Storage("Simulated storage error")
            return ok(opId, "e1")
        }
    }
}
