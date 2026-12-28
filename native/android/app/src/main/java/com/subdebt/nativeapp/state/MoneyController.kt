package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.ClearBudgetRequest
import com.subdebt.nativeapp.data.DomainCategorySplitInput
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainSharedParticipantInput
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.RecordAdjustmentRequest
import com.subdebt.nativeapp.data.RecordExpenseRequest
import com.subdebt.nativeapp.data.RecordIncomeRequest
import com.subdebt.nativeapp.data.RecordRefundRequest
import com.subdebt.nativeapp.data.RecordSharedBillRequest
import com.subdebt.nativeapp.data.RecordTransferRequest
import com.subdebt.nativeapp.data.ReverseFinancialEventRequest
import com.subdebt.nativeapp.data.SetBudgetRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MoneyController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
    private val onRemindersChanged: () -> Unit
) {
    fun refreshOverview() {
        val today = todayProvider()
        scope.launch {
            repository.loadOverview(DEFAULT_CURRENCY, today.take(7), today).fold(
                onSuccess = { snap -> uiState.update { it.copy(overview = it.overview.copy(isLoading = false, snapshot = snap, errorMessage = null)) } },
                onFailure = { err -> uiState.update { it.copy(overview = it.overview.copy(isLoading = false, errorMessage = err.toUserMessage())) } }
            )
        }
    }

    fun refreshActivity(append: Boolean = false) {
        val current = uiState.value.activity
        val filter = if (current.filter.monthKey.isBlank()) current.filter.copy(monthKey = todayProvider().take(7)) else current.filter
        val offset = if (append && current.snapshot != null) current.snapshot.events.size else 0
        scope.launch {
            repository.loadActivity(filter, offset = offset).fold(
                onSuccess = { snap ->
                    val merged = if (append && current.snapshot != null) snap.copy(events = current.snapshot.events + snap.events) else snap
                    uiState.update { it.copy(activity = it.activity.copy(isLoading = false, filter = filter, snapshot = merged, errorMessage = null)) }
                },
                onFailure = { err -> uiState.update { it.copy(activity = it.activity.copy(isLoading = false, errorMessage = err.toUserMessage())) } }
            )
        }
    }

    fun updateActivityFilter(transform: (ActivityFilter) -> ActivityFilter) {
        uiState.update { it.copy(activity = it.activity.copy(filter = transform(it.activity.filter))) }
        refreshActivity()
    }

    fun drillDownBudgetCategory(category: String?) {
        uiState.update {
            it.copy(
                activeDestination = AppDestination.ACTIVITY,
                activity = it.activity.copy(
                    filter = it.activity.filter.copy(
                        monthKey = it.activity.filter.monthKey.ifBlank { todayProvider().take(7) },
                        category = category
                    )
                )
            )
        }
        refreshActivity()
    }

    fun resetActivityFilter() {
        uiState.update { it.copy(activity = it.activity.copy(filter = ActivityFilter(monthKey = todayProvider().take(7)))) }
        refreshActivity()
    }

    fun openMoneyEventSheet(initialTab: MoneyEntryTab = MoneyEntryTab.EXPENSE, presetAccountId: String? = null) {
        val active = uiState.value.accounts.accounts.filter { !it.isArchived }
        val first = presetAccountId ?: active.firstOrNull()?.id.orEmpty()
        val second = active.firstOrNull { it.id != first }?.id.orEmpty()
        uiState.update {
            it.copy(
                showQuickAddChooser = false,
                moneyEventForm = MoneyEventFormState(
                    isOpen = true, activeTab = initialTab, accountId = first, toAccountId = second,
                    category = if (initialTab == MoneyEntryTab.INCOME) "Salary" else "General",
                    effectiveDate = todayProvider(), operationId = OperationIds.generate()
                )
            )
        }
    }

    fun dismissMoneyEventSheet() {
        uiState.update { it.copy(moneyEventForm = MoneyEventFormState()) }
    }

    fun onMoneyEventFormChanged(transform: (MoneyEventFormState) -> MoneyEventFormState) {
        uiState.update { it.copy(moneyEventForm = transform(it.moneyEventForm).copy(errorMessage = null, operationId = OperationIds.generate())) }
    }

    fun previewEvenSplit() {
        val form = uiState.value.moneyEventForm
        val count = form.selectedParticipantIds.size + 1
        if (form.amountInput.isBlank() || count < 2) return
        scope.launch {
            repository.previewSplit(form.amountInput, DEFAULT_CURRENCY, count).onSuccess { preview ->
                val userShare = formatEditableAmount(preview.sharesMinor.first(), DEFAULT_CURRENCY)
                val partMap = mutableMapOf<String, String>()
                form.selectedParticipantIds.forEachIndexed { idx, pid ->
                    partMap[pid] = formatEditableAmount(preview.sharesMinor.getOrElse(idx + 1) { preview.sharesMinor.last() }, DEFAULT_CURRENCY)
                }
                uiState.update {
                    it.copy(moneyEventForm = it.moneyEventForm.copy(userShareInput = userShare, participantAmounts = partMap, evenSplitPreview = preview, errorMessage = null, operationId = OperationIds.generate()))
                }
            }.onFailure { err ->
                uiState.update { it.copy(moneyEventForm = it.moneyEventForm.copy(errorMessage = err.toUserMessage())) }
            }
        }
    }

    fun toggleSharedBillParticipant(personId: String) {
        uiState.update {
            val cur = it.moneyEventForm.selectedParticipantIds
            it.copy(moneyEventForm = it.moneyEventForm.copy(selectedParticipantIds = if (personId in cur) cur - personId else cur + personId, evenSplitPreview = null, errorMessage = null, operationId = OperationIds.generate()))
        }
    }

    fun submitMoneyEvent() {
        val form = uiState.value.moneyEventForm
        if (form.isSubmitting) return
        if (form.accountId.isBlank()) {
            uiState.update { it.copy(moneyEventForm = it.moneyEventForm.copy(errorMessage = "Create or select an account first.")) }
            return
        }
        val date = form.effectiveDate.ifBlank { todayProvider() }
        val ts = nowProvider()
        scope.launch {
            uiState.update { it.copy(moneyEventForm = it.moneyEventForm.copy(isSubmitting = true, errorMessage = null)) }
            val result = when (form.activeTab) {
                MoneyEntryTab.INCOME -> repository.recordIncome(RecordIncomeRequest(form.operationId, form.accountId, DEFAULT_CURRENCY, form.amountInput, date, form.category, form.note.takeIf { it.isNotBlank() }, ts))
                MoneyEntryTab.EXPENSE -> {
                    val splits = if (form.enableCategorySplit) listOf(DomainCategorySplitInput(form.category, form.firstSplitAmount), DomainCategorySplitInput(form.secondSplitCategory, form.secondSplitAmount)) else emptyList()
                    repository.recordExpense(RecordExpenseRequest(form.operationId, form.accountId, DEFAULT_CURRENCY, form.amountInput, date, form.category, form.note.takeIf { it.isNotBlank() }, splits, ts))
                }
                MoneyEntryTab.TRANSFER -> repository.recordTransfer(RecordTransferRequest(form.operationId, form.accountId, form.toAccountId, DEFAULT_CURRENCY, form.amountInput, form.feeInput.takeIf { it.isNotBlank() }, date, form.note.takeIf { it.isNotBlank() }, ts))
                MoneyEntryTab.ADJUSTMENT -> repository.recordAdjustment(RecordAdjustmentRequest(form.operationId, form.accountId, DEFAULT_CURRENCY, form.adjustmentDirection, form.amountInput, date, form.note.takeIf { it.isNotBlank() }, ts))
                MoneyEntryTab.SHARED_BILL -> repository.recordSharedBill(
                    RecordSharedBillRequest(
                        form.operationId, form.accountId, DEFAULT_CURRENCY, form.amountInput,
                        form.userShareInput.ifBlank { "0" }, date, form.category,
                        form.note.takeIf { it.isNotBlank() },
                        form.selectedParticipantIds.map { pid -> DomainSharedParticipantInput(pid, form.participantAmounts[pid].orEmpty()) },
                        ts
                    )
                )
            }
            result.fold(
                onSuccess = {
                    uiState.update { it.copy(moneyEventForm = MoneyEventFormState(), bannerMessage = "Saved.") }
                    onDataChanged()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(moneyEventForm = it.moneyEventForm.copy(isSubmitting = false, errorMessage = err.toUserMessage())) }
                }
            )
        }
    }

    fun openEventDetail(event: DomainFinancialEvent) {
        uiState.update { it.copy(eventDetail = EventDetailSheetState(isOpen = true, event = event)) }
    }

    fun dismissEventDetail() {
        uiState.update { it.copy(eventDetail = EventDetailSheetState()) }
    }

    fun onEventReverseReasonChanged(reason: String) {
        uiState.update { it.copy(eventDetail = it.eventDetail.copy(reverseReason = reason)) }
    }

    fun requestConfirmEventReverse(show: Boolean) {
        uiState.update { it.copy(eventDetail = it.eventDetail.copy(showConfirmReverse = show)) }
    }

    fun confirmReverseFinancialEvent() {
        val state = uiState.value.eventDetail
        val ev = state.event ?: return
        if (state.isSubmitting) return
        scope.launch {
            uiState.update { it.copy(eventDetail = it.eventDetail.copy(isSubmitting = true, showConfirmReverse = false, errorMessage = null)) }
            repository.reverseFinancialEvent(ReverseFinancialEventRequest(OperationIds.generate(), ev.id, state.reverseReason.takeIf { it.isNotBlank() }, nowProvider())).fold(
                onSuccess = {
                    uiState.update { it.copy(eventDetail = EventDetailSheetState(), bannerMessage = "Entry reversed. Audit trail preserved.") }
                    onDataChanged()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(eventDetail = it.eventDetail.copy(isSubmitting = false, errorMessage = err.toUserMessage())) }
                }
            )
        }
    }

    fun openRefundSheet(event: DomainFinancialEvent) {
        val defaultAcc = event.primaryAccountId ?: uiState.value.accounts.accounts.firstOrNull { !it.isArchived }?.id.orEmpty()
        val initialCats = event.refundableCategories.associate { it.category to "" }
        uiState.update {
            it.copy(
                eventDetail = EventDetailSheetState(),
                refundForm = RefundFormState(
                    isOpen = true, originalEvent = event, targetAccountId = defaultAcc,
                    amountInput = formatEditableAmount(event.refundableMinor, event.currency),
                    effectiveDate = todayProvider(), categoryAllocations = initialCats,
                    operationId = OperationIds.generate()
                )
            )
        }
    }

    fun dismissRefundSheet() {
        uiState.update { it.copy(refundForm = RefundFormState()) }
    }

    fun onRefundFormChanged(transform: (RefundFormState) -> RefundFormState) {
        uiState.update { it.copy(refundForm = transform(it.refundForm).copy(errorMessage = null, operationId = OperationIds.generate())) }
    }

    fun submitRefund() {
        val form = uiState.value.refundForm
        val orig = form.originalEvent ?: return
        if (form.isSubmitting) return
        val catAllocs = form.categoryAllocations.entries
            .filter { it.value.isNotBlank() && it.value.trim() != "0" }
            .map { DomainCategorySplitInput(it.key, it.value.trim()) }
        scope.launch {
            uiState.update { it.copy(refundForm = it.refundForm.copy(isSubmitting = true, errorMessage = null)) }
            repository.recordRefund(
                RecordRefundRequest(
                    form.operationId, orig.id, form.targetAccountId, form.amountInput,
                    form.effectiveDate.ifBlank { todayProvider() }, form.note.takeIf { it.isNotBlank() },
                    catAllocs, nowProvider()
                )
            ).fold(
                onSuccess = {
                    uiState.update { it.copy(refundForm = RefundFormState(), bannerMessage = "Refund recorded against spending.") }
                    onDataChanged()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(refundForm = it.refundForm.copy(isSubmitting = false, errorMessage = err.toUserMessage())) }
                }
            )
        }
    }

    fun openBudgetSheet(category: String? = null, existingCapMinor: Long? = null) {
        val mk = uiState.value.activity.filter.monthKey.ifBlank { todayProvider().take(7) }
        uiState.update {
            it.copy(
                budgetForm = BudgetFormState(
                    isOpen = true, monthKey = mk, category = category,
                    capInput = existingCapMinor?.let { cap -> formatEditableAmount(cap, DEFAULT_CURRENCY) }.orEmpty(),
                    operationId = OperationIds.generate()
                )
            )
        }
    }

    fun dismissBudgetSheet() {
        uiState.update { it.copy(budgetForm = BudgetFormState()) }
    }

    fun onBudgetFormChanged(category: String? = null, capInput: String? = null, keepCategory: Boolean = true) {
        uiState.update {
            val f = it.budgetForm
            it.copy(budgetForm = f.copy(category = if (keepCategory) f.category else category, capInput = capInput ?: f.capInput, errorMessage = null, operationId = OperationIds.generate()))
        }
    }

    fun submitBudget() {
        val form = uiState.value.budgetForm
        if (form.isSubmitting) return
        scope.launch {
            uiState.update { it.copy(budgetForm = it.budgetForm.copy(isSubmitting = true, errorMessage = null)) }
            repository.setBudget(SetBudgetRequest(form.operationId, DEFAULT_CURRENCY, form.monthKey, form.category?.takeIf { it.isNotBlank() }, form.capInput, nowProvider())).fold(
                onSuccess = {
                    uiState.update { it.copy(budgetForm = BudgetFormState(), bannerMessage = "Budget saved.") }
                    refreshActivity()
                    refreshOverview()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(budgetForm = it.budgetForm.copy(isSubmitting = false, errorMessage = err.toUserMessage())) }
                }
            )
        }
    }

    fun clearBudget() {
        val form = uiState.value.budgetForm
        scope.launch {
            repository.clearBudget(ClearBudgetRequest(OperationIds.generate(), DEFAULT_CURRENCY, form.monthKey, form.category?.takeIf { it.isNotBlank() }, nowProvider())).fold(
                onSuccess = {
                    uiState.update { it.copy(budgetForm = BudgetFormState(), bannerMessage = "Budget removed.") }
                    refreshActivity()
                    refreshOverview()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update { it.copy(budgetForm = it.budgetForm.copy(errorMessage = err.toUserMessage())) }
                }
            )
        }
    }
}
