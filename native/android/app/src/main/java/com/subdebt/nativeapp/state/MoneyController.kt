package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.DomainCategorySplitInput
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainSharedParticipantInput
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.RecordAdjustmentRequest
import com.subdebt.nativeapp.data.RecordExpenseRequest
import com.subdebt.nativeapp.data.RecordIncomeRequest
import com.subdebt.nativeapp.data.RecordSharedBillRequest
import com.subdebt.nativeapp.data.RecordTransferRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

class MoneyController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
    private val onRemindersChanged: () -> Unit,
) {
    private var activityJob: Job? = null
    private var overviewJob: Job? = null

    fun refreshOverview() {
        val today = todayProvider()
        overviewJob?.cancel()
        overviewJob =
            scope.launch {
                repository.loadOverview(DEFAULT_CURRENCY, today.take(7), today).fold(
                    onSuccess = { snap ->
                        val diary =
                            uiState.value.spendDiary.dailyDiary?.takeIf {
                                it.date == today && it.currency == snap.currency && it.revision == snap.revision
                            } ?: repository.loadDailyDiary(snap.currency, today, ZoneId.systemDefault().id).getOrNull()
                        uiState.update {
                            it.copy(
                                overview =
                                    OverviewUiState(
                                        isLoading = false,
                                        snapshot = snap,
                                        todaySpentMinor = diary?.netSpentMinor,
                                        todayExpenseCount = diary?.expenseCount,
                                    ),
                            )
                        }
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(overview = it.overview.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                    },
                )
            }
    }

    fun refreshActivity(append: Boolean = false) {
        val current = uiState.value.activity
        val filter = if (current.filter.monthKey.isBlank()) current.filter.copy(monthKey = todayProvider().take(7)) else current.filter
        val offset = if (append && current.snapshot != null) current.snapshot.events.size else 0
        activityJob?.cancel()
        activityJob =
            scope.launch {
                repository.loadActivity(filter, offset = offset).fold(
                    onSuccess = { snap ->
                        if (uiState.value.activity.filter != current.filter) return@launch
                        val merged =
                            if (append &&
                                current.snapshot != null
                            ) {
                                snap.copy(events = current.snapshot.events + snap.events)
                            } else {
                                snap
                            }
                        uiState.update {
                            it.copy(
                                activity = it.activity.copy(isLoading = false, filter = filter, snapshot = merged, errorMessage = null),
                            )
                        }
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(activity = it.activity.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                    },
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
                activity =
                    it.activity.copy(
                        filter =
                            it.activity.filter.copy(
                                monthKey =
                                    it.activity.filter.monthKey
                                        .ifBlank { todayProvider().take(7) },
                                category = category,
                            ),
                    ),
            )
        }
        refreshActivity()
    }

    fun resetActivityFilter() {
        uiState.update { it.copy(activity = it.activity.copy(filter = ActivityFilter(monthKey = todayProvider().take(7)))) }
        refreshActivity()
    }

    fun openMoneyEventSheet(
        initialTab: MoneyEntryTab = MoneyEntryTab.EXPENSE,
        presetAccountId: String? = null,
    ) {
        val active =
            uiState.value.accounts.accounts
                .filter { !it.isArchived }
        val source =
            active.firstOrNull { it.id == presetAccountId } ?: active.firstOrNull()?.takeUnless { initialTab == MoneyEntryTab.EXPENSE }
        val first = source?.id.orEmpty()
        val currency = source?.currency ?: DEFAULT_CURRENCY
        val second = active.firstOrNull { it.id != first && it.currency == currency }?.id.orEmpty()
        uiState.update {
            it.copy(
                showQuickAddChooser = false,
                moneyEventForm =
                    MoneyEventFormState(
                        isOpen = true,
                        activeTab = initialTab,
                        accountId = first,
                        unlinked = first.isEmpty(),
                        currency = currency,
                        toAccountId = second,
                        category = if (initialTab == MoneyEntryTab.INCOME) "Salary" else "General",
                        effectiveDate = todayProvider(),
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun editExpense(event: DomainFinancialEvent) {
        if (event.isReversed ||
            event.refundedMinor > 0 ||
            event.splits.size > 2 ||
            event.kind != com.subdebt.nativeapp.data.DomainEventKind.EXPENSE
        ) {
            return
        }
        val second = event.splits.getOrNull(1)
        uiState.update {
            if (it.eventDetail.isSubmitting) return@update it
            it.copy(
                eventDetail = EventDetailSheetState(),
                moneyEventForm =
                    MoneyEventFormState(
                        isOpen = true,
                        editingId = event.id,
                        unlinked = event.accountDeltaMinor == null,
                        currency = event.currency,
                        accountId = event.primaryAccountId.orEmpty(),
                        effectiveDate = event.effectiveDate,
                        amountInput = formatEditableAmount(event.grossAmountMinor, event.currency),
                        merchant = event.merchant.orEmpty(),
                        paymentMethod = event.paymentMethod,
                        localTime = event.localTime,
                        note = event.note.orEmpty(),
                        category = event.splits.firstOrNull()?.category ?: event.category.orEmpty(),
                        enableCategorySplit = second != null,
                        secondSplitCategory = second?.category.orEmpty(),
                        firstSplitAmount =
                            event.splits
                                .firstOrNull()
                                ?.let { split ->
                                    formatEditableAmount(split.amountMinor, event.currency)
                                }.orEmpty(),
                        secondSplitAmount = second?.let { split -> formatEditableAmount(split.amountMinor, event.currency) }.orEmpty(),
                    ),
            )
        }
    }

    fun dismissMoneyEventSheet() {
        uiState.update { if (it.moneyEventForm.isSubmitting) it else it.copy(moneyEventForm = MoneyEventFormState()) }
    }

    fun onMoneyEventFormChanged(transform: (MoneyEventFormState) -> MoneyEventFormState) {
        uiState.update {
            if (it.moneyEventForm.isSubmitting) return@update it
            it.copy(
                moneyEventForm = transform(it.moneyEventForm).copy(errorMessage = null, operationId = OperationIds.generate()),
            )
        }
    }

    fun previewEvenSplit() {
        val form = uiState.value.moneyEventForm
        val count = form.selectedParticipantIds.size + 1
        if (!form.isOpen || form.isSubmitting || form.amountInput.isBlank() || count < 2) return
        scope.launch {
            repository
                .previewSplit(form.amountInput, form.currency, count)
                .onSuccess { preview ->
                    val userShare = formatEditableAmount(preview.sharesMinor.first(), form.currency)
                    val partMap = mutableMapOf<String, String>()
                    form.selectedParticipantIds.forEachIndexed { idx, pid ->
                        partMap[pid] =
                            formatEditableAmount(preview.sharesMinor.getOrElse(idx + 1) { preview.sharesMinor.last() }, form.currency)
                    }
                    uiState.update {
                        if (it.moneyEventForm != form) return@update it
                        it.copy(
                            moneyEventForm =
                                it.moneyEventForm.copy(
                                    userShareInput = userShare,
                                    participantAmounts = partMap,
                                    evenSplitPreview = preview,
                                    errorMessage = null,
                                    operationId = OperationIds.generate(),
                                ),
                        )
                    }
                }.onFailure { err ->
                    uiState.update {
                        if (it.moneyEventForm != form) it else it.copy(moneyEventForm = form.copy(errorMessage = err.toUserMessage()))
                    }
                }
        }
    }

    fun toggleSharedBillParticipant(personId: String) {
        uiState.update {
            if (!it.moneyEventForm.isOpen || it.moneyEventForm.isSubmitting) return@update it
            val cur = it.moneyEventForm.selectedParticipantIds
            it.copy(
                moneyEventForm =
                    it.moneyEventForm.copy(
                        selectedParticipantIds =
                            if (personId in
                                cur
                            ) {
                                cur - personId
                            } else {
                                cur + personId
                            },
                        evenSplitPreview = null,
                        errorMessage = null,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun submitMoneyEvent() {
        val state = uiState.value
        val form = state.moneyEventForm
        if (!form.isOpen || form.isSubmitting || state.accountForm.isOpen) return
        val issue = form.accountIssue(state.accounts.accounts)
        if (issue != null) {
            uiState.update { it.copy(moneyEventForm = it.moneyEventForm.copy(errorMessage = issue)) }
            return
        }
        val saving = state.copy(moneyEventForm = form.copy(isSubmitting = true, errorMessage = null))
        if (!uiState.compareAndSet(state, saving)) return
        val date = form.effectiveDate.ifBlank { todayProvider() }
        val ts = nowProvider()
        scope.launch {
            val result =
                when (form.activeTab) {
                    MoneyEntryTab.INCOME ->
                        repository
                            .recordIncome(
                                RecordIncomeRequest(
                                    form.operationId,
                                    form.accountId,
                                    form.currency,
                                    form.amountInput,
                                    date,
                                    form.category,
                                    form.note
                                        .takeIf {
                                            it.isNotBlank()
                                        },
                                    ts,
                                ),
                            )
                    MoneyEntryTab.EXPENSE -> {
                        val splits =
                            if (form.enableCategorySplit) {
                                listOf(
                                    DomainCategorySplitInput(form.category, form.firstSplitAmount),
                                    DomainCategorySplitInput(form.secondSplitCategory, form.secondSplitAmount),
                                )
                            } else {
                                emptyList()
                            }
                        repository
                            .recordExpense(
                                RecordExpenseRequest(
                                    form.operationId,
                                    form.accountId,
                                    form.currency,
                                    form.amountInput,
                                    date,
                                    form.category,
                                    form.note
                                        .takeIf {
                                            it.isNotBlank()
                                        },
                                    splits,
                                    ts,
                                    form.merchant.trim().ifBlank { null },
                                    form.paymentMethod,
                                    form.localTime,
                                    form.unlinked,
                                    form.editingId,
                                    form.receipt,
                                ),
                            )
                    }
                    MoneyEntryTab.TRANSFER ->
                        repository
                            .recordTransfer(
                                RecordTransferRequest(
                                    form.operationId,
                                    form.accountId,
                                    form.toAccountId,
                                    form.currency,
                                    form.amountInput,
                                    form.feeInput
                                        .takeIf {
                                            it.isNotBlank()
                                        },
                                    date,
                                    form.note.takeIf { it.isNotBlank() },
                                    ts,
                                ),
                            )
                    MoneyEntryTab.ADJUSTMENT ->
                        repository
                            .recordAdjustment(
                                RecordAdjustmentRequest(
                                    form.operationId,
                                    form.accountId,
                                    form.currency,
                                    form.adjustmentDirection,
                                    form.amountInput,
                                    date,
                                    form.note
                                        .takeIf {
                                            it.isNotBlank()
                                        },
                                    ts,
                                ),
                            )
                    MoneyEntryTab.SHARED_BILL ->
                        repository.recordSharedBill(
                            RecordSharedBillRequest(
                                form.operationId,
                                form.accountId,
                                form.currency,
                                form.amountInput,
                                form.userShareInput.ifBlank { "0" },
                                date,
                                form.category,
                                form.note.takeIf { it.isNotBlank() },
                                form.selectedParticipantIds.map { pid ->
                                    DomainSharedParticipantInput(pid, form.participantAmounts[pid].orEmpty())
                                },
                                ts,
                            ),
                        )
                }
            result.fold(
                onSuccess = {
                    uiState.update { it.copy(moneyEventForm = MoneyEventFormState(), bannerMessage = "Saved.") }
                    onDataChanged()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(
                            moneyEventForm = it.moneyEventForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                        )
                    }
                },
            )
        }
    }

    private val followUp =
        MoneyEventFollowUpOps(
            repository = repository,
            uiState = uiState,
            scope = scope,
            todayProvider = todayProvider,
            nowProvider = nowProvider,
            onDataChanged = onDataChanged,
            onRemindersChanged = onRemindersChanged,
            onRefreshActivity = { refreshActivity() },
            onRefreshOverview = { refreshOverview() },
        )

    fun openEventDetail(event: DomainFinancialEvent) = followUp.openEventDetail(event)

    fun dismissEventDetail() = followUp.dismissEventDetail()

    fun onEventReverseReasonChanged(reason: String) = followUp.onEventReverseReasonChanged(reason)

    fun requestConfirmEventReverse(show: Boolean) = followUp.requestConfirmEventReverse(show)

    fun confirmReverseFinancialEvent() = followUp.confirmReverseFinancialEvent()

    fun openRefundSheet(event: DomainFinancialEvent) = followUp.openRefundSheet(event)

    fun dismissRefundSheet() = followUp.dismissRefundSheet()

    fun onRefundFormChanged(transform: (RefundFormState) -> RefundFormState) = followUp.onRefundFormChanged(transform)

    fun submitRefund() = followUp.submitRefund()

    fun openBudgetSheet(
        category: String? = null,
        existingCapMinor: Long? = null,
    ) = followUp.openBudgetSheet(category, existingCapMinor)

    fun dismissBudgetSheet() = followUp.dismissBudgetSheet()

    fun onBudgetFormChanged(
        category: String? = null,
        capInput: String? = null,
        keepCategory: Boolean = true,
    ) = followUp.onBudgetFormChanged(category, capInput, keepCategory)

    fun submitBudget() = followUp.submitBudget()

    fun clearBudget() = followUp.clearBudget()
}
