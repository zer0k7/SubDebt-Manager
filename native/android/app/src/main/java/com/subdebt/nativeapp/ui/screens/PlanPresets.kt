package com.subdebt.nativeapp.ui.screens

import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.state.PlanFormState

data class PlanPreset(
    val id: String,
    val label: String,
    val name: String,
    val kind: DomainPlanKind,
    val scheduleKind: DomainPlanScheduleKind,
    val customIntervalDays: String,
    val amountInput: String,
    val category: String,
    val isTrial: Boolean = false,
    val reminderMode: DomainItemReminderMode = DomainItemReminderMode.DEFAULT,
    val reminderLeadDays: String = "1",
    val autoRenewExpected: Boolean = true,
)

object PlanPresets {
    val common: List<PlanPreset> =
        listOf(
            PlanPreset(
                id = "jio_28d",
                label = "Jio 28d",
                name = "Jio Recharge",
                kind = DomainPlanKind.RECHARGE,
                scheduleKind = DomainPlanScheduleKind.CUSTOM_DAYS,
                customIntervalDays = "28",
                amountInput = "299",
                category = "Recharges",
                reminderMode = DomainItemReminderMode.ADVANCE,
                reminderLeadDays = "2,0",
                autoRenewExpected = false,
            ),
            PlanPreset(
                id = "broadband",
                label = "Broadband",
                name = "Broadband",
                kind = DomainPlanKind.BILL,
                scheduleKind = DomainPlanScheduleKind.MONTHLY,
                customIntervalDays = "30",
                amountInput = "799",
                category = "Utilities",
                reminderMode = DomainItemReminderMode.ADVANCE,
                reminderLeadDays = "3,0",
            ),
            PlanPreset(
                id = "netflix",
                label = "Netflix",
                name = "Netflix",
                kind = DomainPlanKind.SUBSCRIPTION,
                scheduleKind = DomainPlanScheduleKind.MONTHLY,
                customIntervalDays = "30",
                amountInput = "649",
                category = "Entertainment",
            ),
            PlanPreset(
                id = "spotify",
                label = "Spotify",
                name = "Spotify",
                kind = DomainPlanKind.SUBSCRIPTION,
                scheduleKind = DomainPlanScheduleKind.MONTHLY,
                customIntervalDays = "30",
                amountInput = "119",
                category = "Entertainment",
            ),
            PlanPreset(
                id = "electricity",
                label = "Electricity",
                name = "Electricity Bill",
                kind = DomainPlanKind.BILL,
                scheduleKind = DomainPlanScheduleKind.MONTHLY,
                customIntervalDays = "30",
                amountInput = "1500",
                category = "Utilities",
                reminderMode = DomainItemReminderMode.ADVANCE,
                reminderLeadDays = "3,1,0",
                autoRenewExpected = false,
            ),
            PlanPreset(
                id = "rent",
                label = "Rent",
                name = "House Rent",
                kind = DomainPlanKind.BILL,
                scheduleKind = DomainPlanScheduleKind.MONTHLY,
                customIntervalDays = "30",
                amountInput = "12000",
                category = "Housing",
                reminderMode = DomainItemReminderMode.ADVANCE,
                reminderLeadDays = "3,0",
                autoRenewExpected = false,
            ),
            PlanPreset(
                id = "free_trial",
                label = "Free Trial",
                name = "Free Trial",
                kind = DomainPlanKind.TRIAL,
                scheduleKind = DomainPlanScheduleKind.MONTHLY,
                customIntervalDays = "30",
                amountInput = "0",
                category = "Subscriptions",
                isTrial = true,
                reminderMode = DomainItemReminderMode.ADVANCE,
                reminderLeadDays = "2,1,0",
                autoRenewExpected = true,
            ),
        )

    fun applyTo(
        current: PlanFormState,
        preset: PlanPreset,
    ): PlanFormState =
        current.copy(
            name = preset.name,
            kind = preset.kind,
            scheduleKind = preset.scheduleKind,
            customIntervalDays = preset.customIntervalDays,
            amountInput = preset.amountInput,
            category = preset.category,
            isTrial = preset.isTrial,
            reminderMode = preset.reminderMode,
            reminderLeadDaysInput = preset.reminderLeadDays,
            autoRenewExpected = preset.autoRenewExpected,
            errorMessage = null,
        )
}
