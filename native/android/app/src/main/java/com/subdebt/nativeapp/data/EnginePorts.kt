package com.subdebt.nativeapp.data

interface PeopleEnginePort {
    fun createPerson(request: CreatePersonRequest): DomainCommandResult

    fun previewEntry(
        personId: String,
        direction: DomainDirection,
        currency: String,
        amountInput: String,
        settlementMode: DomainSettlementMode,
        targetObligationId: String?,
        todayDate: String,
    ): DomainSettlementPreview

    fun recordEntry(request: RecordEntryRequest): DomainCommandResult

    fun recordLinkedPersonEntry(request: RecordLinkedPersonEntryRequest): DomainCommandResult

    fun correctObligation(request: CorrectObligationRequest): DomainCommandResult

    fun reversePayment(request: ReversePaymentRequest): DomainCommandResult

    fun voidObligation(request: VoidObligationRequest): DomainCommandResult

    fun queryPeople(
        search: String?,
        filter: DomainPeopleFilter,
        todayDate: String,
        limit: Int,
        offset: Int,
    ): DomainPeopleSnapshot

    fun queryPersonDetail(
        personId: String,
        todayDate: String,
        timelineLimit: Int,
        timelineOffset: Int,
    ): DomainPersonDetail
}

interface MoneyEnginePort {
    fun createAccount(request: CreateAccountRequest): DomainCommandResult

    fun updateAccount(request: UpdateAccountRequest): DomainCommandResult

    fun setAccountArchived(request: SetAccountArchivedRequest): DomainCommandResult

    fun recordIncome(request: RecordIncomeRequest): DomainCommandResult

    fun recordExpense(request: RecordExpenseRequest): DomainCommandResult

    fun recordTransfer(request: RecordTransferRequest): DomainCommandResult

    fun recordAdjustment(request: RecordAdjustmentRequest): DomainCommandResult

    fun recordSharedBill(request: RecordSharedBillRequest): DomainCommandResult

    fun recordRefund(request: RecordRefundRequest): DomainCommandResult

    fun reverseFinancialEvent(request: ReverseFinancialEventRequest): DomainCommandResult

    fun setBudget(request: SetBudgetRequest): DomainCommandResult

    fun clearBudget(request: ClearBudgetRequest): DomainCommandResult

    fun queryAccounts(): DomainAccountsSnapshot

    fun queryAccountPassbook(
        accountId: String,
        search: String?,
        limit: Int,
        offset: Int,
    ): DomainAccountPassbook

    fun queryActivity(
        filter: ActivityFilter,
        limit: Int,
        offset: Int,
    ): DomainActivitySnapshot

    fun queryOverview(
        currency: String,
        monthKey: String,
        todayDate: String,
    ): DomainOverviewSnapshot

    fun previewSplit(
        totalAmountInput: String,
        currency: String,
        shareCount: Int,
    ): DomainEvenSplitPreview
}

interface PlansEnginePort {
    fun createPlan(request: CreatePlanRequest): DomainCommandResult

    fun updatePlan(request: UpdatePlanRequest): DomainCommandResult

    fun setPlanStatus(request: PlanLifecycleRequest): DomainCommandResult

    fun skipPlanOccurrence(request: SkipOccurrenceRequest): DomainCommandResult

    fun recordPlanPayment(request: RecordPlanPaymentRequest): DomainCommandResult

    fun linkExpenseToOccurrence(request: LinkExpenseToOccurrenceRequest): DomainCommandResult

    fun unlinkPlanExpense(request: UnlinkPlanExpenseRequest): DomainCommandResult

    fun queryPlans(todayDate: String): DomainPlansSnapshot

    fun queryPlanDetail(
        planId: String,
        todayDate: String,
    ): DomainPlanDetailSnapshot
}

interface RemindersEnginePort {
    fun getReminderPreferences(): DomainReminderPreferences

    fun updateReminderPreferences(request: UpdateReminderPreferencesRequest): DomainReminderPreferences

    fun planReminders(
        nowEpochMs: Long,
        todayDate: String,
        tzOverride: String?,
    ): DomainReminderPlanSnapshot

    fun replaceReminderRegistry(
        entries: List<DomainReminderRegistryEntry>,
        updatedAtEpochMs: Long,
    )

    fun markReminderDelivered(
        logicalKey: String,
        deliveredAtEpochMs: Long,
    )

    fun checkDeliveryEligibility(
        logicalKey: String,
        expectedGeneration: Long,
        nowEpochMs: Long,
        todayDate: String,
        tzOverride: String?,
    ): DomainDeliveryEligibility

    fun consumeBudgetAlert(
        currency: String,
        monthKey: String,
        category: String,
        stage: Int,
    )
}

interface ReportsEnginePort {
    fun queryReport(request: DomainReportRequest): DomainReportSnapshot

    fun queryDailyDiary(
        currency: String,
        date: String,
        tzId: String,
    ): DomainDailyDiarySnapshot

    fun queryPersonStatement(
        personId: String,
        currency: String,
        dateFrom: String,
        dateTo: String,
    ): DomainPersonStatement

    fun queryAccountStatement(
        accountId: String,
        dateFrom: String,
        dateTo: String,
    ): DomainAccountStatement

    fun addReceiptAttachment(
        eventId: String,
        relativePath: String,
        mimeType: String,
        byteSize: Long,
        displayName: String,
        createdAtEpochMs: Long,
    ): DomainReceiptAttachment

    fun listReceiptAttachments(eventId: String): List<DomainReceiptAttachment>

    fun deleteReceiptAttachment(attachmentId: String)

    fun upsertManualFxRate(rate: DomainManualFxRate)

    fun listManualFxRates(): List<DomainManualFxRate>

    fun saveReportPreset(
        name: String,
        configJson: String,
        ts: Long,
    ): DomainReportPreset

    fun listReportPresets(): List<DomainReportPreset>

    fun exportReportCsv(
        request: DomainReportRequest,
        maskNames: Boolean,
    ): String

    fun importCsvBatch(request: DomainCsvImportRequest): DomainCsvImportResult

    fun calculateEmi(
        principalMinor: Long,
        annualRateBps: Int,
        months: Int,
    ): DomainEmiResult

    fun calculatePayoff(
        principalMinor: Long,
        annualRateBps: Int,
        monthlyPaymentMinor: Long,
    ): DomainPayoffResult

    fun convertManualFx(
        amountMinor: Long,
        rateScaled: Long,
    ): Long
}

interface SecurityEnginePort {
    fun upsertWalletItem(request: DomainUpsertWalletItemRequest): DomainWalletItem

    fun listWalletItems(
        search: String?,
        category: String?,
        includeArchived: Boolean,
    ): List<DomainWalletItem>

    fun setWalletItemArchived(
        id: String,
        archived: Boolean,
        ts: Long,
    )

    fun deleteWalletItem(id: String)

    fun addWalletMedia(record: DomainWalletMedia)

    fun listWalletMedia(walletItemId: String): List<DomainWalletMedia>

    fun buildBackupBundle(
        includesWallet: Boolean,
        todayDate: String,
    ): DomainBackupBundle

    fun recordBackupSnapshot(record: DomainBackupSnapshot)

    fun listBackupSnapshots(): List<DomainBackupSnapshot>

    fun upsertCloudSyncState(record: DomainCloudSyncState)

    fun listCloudSyncStates(): List<DomainCloudSyncState>

    fun previewLegacyExpoBackup(rawJson: String): DomainLegacyImportPreview

    fun importLegacyExpoMerge(
        rawJson: String,
        ts: Long,
    ): DomainLegacyImportResult

    fun restoreExpo(
        rawJson: String,
        ts: Long,
        replace: Boolean,
        revision: Long,
        media: String,
    ): DomainLegacyImportResult = error("Expo restore is unavailable.")

    fun previewNativeBackupBundle(rawJson: String): DomainNativeBackupPreview

    fun restoreNativeBackupBundle(
        rawJson: String,
        mode: String,
        ts: Long,
    ): DomainNativeRestoreResult

    fun recordAutoBackupRun(record: DomainAutoBackupRun)

    fun listAutoBackupRuns(destinationKind: String): List<DomainAutoBackupRun>

    fun listAutoBackupRunsForDestination(destinationId: String): List<DomainAutoBackupRun>

    fun markInterruptedAutoBackupRuns(olderThanEpochMs: Long): Int

    fun markAutoBackupPruned(id: String)
}

interface LedgerEnginePort :
    PeopleEnginePort,
    MoneyEnginePort,
    PlansEnginePort,
    RemindersEnginePort,
    ReportsEnginePort,
    SecurityEnginePort {
    fun startupInfo(): DomainStartupInfo

    fun currentRevision(): Long

    fun formatMinor(
        amountMinor: Long,
        currency: String,
    ): String

    fun parsePositiveMinor(
        amountInput: String,
        currency: String,
    ): Long
}
