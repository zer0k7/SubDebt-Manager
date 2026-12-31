package com.subdebt.nativeapp.data

enum class DomainDirection { GAVE, GOT }

enum class DomainSettlementMode { NEW_OBLIGATION, FIFO_OLDEST_FIRST, TARGET_OBLIGATION }

enum class DomainOverpaymentChoice { REJECT, CREATE_OPPOSITE_OBLIGATION }

enum class DomainPeopleFilter { ALL, TO_COLLECT, TO_PAY, SETTLED }

enum class DomainBalanceStatus { YOU_WILL_GET, YOU_WILL_PAY, BALANCED_WITH_OPEN_ENTRIES, SETTLED }

enum class DomainTimelineKind {
    OBLIGATION_GAVE,
    OBLIGATION_GOT,
    PAYMENT_GAVE,
    PAYMENT_GOT,
    REVERSAL,
}

data class DomainPerson(
    val id: String,
    val displayName: String,
    val phone: String?,
    val createdAtEpochMs: Long,
    val sortOrder: Long,
    val isArchived: Boolean = false,
)

data class DomainCurrencyTotal(
    val currency: String,
    val grossToCollectMinor: Long,
    val grossToPayMinor: Long,
    val personNetToCollectMinor: Long,
    val personNetToPayMinor: Long,
    val netMinor: Long,
    val openReceivableCount: Int,
    val openPayableCount: Int,
)

data class DomainPersonBalance(
    val currency: String,
    val netMinor: Long,
    val openReceivableMinor: Long,
    val openPayableMinor: Long,
    val openReceivableCount: Int,
    val openPayableCount: Int,
    val status: DomainBalanceStatus,
    val statusLabel: String,
    val nextDueDate: String?,
    val isOverdue: Boolean,
)

data class DomainPersonListItem(
    val person: DomainPerson,
    val balances: List<DomainPersonBalance>,
    val primaryCurrency: String,
    val lastActivityDate: String?,
    val lastActivityEpochMs: Long,
    val openEntriesCount: Int,
    val hasOverdue: Boolean,
)

data class DomainPeopleSnapshot(
    val revision: Long,
    val totals: List<DomainCurrencyTotal>,
    val people: List<DomainPersonListItem>,
    val totalPeopleCount: Int,
    val hasMore: Boolean,
)

data class DomainObligation(
    val id: String,
    val personId: String,
    val direction: DomainDirection,
    val currency: String,
    val principalMinor: Long,
    val allocatedMinor: Long,
    val remainingMinor: Long,
    val effectiveDate: String,
    val dueDate: String?,
    val note: String?,
    val isOpeningBalance: Boolean,
    val isOverdue: Boolean,
    val isSettled: Boolean,
    val isVoided: Boolean,
    val createdAtEpochMs: Long,
    val sortOrder: Long,
    val reminderMode: String = "default",
    val reminderLeadDaysCsv: String = "",
)

data class DomainAllocation(
    val id: String,
    val paymentId: String,
    val obligationId: String,
    val amountMinor: Long,
    val isActive: Boolean,
    val obligationEffectiveDate: String,
    val obligationNote: String?,
    val obligationPrincipalMinor: Long,
    val obligationLifetimeRepaidMinor: Long,
    val obligationRemainingMinor: Long,
)

data class DomainTimelineItem(
    val id: String,
    val entityType: String,
    val entityId: String,
    val kind: DomainTimelineKind,
    val direction: DomainDirection,
    val currency: String,
    val amountMinor: Long,
    val remainingMinor: Long?,
    val lifetimeRepaidMinor: Long?,
    val runningBalanceAfterMinor: Long,
    val effectiveDate: String,
    val dueDate: String?,
    val note: String?,
    val isOpeningBalance: Boolean,
    val isReversed: Boolean,
    val isVoided: Boolean,
    val isOverdue: Boolean,
    val createdAtEpochMs: Long,
    val sortOrder: Long,
    val allocations: List<DomainAllocation>,
)

data class DomainPersonDetail(
    val revision: Long,
    val person: DomainPerson,
    val balances: List<DomainPersonBalance>,
    val openObligations: List<DomainObligation>,
    val allObligations: List<DomainObligation>,
    val timeline: List<DomainTimelineItem>,
    val totalTimelineCount: Int,
    val hasMoreTimeline: Boolean,
)

data class DomainAllocationPreviewLine(
    val obligationId: String,
    val obligationDate: String,
    val obligationNote: String?,
    val currentRemainingMinor: Long,
    val allocatedMinor: Long,
    val remainingAfterMinor: Long,
)

data class DomainSettlementPreview(
    val personId: String,
    val direction: DomainDirection,
    val currency: String,
    val requestedAmountMinor: Long,
    val allocatedTotalMinor: Long,
    val excessMinor: Long,
    val currentNetMinor: Long,
    val projectedNetMinor: Long,
    val affectedEntriesCount: Int,
    val lines: List<DomainAllocationPreviewLine>,
    val summaryMessage: String,
)

data class DomainCommandResult(
    val revision: Long,
    val operationId: String,
    val replayed: Boolean,
    val createdEntityId: String?,
    val createdOppositeObligationId: String?,
    val allocatedTotalMinor: Long,
    val excessMinor: Long,
)

data class CreatePersonRequest(
    val operationId: String,
    val displayName: String,
    val phone: String?,
    val createdAtEpochMs: Long,
)

data class RecordEntryRequest(
    val operationId: String,
    val personId: String,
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

data class CorrectObligationRequest(
    val operationId: String,
    val obligationId: String,
    val newAmountInput: String,
    val newEffectiveDate: String,
    val newDueDate: String?,
    val newNote: String?,
    val createdAtEpochMs: Long,
)

data class ReversePaymentRequest(
    val operationId: String,
    val paymentId: String,
    val reason: String?,
    val createdAtEpochMs: Long,
)

data class VoidObligationRequest(
    val operationId: String,
    val obligationId: String,
    val reason: String?,
    val createdAtEpochMs: Long,
)
