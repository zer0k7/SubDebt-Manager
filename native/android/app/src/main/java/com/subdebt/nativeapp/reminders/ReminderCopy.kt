package com.subdebt.nativeapp.reminders

import com.subdebt.nativeapp.data.DomainGroupedAlarmSlot
import com.subdebt.nativeapp.data.DomainPendingBudgetAlert
import com.subdebt.nativeapp.data.DomainPlannedReminder
import com.subdebt.nativeapp.data.DomainReminderChannel

object ReminderCopy {
    fun channelId(channel: DomainReminderChannel): String =
        when (channel) {
            DomainReminderChannel.BILLS_RECHARGES -> ReminderConstants.CHANNEL_BILLS
            DomainReminderChannel.SUBSCRIPTIONS_TRIALS -> ReminderConstants.CHANNEL_SUBSCRIPTIONS
            DomainReminderChannel.DEBTS_I_OWE -> ReminderConstants.CHANNEL_DEBTS_OWE
            DomainReminderChannel.CREDITS_OWED_TO_ME -> ReminderConstants.CHANNEL_CREDITS_OWED
            DomainReminderChannel.BUDGETS -> ReminderConstants.CHANNEL_BUDGETS
        }

    fun channelTitle(channel: DomainReminderChannel): String =
        when (channel) {
            DomainReminderChannel.BILLS_RECHARGES -> "Bills and recharges"
            DomainReminderChannel.SUBSCRIPTIONS_TRIALS -> "Subscriptions and trials"
            DomainReminderChannel.DEBTS_I_OWE -> "Money I owe"
            DomainReminderChannel.CREDITS_OWED_TO_ME -> "Money owed to me"
            DomainReminderChannel.BUDGETS -> "Budget alerts"
        }

    fun channelDescription(channel: DomainReminderChannel): String =
        when (channel) {
            DomainReminderChannel.BILLS_RECHARGES -> "Quiet reminders for upcoming bills and prepaid validity."
            DomainReminderChannel.SUBSCRIPTIONS_TRIALS -> "Advance alerts for renewals and ending free trials."
            DomainReminderChannel.DEBTS_I_OWE -> "Reminders for money you owe to others."
            DomainReminderChannel.CREDITS_OWED_TO_ME -> "Reminders for money others owe to you."
            DomainReminderChannel.BUDGETS -> "Single alerts when monthly or category budgets hit 80% or 100%."
        }

    fun slotContent(
        slot: DomainGroupedAlarmSlot,
        items: List<DomainPlannedReminder>,
    ): Pair<String, String> {
        if (items.size <= 1) {
            val single = items.firstOrNull()
            return if (single != null) single.title to single.privateBody else slot.summaryTitle to slot.summaryPrivateBody
        }
        val title =
            when (slot.channel) {
                DomainReminderChannel.BILLS_RECHARGES -> "${items.size} bills or recharges due"
                DomainReminderChannel.SUBSCRIPTIONS_TRIALS -> "${items.size} renewals upcoming"
                DomainReminderChannel.DEBTS_I_OWE -> "${items.size} payments you owe due"
                DomainReminderChannel.CREDITS_OWED_TO_ME -> "${items.size} collections due"
                DomainReminderChannel.BUDGETS -> "${items.size} budget alerts"
            }
        return title to "Open SubDebt to review due items."
    }

    fun budgetAlertContent(alert: DomainPendingBudgetAlert): Pair<String, String> {
        val scope = if (alert.isMonthlyOverall) "Monthly budget" else "${alert.category} budget"
        val title = if (alert.stage >= 100) "$scope reached 100%" else "$scope reached 80%"
        return title to "Open Activity in SubDebt to review counted spending."
    }

    fun privatePreview(): Pair<String, String> = "Upcoming payment reminder" to "Amounts stay hidden on your lock screen by default."
}
