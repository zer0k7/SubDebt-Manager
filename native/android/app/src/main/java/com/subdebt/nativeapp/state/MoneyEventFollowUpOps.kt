package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.ClearBudgetRequest
import com.subdebt.nativeapp.data.DomainCategorySplitInput
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.RecordRefundRequest
import com.subdebt.nativeapp.data.ReverseFinancialEventRequest
import com.subdebt.nativeapp.data.SetBudgetRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class MoneyEventFollowUpOps(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
    private val onRemindersChanged: () -> Unit,
    private val onRefreshActivity: () -> Unit,
    private val onRefreshOverview: () -> Unit,
) {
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
            uiState.update {
                it.copy(
                    eventDetail = it.eventDetail.copy(isSubmitting = true, showConfirmReverse = false, errorMessage = null),
                )
            }
            repository
                .reverseFinancialEvent(
                    ReverseFinancialEventRequest(
                        OperationIds.generate(),
                        ev.id,
                        state.reverseReason.takeIf {
                            it.isNotBlank()
                        },
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update {
                            it.copy(
                                eventDetail = EventDetailSheetState(),
                                bannerMessage = "Entry reversed. Audit trail preserved.",
                            )
                        }
                        onDataChanged()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                eventDetail = it.eventDetail.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                            )
                        }
                    },
                )
        }
    }

    fun openRefundSheet(event: DomainFinancialEvent) {
        val defaultAcc =
            uiState.value.accounts.accounts
                .firstOrNull {
                    event.accountDeltaMinor != null && it.id == event.primaryAccountId && !it.isArchived && it.currency == event.currency
                }?.id
                .orEmpty()
        val initialCats = event.refundableCategories.associate { it.category to "" }
        uiState.update {
            it.copy(
                eventDetail = EventDetailSheetState(),
                refundForm =
                    RefundFormState(
                        isOpen = true,
                        originalEvent = event,
                        targetAccountId = defaultAcc,
                        amountInput = formatEditableAmount(event.refundableMinor, event.currency),
                        effectiveDate = todayProvider(),
                        categoryAllocations = initialCats,
                        operationId = OperationIds.generate(),
                    ),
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
        val state = uiState.value
        val form = state.refundForm
        val orig = form.originalEvent ?: return
        if (form.isSubmitting) return
        val catAllocs =
            form.categoryAllocations.entries
                .filter { it.value.isNotBlank() && it.value.trim() != "0" }
                .map { DomainCategorySplitInput(it.key, it.value.trim()) }
        if (!uiState.compareAndSet(state, state.copy(refundForm=form.copy(isSubmitting=true, errorMessage=null)))) return
        scope.launch {
            repository
                .recordRefund(
                    RecordRefundRequest(
                        form.operationId,
                        orig.id,
                        form.targetAccountId,
                        form.amountInput,
                        form.effectiveDate.ifBlank { todayProvider() },
                        form.note.takeIf { it.isNotBlank() },
                        catAllocs,
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update { it.copy(refundForm = RefundFormState(), bannerMessage = "Refund recorded against spending.") }
                        onDataChanged()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                refundForm = it.refundForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                            )
                        }
                    },
                )
        }
    }

    fun openBudgetSheet(
        category: String? = null,
        existingCapMinor: Long? = null,
    ) {
        val mk =
            uiState.value.activity.filter.monthKey
                .ifBlank { todayProvider().take(7) }
        uiState.update {
            it.copy(
                budgetForm =
                    BudgetFormState(
                        isOpen = true,
                        monthKey = mk,
                        category = category,
                        capInput = existingCapMinor?.let { cap -> formatEditableAmount(cap, DEFAULT_CURRENCY) }.orEmpty(),
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun dismissBudgetSheet() {
        uiState.update { it.copy(budgetForm = BudgetFormState()) }
    }

    fun onBudgetFormChanged(
        category: String? = null,
        capInput: String? = null,
        keepCategory: Boolean = true,
    ) {
        uiState.update {
            val f = it.budgetForm
            it.copy(
                budgetForm =
                    f.copy(
                        category = if (keepCategory) f.category else category,
                        capInput = capInput ?: f.capInput,
                        errorMessage = null,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun submitBudget() {
        val form = uiState.value.budgetForm
        if (form.isSubmitting) return
        scope.launch {
            uiState.update { it.copy(budgetForm = it.budgetForm.copy(isSubmitting = true, errorMessage = null)) }
            repository
                .setBudget(
                    SetBudgetRequest(
                        form.operationId,
                        DEFAULT_CURRENCY,
                        form.monthKey,
                        form.category?.takeIf {
                            it.isNotBlank()
                        },
                        form.capInput,
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update { it.copy(budgetForm = BudgetFormState(), bannerMessage = "Budget saved.") }
                        onRefreshActivity()
                        onRefreshOverview()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                budgetForm = it.budgetForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                            )
                        }
                    },
                )
        }
    }

    fun clearBudget() {
        val form = uiState.value.budgetForm
        scope.launch {
            repository
                .clearBudget(
                    ClearBudgetRequest(
                        OperationIds.generate(),
                        DEFAULT_CURRENCY,
                        form.monthKey,
                        form.category?.takeIf {
                            it.isNotBlank()
                        },
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update { it.copy(budgetForm = BudgetFormState(), bannerMessage = "Budget removed.") }
                        onRefreshActivity()
                        onRefreshOverview()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(budgetForm = it.budgetForm.copy(errorMessage = err.toUserMessage())) }
                    },
                )
        }
    }
}
