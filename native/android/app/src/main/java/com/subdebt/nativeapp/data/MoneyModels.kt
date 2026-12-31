package com.subdebt.nativeapp.data

enum class DomainAccountType(
    val label: String,
) {
    BANK("Bank"),
    CASH("Cash"),
    WALLET("Digital wallet"),
    SAVINGS("Savings"),
}

enum class DomainEventKind(
    val label: String,
) {
    OPENING_BALANCE("Opening balance"),
    INCOME("Income"),
    EXPENSE("Spending"),
    TRANSFER("Transfer"),
    REFUND("Refund"),
    SHARED_BILL("Shared bill"),
    ADJUSTMENT("Adjustment"),
    PERSON_LINK("Khata link"),
}

enum class DomainAdjustmentDirection(
    val label: String,
) {
    INCREASE("Add"),
    DECREASE("Subtract"),
}

data class DomainStartupInfo(
    val schemaVersion: Long,
    val revision: Long,
    val hasExistingData: Boolean,
    val peopleCount: Int,
    val accountsCount: Int,
    val eventsCount: Int,
)

data class DomainAccountSummary(
    val id: String,
    val name: String,
    val accountType: DomainAccountType,
    val currency: String,
    val maskedIdentifier: String?,
    val openingBalanceMinor: Long,
    val currentBalanceMinor: Long,
    val totalInflowMinor: Long,
    val totalOutflowMinor: Long,
    val isArchived: Boolean,
    val allowOverdraft: Boolean,
    val createdAtEpochMs: Long,
    val sortOrder: Long,
)

data class DomainAccountCurrencyTotal(
    val currency: String,
    val totalBalanceMinor: Long,
    val activeAccountsCount: Int,
)

data class DomainAccountsSnapshot(
    val revision: Long,
    val accounts: List<DomainAccountSummary>,
    val totalsByCurrency: List<DomainAccountCurrencyTotal>,
    val importedCategories: List<String> = emptyList(),
    val importedPreferences: String? = null,
)

data class DomainCategorySplitInput(
    val category: String,
    val amountInput: String,
)

data class DomainCategorySplitView(
    val category: String,
    val amountMinor: Long,
    val isUserShare: Boolean,
)

data class DomainRefundableCategoryBalance(
    val category: String,
    val originalMinor: Long,
    val refundedMinor: Long,
    val refundableMinor: Long,
)

data class DomainSharedParticipantInput(
    val personId: String,
    val amountInput: String,
)

data class DomainSharedParticipantView(
    val personId: String,
    val personName: String,
    val obligationId: String,
    val amountMinor: Long,
)

data class DomainFinancialEvent(
    val id: String,
    val kind: DomainEventKind,
    val currency: String,
    val grossAmountMinor: Long,
    val feeMinor: Long,
    val userShareMinor: Long,
    val refundedMinor: Long,
    val refundableMinor: Long,
    val effectiveDate: String,
    val category: String?,
    val note: String?,
    val primaryAccountId: String?,
    val primaryAccountName: String?,
    val targetAccountId: String?,
    val targetAccountName: String?,
    val accountDeltaMinor: Long?,
    val runningBalanceAfterMinor: Long?,
    val relatedEventId: String?,
    val personObligationId: String?,
    val personPaymentId: String?,
    val splits: List<DomainCategorySplitView>,
    val refundableCategories: List<DomainRefundableCategoryBalance> = emptyList(),
    val participants: List<DomainSharedParticipantView>,
    val isReversed: Boolean,
    val createdAtEpochMs: Long,
    val sortOrder: Long,
    val merchant: String? = null,
    val paymentMethod: String? = null,
    val localTime: String? = null,
)

data class DomainAccountPassbook(
    val revision: Long,
    val account: DomainAccountSummary,
    val events: List<DomainFinancialEvent>,
    val totalEventsCount: Int,
    val hasMore: Boolean,
)

data class DomainBudgetStatus(
    val currency: String,
    val monthKey: String,
    val category: String,
    val isMonthlyOverall: Boolean,
    val isConfigured: Boolean,
    val capMinor: Long,
    val netSpentMinor: Long,
    val remainingMinor: Long,
    val overByMinor: Long,
    val percentUsed: Int,
)

data class DomainActivitySnapshot(
    val revision: Long,
    val monthKey: String,
    val currency: String,
    val netSpentMinor: Long,
    val incomeMinor: Long,
    val hasSpendingHistory: Boolean,
    val monthlyBudget: DomainBudgetStatus,
    val categoryBudgets: List<DomainBudgetStatus>,
    val events: List<DomainFinancialEvent>,
    val totalEventsCount: Int,
    val hasMore: Boolean,
)

data class DomainOverviewSnapshot(
    val revision: Long,
    val monthKey: String,
    val currency: String,
    val totalFundsMinor: Long,
    val activeAccountsCount: Int,
    val monthNetSpentMinor: Long,
    val monthIncomeMinor: Long,
    val hasSpendingHistory: Boolean,
    val monthlyBudget: DomainBudgetStatus,
    val ledgerTotals: List<DomainCurrencyTotal>,
    val recentEvents: List<DomainFinancialEvent>,
    val accountsPreview: List<DomainAccountSummary>,
)

data class DomainEvenSplitPreview(
    val currency: String,
    val totalMinor: Long,
    val shareCount: Int,
    val sharesMinor: List<Long>,
    val hasRemainder: Boolean,
    val summaryMessage: String,
)

data class CreateAccountRequest(
    val operationId: String,
    val name: String,
    val accountType: DomainAccountType,
    val currency: String,
    val maskedIdentifier: String?,
    val openingBalanceInput: String,
    val effectiveDate: String,
    val allowOverdraft: Boolean,
    val createdAtEpochMs: Long,
)

data class UpdateAccountRequest(
    val operationId: String,
    val accountId: String,
    val newName: String,
    val newMaskedIdentifier: String?,
    val allowOverdraft: Boolean,
    val createdAtEpochMs: Long,
)

data class SetAccountArchivedRequest(
    val operationId: String,
    val accountId: String,
    val isArchived: Boolean,
    val createdAtEpochMs: Long,
)

data class RecordIncomeRequest(
    val operationId: String,
    val accountId: String,
    val currency: String,
    val amountInput: String,
    val effectiveDate: String,
    val category: String,
    val note: String?,
    val createdAtEpochMs: Long,
)

data class RecordExpenseRequest(
    val operationId: String,
    val accountId: String,
    val currency: String,
    val amountInput: String,
    val effectiveDate: String,
    val category: String,
    val note: String?,
    val splits: List<DomainCategorySplitInput>,
    val createdAtEpochMs: Long,
    val merchant: String? = null,
    val paymentMethod: String? = null,
    val localTime: String? = null,
    val unlinked: Boolean = false,
    val editingId: String? = null,
    val receipt: com.subdebt.nativeapp.export.StoredReceiptFile? = null,
)

data class RecordTransferRequest(
    val operationId: String,
    val fromAccountId: String,
    val toAccountId: String,
    val currency: String,
    val amountInput: String,
    val feeInput: String?,
    val effectiveDate: String,
    val note: String?,
    val createdAtEpochMs: Long,
)

data class RecordAdjustmentRequest(
    val operationId: String,
    val accountId: String,
    val currency: String,
    val direction: DomainAdjustmentDirection,
    val amountInput: String,
    val effectiveDate: String,
    val note: String?,
    val createdAtEpochMs: Long,
)

data class RecordSharedBillRequest(
    val operationId: String,
    val payerAccountId: String,
    val currency: String,
    val totalAmountInput: String,
    val userShareInput: String,
    val effectiveDate: String,
    val category: String,
    val note: String?,
    val participants: List<DomainSharedParticipantInput>,
    val createdAtEpochMs: Long,
)

data class RecordRefundRequest(
    val operationId: String,
    val originalEventId: String,
    val targetAccountId: String,
    val amountInput: String,
    val effectiveDate: String,
    val note: String?,
    val categoryAllocations: List<DomainCategorySplitInput>,
    val createdAtEpochMs: Long,
)

data class RecordLinkedPersonEntryRequest(
    val operationId: String,
    val personId: String,
    val accountId: String?,
    val direction: DomainDirection,
    val currency: String,
    val amountInput: String,
    val effectiveDate: String,
    val dueDate: String?,
    val note: String?,
    val isOpeningBalance: Boolean,
    val settlementMode: DomainSettlementMode,
    val targetObligationId: String?,
    val overpaymentChoice: DomainOverpaymentChoice,
    val createdAtEpochMs: Long,
)

data class ReverseFinancialEventRequest(
    val operationId: String,
    val eventId: String,
    val reason: String?,
    val createdAtEpochMs: Long,
)

data class SetBudgetRequest(
    val operationId: String,
    val currency: String,
    val monthKey: String,
    val category: String?,
    val capInput: String,
    val createdAtEpochMs: Long,
)

data class ClearBudgetRequest(
    val operationId: String,
    val currency: String,
    val monthKey: String,
    val category: String?,
    val createdAtEpochMs: Long,
)

data class ActivityFilter(
    val currency: String = "INR",
    val monthKey: String = "",
    val search: String? = null,
    val accountId: String? = null,
    val category: String? = null,
    val kindFilter: DomainEventKind? = null,
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val includeReversed: Boolean = false,
)
