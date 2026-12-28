package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.DomainReminderChannel
import com.subdebt.nativeapp.data.DomainReminderPreferences
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.UpdateReminderPreferencesRequest
import com.subdebt.nativeapp.reminders.ReminderCopy
import com.subdebt.nativeapp.reminders.ReminderNotifierPort
import com.subdebt.nativeapp.reminders.ReminderReconciler
import com.subdebt.nativeapp.reminders.ReminderSchedulerPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

class RemindersController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val reconciler: ReminderReconciler? = null,
    private val scheduler: ReminderSchedulerPort? = null,
    private val notifier: ReminderNotifierPort? = null,
) {
    fun openRemindersSheet() {
        uiState.update { it.copy(showRemindersSheet = true, showCustomizeSheet = false) }
        refreshReminders()
    }

    fun dismissRemindersSheet() {
        uiState.update { it.copy(showRemindersSheet = false) }
    }

    fun refreshReminders() {
        scope.launch {
            uiState.update { it.copy(reminders = it.reminders.copy(isLoading = true, errorMessage = null)) }
            val tz = ZoneId.systemDefault().id
            repository.planReminders(nowProvider(), todayProvider(), tz).fold(
                onSuccess = { snap ->
                    val allowed = scheduler?.canPostNotifications() ?: true
                    val muted =
                        DomainReminderChannel.entries
                            .filter { scheduler?.isChannelMuted(ReminderCopy.channelId(it)) == true }
                            .map { it.label }
                    uiState.update {
                        it.copy(
                            reminders =
                                it.reminders.copy(
                                    isLoading = false,
                                    preferences = snap.preferences,
                                    upcoming = snap.items,
                                    registry = snap.registry,
                                    notificationsAllowed = allowed,
                                    mutedChannels = muted,
                                    errorMessage = null,
                                ),
                        )
                    }
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(reminders = it.reminders.copy(isLoading = false, errorMessage = err.toUserMessage()))
                    }
                },
            )
        }
    }

    fun updatePreferences(transform: (DomainReminderPreferences) -> DomainReminderPreferences) {
        val current = uiState.value.reminders.preferences
        val next = transform(current)
        scope.launch {
            repository
                .updateReminderPreferences(
                    UpdateReminderPreferencesRequest(
                        next.masterEnabled,
                        next.billsRechargesEnabled,
                        next.subscriptionsTrialsEnabled,
                        next.debtsIOweEnabled,
                        next.creditsOwedToMeEnabled,
                        next.monthlyBudgetEnabled,
                        next.categoryBudgetEnabled,
                        next.preferredHour,
                        next.preferredMinute,
                        ZoneId.systemDefault().id,
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = { updated ->
                        uiState.update { it.copy(reminders = it.reminders.copy(preferences = updated, errorMessage = null)) }
                        triggerReconcile(forceReregister = false)
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(reminders = it.reminders.copy(errorMessage = err.toUserMessage())) }
                    },
                )
        }
    }

    fun triggerReconcile(forceReregister: Boolean = false) {
        val r = reconciler ?: return
        scope.launch {
            r.reconcile(forceReregister).fold(
                onSuccess = { res ->
                    val summary =
                        "Scheduled ${res.scheduledCount}, cleared ${res.cancelledCount}" +
                            if (res.failedCount > 0) ", ${res.failedCount} failed" else ""
                    uiState.update { it.copy(reminders = it.reminders.copy(lastSyncSummary = summary)) }
                    refreshReminders()
                },
                onFailure = { err ->
                    uiState.update { it.copy(reminders = it.reminders.copy(errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun sendTestReminder() {
        val ok = notifier?.postTestReminder() ?: false
        uiState.update {
            it.copy(
                reminders =
                    it.reminders.copy(
                        testReminderActive = ok,
                        lastSyncSummary = if (ok) "Test reminder posted locally." else "Notifications blocked by phone settings.",
                    ),
            )
        }
    }

    fun cancelTestReminder() {
        notifier?.dismissTestReminder()
        uiState.update { it.copy(reminders = it.reminders.copy(testReminderActive = false, lastSyncSummary = "Test reminder cleared.")) }
    }
}
