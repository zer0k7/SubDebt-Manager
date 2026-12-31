package com.subdebt.nativeapp.data

enum class DomainPlanKind(
    val label: String,
) {
    SUBSCRIPTION("Subscription"),
    BILL("Bill"),
    RECHARGE("Recharge"),
    TRIAL("Free trial"),
}

enum class DomainPlanScheduleKind(
    val label: String,
) {
    ONE_OFF("One-time"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    CUSTOM_DAYS("Every N days"),
}

enum class DomainPlanStatus(
    val label: String,
) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    ENDED("Ended"),
    ARCHIVED("Archived"),
}

enum class DomainOccurrenceStatus(
    val label: String,
) {
    OPEN("Open"),
    PARTIAL("Partial"),
    PAID("Paid"),
    SKIPPED("Skipped"),
    CANCELLED("Cancelled"),
}

enum class DomainItemReminderMode(
    val label: String,
) {
    DEFAULT("Default"),
    OFF("Off"),
    SAME_DAY("Due day"),
    ADVANCE("Advance"),
    BOTH("Day before + due"),
    CUSTOM("Custom days"),
}

data class DomainPlanRecord(
    val id: String,
    val name: String,
    val kind: DomainPlanKind,
    val scheduleKind: DomainPlanScheduleKind,
    val customIntervalDays: Int?,
    val anchorDay: Int?,
    val currency: String,
    val amountMinor: Long,
    val myShareMinor: Long,
    val isShared: Boolean,
    val payerMode: String,
    val autoRenewExpected: Boolean,
    val isTrial: Boolean,
    val trialEndDate: String?,
    val cutoffLocalTime: String?,
    val nextDueDate: String,
    val accountId: String?,
    val category: String,
    val note: String?,
    val status: DomainPlanStatus,
    val reminderMode: DomainItemReminderMode,
    val reminderLeadDays: List<Int>,
    val remainingDueMinor: Long,
    val activeOccurrenceId: String?,
    val isOverdue: Boolean,
    val isDueToday: Boolean,
    val brandId: String? = null,
    val paymentMethod: String? = null,
    val cancelUrl: String? = null,
    val autoRecord: Boolean = false,
)

data class DomainPlanOccurrence(
    val id: String,
    val planId: String,
    val dueDate: String,
    val periodStartDate: String?,
    val periodEndDate: String?,
    val expectedAmountMinor: Long,
    val paidMinor: Long,
    val remainingMinor: Long,
    val status: DomainOccurrenceStatus,
    val isTrialEvent: Boolean,
    val linkedEventIds: List<String>,
)

data class DomainPlansCurrencyMetrics(
    val currency: String,
    val paidMonthlyEquivalentMinor: Long,
    val conditionalTrialTotalMinor: Long,
    val dueTodayMinor: Long,
    val overdueMinor: Long,
    val upcoming30dMinor: Long,
    val activePaidCount: Int,
    val activeTrialCount: Int,
)

data class DomainPlansSnapshot(
    val revision: Long,
    val metrics: List<DomainPlansCurrencyMetrics>,
    val overdue: List<DomainPlanRecord>,
    val dueToday: List<DomainPlanRecord>,
    val upcoming: List<DomainPlanRecord>,
    val inactive: List<DomainPlanRecord>,
)

data class DomainPlanDetailSnapshot(
    val revision: Long,
    val plan: DomainPlanRecord,
    val occurrences: List<DomainPlanOccurrence>,
    val lifecycleActions: List<String>,
)

data class CreatePlanRequest(
    val operationId: String,
    val name: String,
    val kind: DomainPlanKind,
    val scheduleKind: DomainPlanScheduleKind,
    val customIntervalDays: Int?,
    val currency: String,
    val amountInput: String,
    val myShareInput: String?,
    val isShared: Boolean,
    val payerMode: String,
    val autoRenewExpected: Boolean,
    val isTrial: Boolean,
    val trialEndDate: String?,
    val cutoffLocalTime: String?,
    val firstDueDate: String,
    val accountId: String?,
    val category: String,
    val note: String?,
    val reminderMode: DomainItemReminderMode,
    val reminderLeadDays: List<Int>,
    val createdAtEpochMs: Long,
)

data class UpdatePlanRequest(
    val operationId: String,
    val planId: String,
    val name: String,
    val amountInput: String,
    val myShareInput: String?,
    val nextDueDate: String,
    val cutoffLocalTime: String?,
    val accountId: String?,
    val category: String,
    val note: String?,
    val reminderMode: DomainItemReminderMode,
    val reminderLeadDays: List<Int>,
    val createdAtEpochMs: Long,
)

data class PlanLifecycleRequest(
    val operationId: String,
    val planId: String,
    val newStatus: DomainPlanStatus,
    val detail: String?,
    val createdAtEpochMs: Long,
)

data class SkipOccurrenceRequest(
    val operationId: String,
    val occurrenceId: String,
    val createdAtEpochMs: Long,
)

data class RecordPlanPaymentRequest(
    val operationId: String,
    val occurrenceId: String,
    val accountId: String,
    val amountInput: String,
    val effectiveDate: String,
    val note: String?,
    val createdAtEpochMs: Long,
)

data class LinkExpenseToOccurrenceRequest(
    val operationId: String,
    val occurrenceId: String,
    val eventId: String,
    val amountInput: String,
    val createdAtEpochMs: Long,
)

data class UnlinkPlanExpenseRequest(
    val operationId: String,
    val occurrenceId: String,
    val eventId: String,
    val createdAtEpochMs: Long,
)
