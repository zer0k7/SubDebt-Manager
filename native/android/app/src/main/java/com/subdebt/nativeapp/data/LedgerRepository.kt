package com.subdebt.nativeapp.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LedgerRepository(
    private val portFactory: () -> LedgerEnginePort,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val initMutex = Mutex()

    @Volatile
    private var cachedPort: LedgerEnginePort? = null

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private suspend fun port(): LedgerEnginePort =
        initMutex.withLock {
            cachedPort ?: portFactory().also { opened ->
                cachedPort = opened
                _revision.value = opened.currentRevision()
            }
        }

    suspend fun loadStartupInfo(): Result<DomainStartupInfo> =
        withContext(ioDispatcher) {
            runCatching {
                val info = port().startupInfo()
                _revision.value = info.revision
                info
            }
        }

    suspend fun loadOverview(
        currency: String,
        monthKey: String,
        todayDate: String,
    ): Result<DomainOverviewSnapshot> =
        withContext(ioDispatcher) {
            runCatching {
                val snap = port().queryOverview(currency, monthKey, todayDate)
                _revision.value = snap.revision
                snap
            }
        }

    suspend fun loadAccounts(): Result<DomainAccountsSnapshot> =
        withContext(ioDispatcher) {
            runCatching {
                val snap = port().queryAccounts()
                _revision.value = snap.revision
                snap
            }
        }

    suspend fun loadAccountPassbook(
        accountId: String,
        search: String? = null,
        limit: Int = DEFAULT_PAGE_SIZE,
        offset: Int = 0,
    ): Result<DomainAccountPassbook> =
        withContext(ioDispatcher) {
            runCatching {
                val pb = port().queryAccountPassbook(accountId, search, limit, offset)
                _revision.value = pb.revision
                pb
            }
        }

    suspend fun loadActivity(
        filter: ActivityFilter,
        limit: Int = DEFAULT_PAGE_SIZE,
        offset: Int = 0,
    ): Result<DomainActivitySnapshot> =
        withContext(ioDispatcher) {
            runCatching {
                val snap = port().queryActivity(filter, limit, offset)
                _revision.value = snap.revision
                snap
            }
        }

    suspend fun loadPeople(
        search: String?,
        filter: DomainPeopleFilter,
        todayDate: String,
        limit: Int = DEFAULT_PAGE_SIZE,
        offset: Int = 0,
    ): Result<DomainPeopleSnapshot> =
        withContext(ioDispatcher) {
            runCatching {
                val snap = port().queryPeople(search, filter, todayDate, limit, offset)
                _revision.value = snap.revision
                snap
            }
        }

    suspend fun loadPersonDetail(
        personId: String,
        todayDate: String,
        timelineLimit: Int = DEFAULT_PAGE_SIZE,
        timelineOffset: Int = 0,
    ): Result<DomainPersonDetail> =
        withContext(ioDispatcher) {
            runCatching {
                val det = port().queryPersonDetail(personId, todayDate, timelineLimit, timelineOffset)
                _revision.value = det.revision
                det
            }
        }

    suspend fun createPerson(request: CreatePersonRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().createPerson(request).also { _revision.value = it.revision } }
        }

    suspend fun previewEntry(
        personId: String,
        direction: DomainDirection,
        currency: String,
        amountInput: String,
        settlementMode: DomainSettlementMode,
        targetObligationId: String?,
        todayDate: String,
    ): Result<DomainSettlementPreview> =
        withContext(ioDispatcher) {
            runCatching {
                port().previewEntry(personId, direction, currency, amountInput, settlementMode, targetObligationId, todayDate)
            }
        }

    suspend fun recordEntry(request: RecordEntryRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordEntry(request).also { _revision.value = it.revision } }
        }

    suspend fun recordLinkedPersonEntry(request: RecordLinkedPersonEntryRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordLinkedPersonEntry(request).also { _revision.value = it.revision } }
        }

    suspend fun correctObligation(request: CorrectObligationRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().correctObligation(request).also { _revision.value = it.revision } }
        }

    suspend fun reversePayment(request: ReversePaymentRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().reversePayment(request).also { _revision.value = it.revision } }
        }

    suspend fun voidObligation(request: VoidObligationRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().voidObligation(request).also { _revision.value = it.revision } }
        }

    suspend fun createAccount(request: CreateAccountRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().createAccount(request).also { _revision.value = it.revision } }
        }

    suspend fun updateAccount(request: UpdateAccountRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().updateAccount(request).also { _revision.value = it.revision } }
        }

    suspend fun setAccountArchived(request: SetAccountArchivedRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().setAccountArchived(request).also { _revision.value = it.revision } }
        }

    suspend fun recordIncome(request: RecordIncomeRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordIncome(request).also { _revision.value = it.revision } }
        }

    suspend fun recordExpense(request: RecordExpenseRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordExpense(request).also { _revision.value = it.revision } }
        }

    suspend fun recordTransfer(request: RecordTransferRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordTransfer(request).also { _revision.value = it.revision } }
        }

    suspend fun recordAdjustment(request: RecordAdjustmentRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordAdjustment(request).also { _revision.value = it.revision } }
        }

    suspend fun recordSharedBill(request: RecordSharedBillRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordSharedBill(request).also { _revision.value = it.revision } }
        }

    suspend fun recordRefund(request: RecordRefundRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordRefund(request).also { _revision.value = it.revision } }
        }

    suspend fun reverseFinancialEvent(request: ReverseFinancialEventRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().reverseFinancialEvent(request).also { _revision.value = it.revision } }
        }

    suspend fun setBudget(request: SetBudgetRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().setBudget(request).also { _revision.value = it.revision } }
        }

    suspend fun clearBudget(request: ClearBudgetRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().clearBudget(request).also { _revision.value = it.revision } }
        }

    suspend fun previewSplit(
        totalInput: String,
        currency: String,
        shareCount: Int,
    ): Result<DomainEvenSplitPreview> =
        withContext(ioDispatcher) {
            runCatching { port().previewSplit(totalInput, currency, shareCount) }
        }

    suspend fun loadPlans(todayDate: String): Result<DomainPlansSnapshot> =
        withContext(ioDispatcher) {
            runCatching { port().queryPlans(todayDate).also { _revision.value = it.revision } }
        }

    suspend fun loadPlanDetail(
        planId: String,
        todayDate: String,
    ): Result<DomainPlanDetailSnapshot> =
        withContext(ioDispatcher) {
            runCatching { port().queryPlanDetail(planId, todayDate).also { _revision.value = it.revision } }
        }

    suspend fun createPlan(request: CreatePlanRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().createPlan(request).also { _revision.value = it.revision } }
        }

    suspend fun updatePlan(request: UpdatePlanRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().updatePlan(request).also { _revision.value = it.revision } }
        }

    suspend fun setPlanStatus(request: PlanLifecycleRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().setPlanStatus(request).also { _revision.value = it.revision } }
        }

    suspend fun skipPlanOccurrence(request: SkipOccurrenceRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().skipPlanOccurrence(request).also { _revision.value = it.revision } }
        }

    suspend fun recordPlanPayment(request: RecordPlanPaymentRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().recordPlanPayment(request).also { _revision.value = it.revision } }
        }

    suspend fun linkExpenseToOccurrence(request: LinkExpenseToOccurrenceRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().linkExpenseToOccurrence(request).also { _revision.value = it.revision } }
        }

    suspend fun unlinkPlanExpense(request: UnlinkPlanExpenseRequest): Result<DomainCommandResult> =
        withContext(ioDispatcher) {
            runCatching { port().unlinkPlanExpense(request).also { _revision.value = it.revision } }
        }

    suspend fun getReminderPreferences(): Result<DomainReminderPreferences> =
        withContext(ioDispatcher) {
            runCatching { port().getReminderPreferences() }
        }

    suspend fun updateReminderPreferences(request: UpdateReminderPreferencesRequest): Result<DomainReminderPreferences> =
        withContext(ioDispatcher) {
            runCatching { port().updateReminderPreferences(request) }
        }

    suspend fun planReminders(
        nowEpochMs: Long,
        todayDate: String,
        tzOverride: String? = null,
    ): Result<DomainReminderPlanSnapshot> =
        withContext(ioDispatcher) {
            runCatching { port().planReminders(nowEpochMs, todayDate, tzOverride) }
        }

    suspend fun replaceReminderRegistry(
        entries: List<DomainReminderRegistryEntry>,
        updatedAtEpochMs: Long,
    ): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { port().replaceReminderRegistry(entries, updatedAtEpochMs) }
        }

    suspend fun markReminderDelivered(
        logicalKey: String,
        deliveredAtEpochMs: Long,
    ): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { port().markReminderDelivered(logicalKey, deliveredAtEpochMs) }
        }

    suspend fun checkDeliveryEligibility(
        logicalKey: String,
        expectedGeneration: Long,
        nowEpochMs: Long,
        todayDate: String,
        tzOverride: String? = null,
    ): Result<DomainDeliveryEligibility> =
        withContext(ioDispatcher) {
            runCatching { port().checkDeliveryEligibility(logicalKey, expectedGeneration, nowEpochMs, todayDate, tzOverride) }
        }

    suspend fun consumeBudgetAlert(
        currency: String,
        monthKey: String,
        category: String,
        stage: Int,
    ): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { port().consumeBudgetAlert(currency, monthKey, category, stage) }
        }

    suspend fun loadReport(request: DomainReportRequest): Result<DomainReportSnapshot> =
        withContext(ioDispatcher) {
            runCatching { port().queryReport(request).also { _revision.value = it.revision } }
        }

    suspend fun loadDailyDiary(
        currency: String,
        date: String,
        tzId: String,
    ): Result<DomainDailyDiarySnapshot> =
        withContext(ioDispatcher) {
            runCatching { port().queryDailyDiary(currency, date, tzId).also { _revision.value = it.revision } }
        }

    suspend fun loadPersonStatement(
        personId: String,
        currency: String,
        dateFrom: String,
        dateTo: String,
    ): Result<DomainPersonStatement> =
        withContext(ioDispatcher) {
            runCatching { port().queryPersonStatement(personId, currency, dateFrom, dateTo) }
        }

    suspend fun loadAccountStatement(
        accountId: String,
        dateFrom: String,
        dateTo: String,
    ): Result<DomainAccountStatement> =
        withContext(ioDispatcher) {
            runCatching { port().queryAccountStatement(accountId, dateFrom, dateTo) }
        }

    suspend fun addReceiptAttachment(
        eventId: String,
        relativePath: String,
        mimeType: String,
        byteSize: Long,
        displayName: String,
        ts: Long,
    ): Result<DomainReceiptAttachment> =
        withContext(ioDispatcher) {
            runCatching { port().addReceiptAttachment(eventId, relativePath, mimeType, byteSize, displayName, ts) }
        }

    suspend fun listReceiptAttachments(eventId: String): Result<List<DomainReceiptAttachment>> =
        withContext(ioDispatcher) {
            runCatching { port().listReceiptAttachments(eventId) }
        }

    suspend fun deleteReceiptAttachment(attachmentId: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { port().deleteReceiptAttachment(attachmentId) }
        }

    suspend fun upsertManualFxRate(rate: DomainManualFxRate): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { port().upsertManualFxRate(rate) }
        }

    suspend fun listManualFxRates(): Result<List<DomainManualFxRate>> =
        withContext(ioDispatcher) {
            runCatching { port().listManualFxRates() }
        }

    suspend fun exportReportCsv(
        request: DomainReportRequest,
        maskNames: Boolean,
    ): Result<String> =
        withContext(ioDispatcher) {
            runCatching { port().exportReportCsv(request, maskNames) }
        }

    suspend fun importCsvBatch(request: DomainCsvImportRequest): Result<DomainCsvImportResult> =
        withContext(ioDispatcher) {
            runCatching { port().importCsvBatch(request) }
        }

    suspend fun calculateEmi(
        principalMinor: Long,
        annualRateBps: Int,
        months: Int,
    ): Result<DomainEmiResult> =
        withContext(ioDispatcher) {
            runCatching { port().calculateEmi(principalMinor, annualRateBps, months) }
        }

    suspend fun calculatePayoff(
        principalMinor: Long,
        annualRateBps: Int,
        monthlyPaymentMinor: Long,
    ): Result<DomainPayoffResult> =
        withContext(ioDispatcher) {
            runCatching { port().calculatePayoff(principalMinor, annualRateBps, monthlyPaymentMinor) }
        }

    suspend fun convertManualFx(
        amountMinor: Long,
        rateScaled: Long,
    ): Result<Long> =
        withContext(ioDispatcher) {
            runCatching { port().convertManualFx(amountMinor, rateScaled) }
        }

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
    }
}
