package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainPlanDetailSnapshot
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.data.DomainPlannedReminder
import com.subdebt.nativeapp.data.DomainPlansSnapshot
import com.subdebt.nativeapp.data.DomainReminderPreferences
import com.subdebt.nativeapp.data.DomainReminderRegistryEntry
import com.subdebt.nativeapp.data.OperationIds

data class PlansUiState(
    val isLoading: Boolean = true,
    val snapshot: DomainPlansSnapshot? = null,
    val searchQuery: String = "",
    val errorMessage: String? = null,
)

data class PlanFormState(
    val isOpen: Boolean = false,
    val editingPlanId: String? = null,
    val name: String = "",
    val kind: DomainPlanKind = DomainPlanKind.SUBSCRIPTION,
    val scheduleKind: DomainPlanScheduleKind = DomainPlanScheduleKind.MONTHLY,
    val customIntervalDays: String = "28",
    val amountInput: String = "",
    val myShareInput: String = "",
    val isShared: Boolean = false,
    val payerMode: String = "self",
    val autoRenewExpected: Boolean = true,
    val isTrial: Boolean = false,
    val firstDueDate: String = "",
    val cutoffLocalTime: String = "",
    val accountId: String? = null,
    val category: String = "Subscriptions",
    val note: String = "",
    val reminderMode: DomainItemReminderMode = DomainItemReminderMode.DEFAULT,
    val reminderLeadDaysInput: String = "1",
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class PlanDetailSheetState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val detail: DomainPlanDetailSnapshot? = null,
    val payAmountInput: String = "",
    val payAccountId: String = "",
    val payEffectiveDate: String = "",
    val payNote: String = "",
    val payOperationId: String = OperationIds.generate(),
    val linkEventIdInput: String = "",
    val linkAmountInput: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class RemindersUiState(
    val isLoading: Boolean = false,
    val preferences: DomainReminderPreferences = DomainReminderPreferences(),
    val upcoming: List<DomainPlannedReminder> = emptyList(),
    val registry: List<DomainReminderRegistryEntry> = emptyList(),
    val notificationsAllowed: Boolean = true,
    val mutedChannels: List<String> = emptyList(),
    val lastSyncSummary: String? = null,
    val testReminderActive: Boolean = false,
    val errorMessage: String? = null,
)
