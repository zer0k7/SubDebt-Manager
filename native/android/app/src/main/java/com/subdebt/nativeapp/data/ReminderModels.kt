package com.subdebt.nativeapp.data

enum class DomainReminderChannel(
    val id: String,
    val label: String,
) {
    BILLS_RECHARGES("bills_recharges", "Bills & recharges"),
    SUBSCRIPTIONS_TRIALS("subscriptions_trials", "Subscriptions & trials"),
    DEBTS_I_OWE("debts_i_owe", "Money I owe"),
    CREDITS_OWED_TO_ME("credits_owed_to_me", "Money owed to me"),
    BUDGETS("budgets", "Budgets"),
}

data class DomainReminderPreferences(
    val masterEnabled: Boolean = true,
    val billsRechargesEnabled: Boolean = true,
    val subscriptionsTrialsEnabled: Boolean = true,
    val debtsIOweEnabled: Boolean = true,
    val creditsOwedToMeEnabled: Boolean = true,
    val monthlyBudgetEnabled: Boolean = true,
    val categoryBudgetEnabled: Boolean = true,
    val preferredHour: Int = 9,
    val preferredMinute: Int = 0,
    val timezoneId: String = "Asia/Kolkata",
    val generation: Long = 1L,
    val updatedAtEpochMs: Long = 0L,
)

data class UpdateReminderPreferencesRequest(
    val masterEnabled: Boolean,
    val billsRechargesEnabled: Boolean,
    val subscriptionsTrialsEnabled: Boolean,
    val debtsIOweEnabled: Boolean,
    val creditsOwedToMeEnabled: Boolean,
    val monthlyBudgetEnabled: Boolean,
    val categoryBudgetEnabled: Boolean,
    val preferredHour: Int,
    val preferredMinute: Int,
    val timezoneId: String,
    val updatedAtEpochMs: Long,
)

data class DomainPlannedReminder(
    val logicalKey: String,
    val channel: DomainReminderChannel,
    val fireAtEpochMs: Long,
    val fireDate: String,
    val dueDate: String,
    val itemId: String,
    val occurrenceId: String?,
    val stage: String,
    val title: String,
    val privateBody: String,
    val amountMinor: Long,
    val currency: String,
    val generation: Long,
    val routeKind: String,
)

data class DomainGroupedAlarmSlot(
    val slotKey: String,
    val channel: DomainReminderChannel,
    val fireAtEpochMs: Long,
    val generation: Long,
    val itemCount: Int,
    val logicalKeys: List<String>,
    val summaryTitle: String,
    val summaryPrivateBody: String,
    val primaryRouteKind: String,
    val primaryItemId: String,
)

data class DomainReminderRegistryEntry(
    val logicalKey: String,
    val channel: DomainReminderChannel,
    val fireAtEpochMs: Long,
    val generation: Long,
    val isScheduled: Boolean,
    val lastError: String?,
)

data class DomainPendingBudgetAlert(
    val logicalKey: String,
    val currency: String,
    val monthKey: String,
    val category: String,
    val isMonthlyOverall: Boolean,
    val stage: Int,
    val percentUsed: Int,
    val netSpentMinor: Long,
    val capMinor: Long,
)

data class DomainReminderPlanSnapshot(
    val revision: Long,
    val generation: Long,
    val preferences: DomainReminderPreferences,
    val items: List<DomainPlannedReminder>,
    val groupedSlots: List<DomainGroupedAlarmSlot>,
    val registry: List<DomainReminderRegistryEntry>,
    val pendingBudgetAlerts: List<DomainPendingBudgetAlert>,
)

data class DomainDeliveryEligibility(
    val allowed: Boolean,
    val reason: String,
    val currentGeneration: Long,
    val item: DomainPlannedReminder?,
    val activeGroupCount: Int,
)

data class NotificationTapRoute(
    val routeKind: String,
    val itemId: String?,
)
