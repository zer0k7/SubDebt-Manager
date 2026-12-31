package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.DomainAccountStatement
import com.subdebt.nativeapp.data.DomainCsvImportResult
import com.subdebt.nativeapp.data.DomainDailyDiarySnapshot
import com.subdebt.nativeapp.data.DomainEmiResult
import com.subdebt.nativeapp.data.DomainManualFxRate
import com.subdebt.nativeapp.data.DomainPayoffResult
import com.subdebt.nativeapp.data.DomainPersonStatement
import com.subdebt.nativeapp.data.DomainReceiptAttachment
import com.subdebt.nativeapp.data.DomainReportSnapshot

enum class SpendTab(
    val label: String,
) {
    DAILY("Daily"),
    CALENDAR("Calendar"),
    INSIGHTS("Insights"),
    ALL("All"),
}

data class SpendDiaryUiState(
    val activeTab: SpendTab = SpendTab.DAILY,
    val selectedDate: String = "",
    val isLiveToday: Boolean = true,
    val dailyDiary: DomainDailyDiarySnapshot? = null,
    val report: DomainReportSnapshot? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class ToolsUiState(
    val isOpen: Boolean = false,
    val searchQuery: String = "",
    val emiPrincipalInput: String = "100000",
    val emiRatePercentInput: String = "10.5",
    val emiMonthsInput: String = "12",
    val emiResult: DomainEmiResult? = null,
    val payoffPrincipalInput: String = "50000",
    val payoffRatePercentInput: String = "12",
    val payoffMonthlyInput: String = "5000",
    val payoffResult: DomainPayoffResult? = null,
    val fxBase: String = "USD",
    val fxQuote: String = "INR",
    val fxAmountInput: String = "100",
    val fxRateInput: String = "",
    val fxConvertedText: String? = null,
    val savedFxRates: List<DomainManualFxRate> = emptyList(),
    val errorMessage: String? = null,
)

data class ReportsExportUiState(
    val filters: com.subdebt.nativeapp.data.ActivityFilter? = null,
    val isOpen: Boolean = false,
    val dateFrom: String = "",
    val dateTo: String = "",
    val includeMasked: Boolean = true,
    val unmaskedConsentGiven: Boolean = false,
    val preview: DomainReportSnapshot? = null,
    val personStatement: DomainPersonStatement? = null,
    val accountStatement: DomainAccountStatement? = null,
    val lastCsvOutput: String? = null,
    val lastImportResult: DomainCsvImportResult? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

data class ReceiptsUiState(
    val forEventId: String? = null,
    val attachments: List<DomainReceiptAttachment> = emptyList(),
    val errorMessage: String? = null,
)
