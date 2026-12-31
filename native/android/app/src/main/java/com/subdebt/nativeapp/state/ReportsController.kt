package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.DomainCsvImportRequest
import com.subdebt.nativeapp.data.DomainCsvImportRow
import com.subdebt.nativeapp.data.DomainManualFxRate
import com.subdebt.nativeapp.data.DomainReportRequest
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToLong

class ReportsController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
) {
    private var diaryJob: Job? = null
    private var reportJob: Job? = null
    private var pendingCsvForSave: String? = null

    fun ensureLiveToday() {
        val today = todayProvider()
        val state = uiState.value.spendDiary
        if (state.isLiveToday && state.selectedDate != today) {
            uiState.update { it.copy(spendDiary = it.spendDiary.copy(selectedDate = today)) }
            refreshDailyDiary()
            refreshMonthReport(today.take(7))
        } else if (state.selectedDate.isBlank()) {
            uiState.update { it.copy(spendDiary = it.spendDiary.copy(selectedDate = today, isLiveToday = true)) }
            refreshDailyDiary()
            refreshMonthReport(today.take(7))
        }
    }

    fun setSpendTab(tab: SpendTab) {
        uiState.update { it.copy(spendDiary = it.spendDiary.copy(activeTab = tab)) }
        when (tab) {
            SpendTab.DAILY -> refreshDailyDiary()
            SpendTab.CALENDAR, SpendTab.INSIGHTS -> {
                val date =
                    uiState.value.spendDiary.selectedDate
                        .ifBlank { todayProvider() }
                refreshMonthReport(date.take(7))
            }
            SpendTab.ALL -> Unit
        }
    }

    fun selectDiaryDate(
        isoDate: String,
        markLiveIfToday: Boolean = true,
    ) {
        val live = markLiveIfToday && isoDate == todayProvider()
        uiState.update { it.copy(spendDiary = it.spendDiary.copy(selectedDate = isoDate, isLiveToday = live)) }
        refreshDailyDiary()
        if (uiState.value.spendDiary.activeTab != SpendTab.DAILY) {
            refreshMonthReport(isoDate.take(7))
        }
    }

    fun shiftDiaryDay(deltaDays: Long) {
        val cur =
            uiState.value.spendDiary.selectedDate
                .ifBlank { todayProvider() }
        val next = LocalDate.parse(cur).plusDays(deltaDays).toString()
        selectDiaryDate(next)
    }

    fun refreshDailyDiary() {
        diaryJob?.cancel()
        val date =
            uiState.value.spendDiary.selectedDate
                .ifBlank { todayProvider() }
        val tz = ZoneId.systemDefault().id
        diaryJob =
            scope.launch {
                uiState.update { it.copy(spendDiary = it.spendDiary.copy(isLoading = true, errorMessage = null)) }
                repository.loadDailyDiary(DEFAULT_CURRENCY, date, tz).fold(
                    onSuccess = { snap ->
                        uiState.update {
                            it.copy(
                                spendDiary =
                                    it.spendDiary.copy(
                                        isLoading = false,
                                        selectedDate = date,
                                        dailyDiary = snap,
                                        errorMessage = null,
                                    ),
                            )
                        }
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(spendDiary = it.spendDiary.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                    },
                )
            }
    }

    fun refreshMonthReport(
        monthKey: String = todayProvider().take(7),
        category: String? = null,
    ) {
        val ym = YearMonth.parse(monthKey)
        loadRange(ym.atDay(1).toString(), ym.atEndOfMonth().toString(), category)
    }

    fun selectRange(
        from: String,
        to: String,
    ) = loadRange(from, to, null)

    fun refreshSpendPeriod() {
        val diary = uiState.value.spendDiary
        if (diary.activeTab == SpendTab.INSIGHTS || diary.activeTab == SpendTab.CALENDAR) {
            val report = diary.report
            if (report !=
                null
            ) {
                selectRange(report.dateFrom, report.dateTo)
            } else {
                refreshMonthReport(diary.selectedDate.ifBlank { todayProvider() }.take(7))
            }
        }
    }

    fun exportSpend(mask: Boolean) {
        val diary = uiState.value.spendDiary
        if (diary.activeTab == SpendTab.ALL) {
            val filter = uiState.value.activity.filter
            uiState.update {
                it.copy(
                    reports =
                        ReportsExportUiState(
                            filters = filter,
                            isOpen = true,
                            dateFrom = filter.dateFrom ?: "1900-01-01",
                            dateTo =
                                filter.dateTo ?: "2199-12-31",
                            includeMasked = mask,
                        ),
                )
            }
            refreshReportPreview()
            return
        }
        val date = diary.selectedDate.ifBlank { todayProvider() }
        val report = diary.report?.takeUnless { diary.activeTab == SpendTab.DAILY }
        openReportsSheet(report?.dateFrom ?: date, report?.dateTo ?: date, mask)
    }

    private fun loadRange(
        from: String,
        to: String,
        category: String?,
    ) {
        reportJob?.cancel()
        uiState.update { it.copy(spendDiary = it.spendDiary.copy(report = null)) }
        val req =
            DomainReportRequest(
                currency = DEFAULT_CURRENCY,
                dateFrom = from,
                dateTo = to,
                category = category,
                timezoneId = ZoneId.systemDefault().id,
            )
        reportJob =
            scope.launch {
                repository.loadReport(req).fold(
                    onSuccess = { rep ->
                        uiState.update { it.copy(spendDiary = it.spendDiary.copy(report = rep, errorMessage = null)) }
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(spendDiary = it.spendDiary.copy(errorMessage = err.toUserMessage())) }
                    },
                )
            }
    }

    fun openToolsScreen() {
        uiState.update { it.copy(showMoreSheet = false, tools = it.tools.copy(isOpen = true)) }
        refreshFxRates()
    }

    fun closeToolsScreen() {
        uiState.update { it.copy(tools = it.tools.copy(isOpen = false)) }
    }

    fun onToolsChanged(transform: (ToolsUiState) -> ToolsUiState) {
        uiState.update { it.copy(tools = transform(it.tools).copy(errorMessage = null)) }
    }

    fun calculateEmi() {
        val t = uiState.value.tools
        val pMinor = ((t.emiPrincipalInput.toDoubleOrNull() ?: 0.0) * 100).roundToLong()
        val rateBps = ((t.emiRatePercentInput.toDoubleOrNull() ?: 0.0) * 100).roundToLong().toInt()
        val months = t.emiMonthsInput.toIntOrNull() ?: 0
        scope.launch {
            repository.calculateEmi(pMinor, rateBps, months).fold(
                onSuccess = { res -> uiState.update { it.copy(tools = it.tools.copy(emiResult = res, errorMessage = null)) } },
                onFailure = { err -> uiState.update { it.copy(tools = it.tools.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun calculatePayoff() {
        val t = uiState.value.tools
        val pMinor = ((t.payoffPrincipalInput.toDoubleOrNull() ?: 0.0) * 100).roundToLong()
        val rateBps = ((t.payoffRatePercentInput.toDoubleOrNull() ?: 0.0) * 100).roundToLong().toInt()
        val payMinor = ((t.payoffMonthlyInput.toDoubleOrNull() ?: 0.0) * 100).roundToLong()
        scope.launch {
            repository.calculatePayoff(pMinor, rateBps, payMinor).fold(
                onSuccess = { res -> uiState.update { it.copy(tools = it.tools.copy(payoffResult = res, errorMessage = null)) } },
                onFailure = { err -> uiState.update { it.copy(tools = it.tools.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun saveAndConvertFx() {
        val t = uiState.value.tools
        val rateVal = t.fxRateInput.toDoubleOrNull()
        val amtMinor = ((t.fxAmountInput.toDoubleOrNull() ?: 0.0) * 100).roundToLong()
        if (rateVal == null || rateVal <= 0.0) {
            uiState.update {
                it.copy(
                    tools = it.tools.copy(errorMessage = "Enter a manual exchange rate first. No live rate is fetched offline."),
                )
            }
            return
        }
        val rateScaled = (rateVal * 1_000_000.0).roundToLong()
        val rate =
            DomainManualFxRate(
                t.fxBase.uppercase(),
                t.fxQuote.uppercase(),
                rateScaled,
                todayProvider(),
                "User-entered offline rate",
                nowProvider(),
            )
        scope.launch {
            repository.upsertManualFxRate(rate)
            repository.convertManualFx(amtMinor, rateScaled).fold(
                onSuccess = { converted ->
                    uiState.update {
                        it.copy(
                            tools =
                                it.tools.copy(
                                    fxConvertedText = "${t.fxQuote.uppercase()} ${formatEditableAmount(
                                        converted,
                                        t.fxQuote,
                                    )} (manual rate ${t.fxRateInput}, ${todayProvider()})",
                                ),
                        )
                    }
                    refreshFxRates()
                },
                onFailure = { err -> uiState.update { it.copy(tools = it.tools.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun refreshFxRates() {
        scope.launch {
            repository.listManualFxRates().onSuccess { list ->
                uiState.update { it.copy(tools = it.tools.copy(savedFxRates = list)) }
            }
        }
    }

    fun openReportsSheet(
        dateFrom: String? = null,
        dateTo: String? = null,
        maskDefault: Boolean = true,
    ) {
        val ym = YearMonth.parse(todayProvider().take(7))
        val from = dateFrom ?: ym.atDay(1).toString()
        val to = dateTo ?: ym.atEndOfMonth().toString()
        uiState.update {
            it.copy(
                showMoreSheet = false,
                reports = ReportsExportUiState(isOpen = true, dateFrom = from, dateTo = to, includeMasked = maskDefault),
            )
        }
        refreshReportPreview()
    }

    fun openPersonStatement(
        personId: String,
        currency: String? = null,
    ) {
        val ym = YearMonth.parse(todayProvider().take(7))
        val from = ym.atDay(1).toString()
        val to = ym.atEndOfMonth().toString()
        val activeCurrency =
            currency?.takeIf { it.isNotBlank() }
                ?: uiState.value.personDetail.detail
                    ?.takeIf { it.person.id == personId }
                    ?.balances
                    ?.firstOrNull()
                    ?.currency
                ?: uiState.value.people.people
                    .firstOrNull { it.person.id == personId }
                    ?.primaryCurrency
                ?: DEFAULT_CURRENCY
        uiState.update { it.copy(reports = ReportsExportUiState(isOpen = true, dateFrom = from, dateTo = to)) }
        scope.launch {
            repository.loadPersonStatement(personId, activeCurrency, from, to).fold(
                onSuccess = { st -> uiState.update { it.copy(reports = it.reports.copy(personStatement = st, errorMessage = null)) } },
                onFailure = { err -> uiState.update { it.copy(reports = it.reports.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun openAccountStatement(accountId: String) {
        val ym = YearMonth.parse(todayProvider().take(7))
        val from = ym.atDay(1).toString()
        val to = ym.atEndOfMonth().toString()
        uiState.update { it.copy(reports = ReportsExportUiState(isOpen = true, dateFrom = from, dateTo = to)) }
        scope.launch {
            repository.loadAccountStatement(accountId, from, to).fold(
                onSuccess = { st -> uiState.update { it.copy(reports = it.reports.copy(accountStatement = st, errorMessage = null)) } },
                onFailure = { err -> uiState.update { it.copy(reports = it.reports.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun dismissReportsSheet() {
        uiState.update { it.copy(reports = ReportsExportUiState()) }
    }

    fun onReportsChanged(transform: (ReportsExportUiState) -> ReportsExportUiState) {
        uiState.update { it.copy(reports = transform(it.reports).copy(errorMessage = null)) }
    }

    private fun ReportsExportUiState.request() =
        DomainReportRequest(
            currency = filters?.currency ?: DEFAULT_CURRENCY,
            dateFrom = dateFrom,
            dateTo = dateTo,
            timezoneId = ZoneId.systemDefault().id,
            accountId = filters?.accountId,
            category = filters?.category,
            search = filters?.search,
            kindFilter = filters?.kindFilter,
            includeReversed = filters?.includeReversed ?: false,
        )

    fun refreshReportPreview() {
        val r = uiState.value.reports
        if (r.dateFrom.isBlank() || r.dateTo.isBlank()) return
        scope.launch {
            repository.loadReport(r.request()).fold(
                onSuccess = { snap -> uiState.update { it.copy(reports = it.reports.copy(preview = snap, errorMessage = null)) } },
                onFailure = { err -> uiState.update { it.copy(reports = it.reports.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun generateCsvExport() {
        val r = uiState.value.reports
        scope.launch {
            uiState.update { it.copy(reports = it.reports.copy(isBusy = true, errorMessage = null)) }
            val req = r.request()
            repository.exportReportCsv(req, maskNames = r.includeMasked).fold(
                onSuccess = { csv ->
                    uiState.update {
                        it.copy(
                            reports =
                                it.reports.copy(
                                    isBusy = false,
                                    lastCsvOutput = csv,
                                    statusMessage = "CSV ready to save via system picker.",
                                ),
                        )
                    }
                },
                onFailure = { err ->
                    uiState.update { it.copy(reports = it.reports.copy(isBusy = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun consumeCsvForSave(): String? {
        val csv = uiState.value.reports.lastCsvOutput ?: return null
        pendingCsvForSave = csv
        uiState.update { it.copy(reports = it.reports.copy(lastCsvOutput = null)) }
        return csv
    }

    fun takePendingCsvForSave(): String? = pendingCsvForSave.also { pendingCsvForSave = null }

    fun importCsvLines(
        accountId: String,
        sourceName: String,
        rows: List<DomainCsvImportRow>,
    ) {
        val batchId = OperationIds.generate()
        scope.launch {
            uiState.update { it.copy(reports = it.reports.copy(isBusy = true, errorMessage = null)) }
            repository.importCsvBatch(DomainCsvImportRequest(batchId, sourceName, accountId, DEFAULT_CURRENCY, rows, nowProvider())).fold(
                onSuccess = { res ->
                    uiState.update {
                        it.copy(
                            reports =
                                it.reports.copy(
                                    isBusy = false,
                                    lastImportResult = res,
                                    statusMessage =
                                        "Imported ${res.importedCount}, skipped ${res.skippedCount}, " +
                                            "failed ${res.failedCount}.",
                                ),
                        )
                    }
                    onDataChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(reports = it.reports.copy(isBusy = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun loadReceiptsForEvent(eventId: String) {
        scope.launch {
            repository.listReceiptAttachments(eventId).onSuccess { list ->
                uiState.update { it.copy(receipts = ReceiptsUiState(forEventId = eventId, attachments = list)) }
            }
        }
    }

    fun attachReceiptMetadata(
        eventId: String,
        relativePath: String,
        mimeType: String,
        byteSize: Long,
        displayName: String,
    ) {
        scope.launch {
            repository.addReceiptAttachment(eventId, relativePath, mimeType, byteSize, displayName, nowProvider()).fold(
                onSuccess = { loadReceiptsForEvent(eventId) },
                onFailure = { err -> uiState.update { it.copy(receipts = it.receipts.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun removeReceipt(
        attachmentId: String,
        eventId: String,
        onDeleteLocalFile: ((String) -> Unit)? = null,
    ) {
        val relativePath =
            uiState.value.receipts.attachments
                .firstOrNull { it.id == attachmentId }
                ?.relativePath
        scope.launch {
            repository.deleteReceiptAttachment(attachmentId).onSuccess {
                if (!relativePath.isNullOrBlank() && onDeleteLocalFile != null) {
                    withContext(Dispatchers.IO) {
                        onDeleteLocalFile(relativePath)
                    }
                }
                loadReceiptsForEvent(eventId)
            }
        }
    }
}
