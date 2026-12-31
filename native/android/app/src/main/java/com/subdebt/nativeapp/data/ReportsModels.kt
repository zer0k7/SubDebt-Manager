package com.subdebt.nativeapp.data

data class DomainReportRequest(
    val currency: String = "INR",
    val dateFrom: String,
    val dateTo: String,
    val accountId: String? = null,
    val category: String? = null,
    val personId: String? = null,
    val search: String? = null,
    val timezoneId: String = "Asia/Kolkata",
    val includeReversed: Boolean = false,
    val kindFilter: DomainEventKind? = null,
)

data class DomainCategoryBreakdownRow(
    val category: String,
    val grossExpenseMinor: Long,
    val refundedMinor: Long,
    val netSpentMinor: Long,
    val sharePercent: Int,
    val entryCount: Int,
)

data class DomainDailySeriesPoint(
    val date: String,
    val grossExpenseMinor: Long,
    val refundMinor: Long,
    val netSpentMinor: Long,
    val incomeMinor: Long,
    val expenseCount: Int,
    val hasRecords: Boolean,
)

data class DomainForecastMonthRow(
    val monthKey: String,
    val knownChargesMinor: Long,
    val conditionalTrialMinor: Long,
    val itemCount: Int,
)

data class DomainReportSnapshot(
    val revision: Long,
    val currency: String,
    val dateFrom: String,
    val dateTo: String,
    val openingBalanceMinor: Long,
    val closingBalanceMinor: Long,
    val grossExpenseMinor: Long,
    val refundsMinor: Long,
    val netSpentMinor: Long,
    val feesMinor: Long,
    val incomeMinor: Long,
    val transferPrincipalNetMinor: Long,
    val adjustmentsNetMinor: Long,
    val netReceivablesChangeMinor: Long,
    val recordedSurplusMinor: Long,
    val hasHistory: Boolean,
    val categories: List<DomainCategoryBreakdownRow>,
    val dailySeries: List<DomainDailySeriesPoint>,
    val events: List<DomainFinancialEvent>,
    val forecast12m: List<DomainForecastMonthRow>,
)

data class DomainDailyDiarySnapshot(
    val revision: Long,
    val date: String,
    val currency: String,
    val grossExpenseMinor: Long,
    val refundsMinor: Long,
    val netSpentMinor: Long,
    val expenseCount: Int,
    val hasRecords: Boolean,
    val entries: List<DomainFinancialEvent>,
    val categories: List<DomainCategoryBreakdownRow>,
)

data class DomainPersonStatement(
    val revision: Long,
    val personId: String,
    val displayName: String,
    val currency: String,
    val dateFrom: String,
    val dateTo: String,
    val openingNetMinor: Long,
    val closingNetMinor: Long,
    val openReceivableMinor: Long,
    val openPayableMinor: Long,
    val timeline: List<DomainTimelineItem>,
    val openObligations: List<DomainObligation>,
)

data class DomainAccountStatement(
    val revision: Long,
    val account: DomainAccountSummary,
    val dateFrom: String,
    val dateTo: String,
    val openingBalanceMinor: Long,
    val closingBalanceMinor: Long,
    val depositsMinor: Long,
    val withdrawalsMinor: Long,
    val feesMinor: Long,
    val adjustmentsMinor: Long,
    val events: List<DomainFinancialEvent>,
)

data class DomainReceiptAttachment(
    val id: String,
    val eventId: String,
    val relativePath: String,
    val mimeType: String,
    val byteSize: Long,
    val displayName: String,
    val createdAtEpochMs: Long,
)

data class DomainManualFxRate(
    val baseCurrency: String,
    val quoteCurrency: String,
    val rateScaled: Long,
    val asOfDate: String,
    val note: String?,
    val updatedAtEpochMs: Long,
)

data class DomainReportPreset(
    val id: String,
    val name: String,
    val configJson: String,
    val updatedAtEpochMs: Long,
)

data class DomainEmiResult(
    val monthlyEmiMinor: Long,
    val totalPaymentMinor: Long,
    val totalInterestMinor: Long,
    val finalInstallmentMinor: Long,
    val months: Int,
)

data class DomainPayoffResult(
    val monthsToPayoff: Int,
    val totalPaidMinor: Long,
    val totalInterestMinor: Long,
    val finalPaymentMinor: Long,
)

data class DomainCsvImportRow(
    val rowKey: String,
    val effectiveDate: String,
    val kind: String,
    val currency: String,
    val amountInput: String,
    val category: String,
    val note: String?,
)

data class DomainCsvImportRequest(
    val batchId: String,
    val sourceName: String,
    val accountId: String,
    val currency: String,
    val rows: List<DomainCsvImportRow>,
    val createdAtEpochMs: Long,
)

data class DomainCsvImportResult(
    val batchId: String,
    val importedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val errors: List<String>,
    val netTotalMinor: Long,
)
