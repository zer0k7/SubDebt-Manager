package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.CreatePlanRequest
import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.LinkExpenseToOccurrenceRequest
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.PlanLifecycleRequest
import com.subdebt.nativeapp.data.RecordPlanPaymentRequest
import com.subdebt.nativeapp.data.SkipOccurrenceRequest
import com.subdebt.nativeapp.data.UnlinkPlanExpenseRequest
import com.subdebt.nativeapp.data.UpdatePlanRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PlansController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
    private val onRemindersChanged: () -> Unit,
) {
    fun refreshPlans() {
        scope.launch {
            repository.loadPlans(todayProvider()).fold(
                onSuccess = { snap ->
                    uiState.update { it.copy(plans = it.plans.copy(isLoading = false, snapshot = snap, errorMessage = null)) }
                },
                onFailure = { err ->
                    uiState.update { it.copy(plans = it.plans.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun onPlansSearchChanged(query: String) {
        uiState.update { it.copy(plans = it.plans.copy(searchQuery = query)) }
    }

    fun openPlanDetail(planId: String) {
        val defaultAcc =
            uiState.value.accounts.accounts
                .firstOrNull { !it.isArchived }
                ?.id
                .orEmpty()
        uiState.update {
            it.copy(
                planDetail =
                    PlanDetailSheetState(
                        isOpen = true,
                        isLoading = true,
                        payAccountId = defaultAcc,
                        payEffectiveDate = todayProvider(),
                        payOperationId = OperationIds.generate(),
                    ),
            )
        }
        scope.launch {
            repository.loadPlanDetail(planId, todayProvider()).fold(
                onSuccess = { det ->
                    val rem = det.plan.remainingDueMinor
                    uiState.update {
                        it.copy(
                            planDetail =
                                it.planDetail.copy(
                                    isLoading = false,
                                    detail = det,
                                    payAmountInput = if (rem > 0) formatEditableAmount(rem, det.plan.currency) else "",
                                    payAccountId = det.plan.accountId ?: defaultAcc,
                                    errorMessage = null,
                                ),
                        )
                    }
                },
                onFailure = { err ->
                    uiState.update { it.copy(planDetail = it.planDetail.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun dismissPlanDetail() {
        uiState.update { it.copy(planDetail = PlanDetailSheetState()) }
    }

    fun onPlanDetailChanged(transform: (PlanDetailSheetState) -> PlanDetailSheetState) {
        uiState.update {
            it.copy(planDetail = transform(it.planDetail).copy(errorMessage = null, payOperationId = OperationIds.generate()))
        }
    }

    fun openNewPlanSheet(preset: DomainPlanKind? = null) {
        val today = todayProvider()
        val defaultAcc =
            uiState.value.accounts.accounts
                .firstOrNull { !it.isArchived }
                ?.id
        val state =
            when (preset) {
                DomainPlanKind.RECHARGE ->
                    PlanFormState(
                        isOpen = true,
                        kind = DomainPlanKind.RECHARGE,
                        scheduleKind = DomainPlanScheduleKind.CUSTOM_DAYS,
                        customIntervalDays = "28",
                        category = "Recharge",
                        firstDueDate = today,
                        accountId = defaultAcc,
                        reminderMode = DomainItemReminderMode.BOTH,
                        reminderLeadDaysInput = "1",
                    )
                DomainPlanKind.BILL ->
                    PlanFormState(
                        isOpen = true,
                        kind = DomainPlanKind.BILL,
                        scheduleKind = DomainPlanScheduleKind.ONE_OFF,
                        category = "Bills",
                        firstDueDate = today,
                        accountId = defaultAcc,
                        reminderMode = DomainItemReminderMode.BOTH,
                        reminderLeadDaysInput = "1",
                    )
                DomainPlanKind.TRIAL ->
                    PlanFormState(
                        isOpen = true,
                        kind = DomainPlanKind.TRIAL,
                        scheduleKind = DomainPlanScheduleKind.YEARLY,
                        isTrial = true,
                        category = "Subscriptions",
                        firstDueDate = today,
                        accountId = defaultAcc,
                        reminderMode = DomainItemReminderMode.ADVANCE,
                        reminderLeadDaysInput = "1",
                    )
                else ->
                    PlanFormState(
                        isOpen = true,
                        kind = DomainPlanKind.SUBSCRIPTION,
                        scheduleKind = DomainPlanScheduleKind.MONTHLY,
                        category = "Subscriptions",
                        firstDueDate = today,
                        accountId = defaultAcc,
                        reminderMode = DomainItemReminderMode.ADVANCE,
                        reminderLeadDaysInput = "1",
                    )
            }
        uiState.update { it.copy(showQuickAddChooser = false, planForm = state.copy(operationId = OperationIds.generate())) }
    }

    fun openEditPlanSheet(plan: DomainPlanRecord) {
        uiState.update {
            it.copy(
                planDetail = PlanDetailSheetState(),
                planForm =
                    PlanFormState(
                        isOpen = true,
                        editingPlanId = plan.id,
                        name = plan.name,
                        kind = plan.kind,
                        scheduleKind = plan.scheduleKind,
                        customIntervalDays = (plan.customIntervalDays ?: 28).toString(),
                        amountInput = formatEditableAmount(plan.amountMinor, plan.currency),
                        myShareInput = formatEditableAmount(plan.myShareMinor, plan.currency),
                        isShared = plan.isShared,
                        payerMode = plan.payerMode,
                        autoRenewExpected = plan.autoRenewExpected,
                        isTrial = plan.isTrial,
                        firstDueDate = plan.nextDueDate,
                        cutoffLocalTime = plan.cutoffLocalTime.orEmpty(),
                        accountId = plan.accountId,
                        category = plan.category,
                        note = plan.note.orEmpty(),
                        reminderMode = plan.reminderMode,
                        reminderLeadDaysInput = plan.reminderLeadDays.joinToString(",").ifBlank { "1" },
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun dismissPlanForm() {
        uiState.update { it.copy(planForm = PlanFormState()) }
    }

    fun onPlanFormChanged(transform: (PlanFormState) -> PlanFormState) {
        uiState.update { it.copy(planForm = transform(it.planForm).copy(errorMessage = null, operationId = OperationIds.generate())) }
    }

    fun submitPlanForm() {
        val f = uiState.value.planForm
        if (f.isSubmitting) return
        val leadDays =
            f.reminderLeadDaysInput
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it >= 0 }
        scope.launch {
            uiState.update { it.copy(planForm = it.planForm.copy(isSubmitting = true, errorMessage = null)) }
            val result =
                if (f.editingPlanId == null) {
                    repository.createPlan(
                        CreatePlanRequest(
                            f.operationId,
                            f.name,
                            f.kind,
                            f.scheduleKind,
                            if (f.scheduleKind == DomainPlanScheduleKind.CUSTOM_DAYS) f.customIntervalDays.toIntOrNull() else null,
                            DEFAULT_CURRENCY,
                            f.amountInput,
                            f.myShareInput.takeIf { f.isShared && it.isNotBlank() },
                            f.isShared,
                            f.payerMode,
                            f.autoRenewExpected,
                            f.isTrial,
                            if (f.isTrial) f.firstDueDate else null,
                            f.cutoffLocalTime.takeIf { it.isNotBlank() },
                            f.firstDueDate.ifBlank { todayProvider() },
                            f.accountId,
                            f.category.ifBlank { "Bills" },
                            f.note.takeIf { it.isNotBlank() },
                            f.reminderMode,
                            leadDays,
                            nowProvider(),
                        ),
                    )
                } else {
                    repository.updatePlan(
                        UpdatePlanRequest(
                            f.operationId,
                            f.editingPlanId,
                            f.name,
                            f.amountInput,
                            f.myShareInput.takeIf { f.isShared && it.isNotBlank() },
                            f.firstDueDate.ifBlank { todayProvider() },
                            f.cutoffLocalTime.takeIf { it.isNotBlank() },
                            f.accountId,
                            f.category.ifBlank { "Bills" },
                            f.note.takeIf { it.isNotBlank() },
                            f.reminderMode,
                            leadDays,
                            nowProvider(),
                        ),
                    )
                }
            result.fold(
                onSuccess = {
                    uiState.update { it.copy(planForm = PlanFormState(), bannerMessage = "Plan saved.") }
                    refreshPlans()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(planForm = it.planForm.copy(isSubmitting = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun setPlanStatus(
        planId: String,
        status: DomainPlanStatus,
    ) {
        scope.launch {
            repository.setPlanStatus(PlanLifecycleRequest(OperationIds.generate(), planId, status, null, nowProvider())).fold(
                onSuccess = {
                    uiState.update { it.copy(planDetail = PlanDetailSheetState(), bannerMessage = "Plan ${status.label.lowercase()}.") }
                    refreshPlans()
                    onRemindersChanged()
                },
                onFailure = { err -> uiState.update { it.copy(bannerMessage = err.toUserMessage()) } },
            )
        }
    }

    fun skipOccurrence(
        occurrenceId: String,
        planId: String,
    ) {
        scope.launch {
            repository.skipPlanOccurrence(SkipOccurrenceRequest(OperationIds.generate(), occurrenceId, nowProvider())).fold(
                onSuccess = {
                    uiState.update { it.copy(bannerMessage = "Occurrence skipped.") }
                    refreshPlans()
                    openPlanDetail(planId)
                    onRemindersChanged()
                },
                onFailure = { err -> uiState.update { it.copy(planDetail = it.planDetail.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }

    fun submitPlanPayment() {
        val d = uiState.value.planDetail
        val occId = d.detail?.plan?.activeOccurrenceId ?: return
        val planId = d.detail.plan.id
        if (d.isSubmitting) return
        if (d.payAccountId.isBlank()) {
            uiState.update { it.copy(planDetail = it.planDetail.copy(errorMessage = "Select an account to pay from.")) }
            return
        }
        scope.launch {
            uiState.update { it.copy(planDetail = it.planDetail.copy(isSubmitting = true, errorMessage = null)) }
            repository
                .recordPlanPayment(
                    RecordPlanPaymentRequest(
                        d.payOperationId,
                        occId,
                        d.payAccountId,
                        d.payAmountInput,
                        d.payEffectiveDate.ifBlank {
                            todayProvider()
                        },
                        d.payNote.takeIf { it.isNotBlank() },
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update { it.copy(planDetail = PlanDetailSheetState(), bannerMessage = "Payment recorded.") }
                        onDataChanged()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                planDetail = it.planDetail.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                            )
                        }
                    },
                )
        }
    }

    fun linkExistingExpense(
        occurrenceId: String,
        planId: String,
    ) {
        val d = uiState.value.planDetail
        if (d.linkEventIdInput.isBlank()) return
        scope.launch {
            repository
                .linkExpenseToOccurrence(
                    LinkExpenseToOccurrenceRequest(
                        OperationIds.generate(),
                        occurrenceId,
                        d.linkEventIdInput.trim(),
                        d.linkAmountInput.ifBlank {
                            d.payAmountInput
                        },
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update { it.copy(bannerMessage = "Existing expense linked without creating a second debit.") }
                        openPlanDetail(planId)
                        refreshPlans()
                        onRemindersChanged()
                    },
                    onFailure = { err -> uiState.update { it.copy(planDetail = it.planDetail.copy(errorMessage = err.toUserMessage())) } },
                )
        }
    }

    fun unlinkExpense(
        occurrenceId: String,
        eventId: String,
        planId: String,
    ) {
        scope.launch {
            repository.unlinkPlanExpense(UnlinkPlanExpenseRequest(OperationIds.generate(), occurrenceId, eventId, nowProvider())).fold(
                onSuccess = {
                    uiState.update { it.copy(bannerMessage = "Unlinked. Original expense preserved.") }
                    openPlanDetail(planId)
                    refreshPlans()
                    onRemindersChanged()
                },
                onFailure = { err -> uiState.update { it.copy(planDetail = it.planDetail.copy(errorMessage = err.toUserMessage())) } },
            )
        }
    }
}
