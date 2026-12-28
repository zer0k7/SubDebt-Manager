package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.CorrectObligationRequest
import com.subdebt.nativeapp.data.CreatePersonRequest
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainOverpaymentChoice
import com.subdebt.nativeapp.data.DomainPeopleFilter
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.data.DomainTimelineItem
import com.subdebt.nativeapp.data.LedgerFailure
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.RecordLinkedPersonEntryRequest
import com.subdebt.nativeapp.data.ReversePaymentRequest
import com.subdebt.nativeapp.data.VoidObligationRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PeopleController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
    private val onRemindersChanged: () -> Unit,
) {
    private var previewJob: Job? = null

    fun refreshPeople(append: Boolean = false) {
        val current = uiState.value.people
        val offset = if (append) current.people.size else 0
        scope.launch {
            if (!append) {
                uiState.update { it.copy(people = it.people.copy(isLoading = true, errorMessage = null)) }
            }
            repository.loadPeople(current.searchQuery.takeIf { it.isNotBlank() }, current.filter, todayProvider(), offset = offset).fold(
                onSuccess = { snap ->
                    val merged = if (append) current.people + snap.people else snap.people
                    uiState.update {
                        it.copy(
                            people =
                                it.people.copy(
                                    isLoading = false,
                                    totals = snap.totals,
                                    people = merged,
                                    totalPeopleCount = snap.totalPeopleCount,
                                    hasMore = snap.hasMore,
                                    errorMessage = null,
                                ),
                        )
                    }
                },
                onFailure = { err ->
                    uiState.update { it.copy(people = it.people.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        uiState.update { it.copy(people = it.people.copy(searchQuery = query)) }
        refreshPeople()
    }

    fun onFilterChanged(filter: DomainPeopleFilter) {
        uiState.update { it.copy(people = it.people.copy(filter = filter)) }
        refreshPeople()
    }

    fun resetSearchAndFilter() {
        uiState.update { it.copy(people = it.people.copy(searchQuery = "", filter = DomainPeopleFilter.ALL)) }
        refreshPeople()
    }

    fun openPerson(personId: String) {
        uiState.update {
            it.copy(
                activeDestination = AppDestination.PEOPLE,
                selectedPersonId = personId,
                personDetail = PersonDetailUiState(isLoading = true),
            )
        }
        refreshPersonDetail(personId)
    }

    fun closePerson() {
        uiState.update {
            it.copy(
                selectedPersonId = null,
                personDetail = PersonDetailUiState(),
                entryForm = EntryFormState(),
                correctionForm = CorrectionFormState(),
            )
        }
        refreshPeople()
    }

    fun refreshPersonDetail(
        personId: String,
        append: Boolean = false,
    ) {
        val currentDetail = uiState.value.personDetail.detail
        val offset = if (append && currentDetail != null) currentDetail.timeline.size else 0
        scope.launch {
            if (!append) uiState.update { it.copy(personDetail = it.personDetail.copy(isLoading = true, errorMessage = null)) }
            repository.loadPersonDetail(personId, todayProvider(), timelineOffset = offset).fold(
                onSuccess = { det ->
                    val finalDet = if (append && currentDetail != null) det.copy(timeline = currentDetail.timeline + det.timeline) else det
                    uiState.update {
                        it.copy(
                            personDetail =
                                it.personDetail.copy(
                                    isLoading = false,
                                    detail = finalDet,
                                    hasMoreTimeline = det.hasMoreTimeline,
                                    errorMessage = null,
                                ),
                        )
                    }
                },
                onFailure = { err ->
                    uiState.update { it.copy(personDetail = it.personDetail.copy(isLoading = false, errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun toggleOpenBreakdown() {
        uiState.update { it.copy(personDetail = it.personDetail.copy(showOpenBreakdown = !it.personDetail.showOpenBreakdown)) }
    }

    fun openNewPersonSheet() {
        uiState.update {
            it.copy(showQuickAddChooser = false, newPersonForm = NewPersonFormState(isOpen = true, operationId = OperationIds.generate()))
        }
    }

    fun dismissNewPersonSheet() {
        uiState.update { it.copy(newPersonForm = NewPersonFormState()) }
    }

    fun onNewPersonChanged(
        name: String? = null,
        phone: String? = null,
    ) {
        uiState.update {
            val f = it.newPersonForm
            it.copy(
                newPersonForm =
                    f.copy(
                        name = name ?: f.name,
                        phone = phone ?: f.phone,
                        errorMessage = null,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun submitNewPerson(openAfterCreate: Boolean = true) {
        val form = uiState.value.newPersonForm
        if (form.isSubmitting) return
        if (form.name.trim().isEmpty()) {
            uiState.update { it.copy(newPersonForm = it.newPersonForm.copy(errorMessage = "Enter a name for this person.")) }
            return
        }
        scope.launch {
            uiState.update { it.copy(newPersonForm = it.newPersonForm.copy(isSubmitting = true, errorMessage = null)) }
            repository
                .createPerson(
                    CreatePersonRequest(form.operationId, form.name, form.phone.takeIf { it.isNotBlank() }, nowProvider()),
                ).fold(
                    onSuccess = { res ->
                        uiState.update { it.copy(newPersonForm = NewPersonFormState()) }
                        refreshPeople()
                        if (openAfterCreate && res.createdEntityId != null) openPerson(res.createdEntityId)
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                newPersonForm = it.newPersonForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                            )
                        }
                    },
                )
        }
    }

    fun openEntrySheet(
        personId: String,
        personName: String,
        direction: DomainDirection,
        currency: String = DEFAULT_CURRENCY,
        targetObligationId: String? = null,
    ) {
        val openOpposite =
            uiState.value.personDetail.detail
                ?.openObligations
                ?.any { !it.isVoided && it.currency == currency && it.direction != direction } ==
                true
        val mode =
            when {
                targetObligationId != null -> DomainSettlementMode.TARGET_OBLIGATION
                openOpposite -> DomainSettlementMode.FIFO_OLDEST_FIRST
                else -> DomainSettlementMode.NEW_OBLIGATION
            }
        uiState.update {
            it.copy(
                entryForm =
                    EntryFormState(
                        isOpen = true,
                        personId = personId,
                        personName = personName,
                        direction = direction,
                        currency = currency,
                        effectiveDate = todayProvider(),
                        settlementMode = mode,
                        targetObligationId = targetObligationId,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun dismissEntrySheet() {
        previewJob?.cancel()
        uiState.update { it.copy(entryForm = EntryFormState()) }
    }

    fun onEntryChanged(
        transform: (EntryFormState) -> EntryFormState,
        refreshPreview: Boolean = false,
    ) {
        uiState.update {
            val next = transform(it.entryForm)
            it.copy(entryForm = next.copy(errorMessage = null, pendingOverpaymentExcessMinor = null, operationId = OperationIds.generate()))
        }
        if (refreshPreview) triggerPreview()
    }

    fun onEntryDirectionChanged(direction: DomainDirection) {
        val currency = uiState.value.entryForm.currency
        val hasOpposite =
            uiState.value.personDetail.detail
                ?.openObligations
                ?.any { !it.isVoided && it.currency == currency && it.direction != direction } ==
                true
        onEntryChanged({
            it.copy(
                direction = direction,
                settlementMode = if (hasOpposite) DomainSettlementMode.FIFO_OLDEST_FIRST else DomainSettlementMode.NEW_OBLIGATION,
                targetObligationId = null,
            )
        }, refreshPreview = true)
    }

    private fun triggerPreview() {
        previewJob?.cancel()
        val form = uiState.value.entryForm
        if (!form.isOpen || form.amountInput.isBlank()) {
            uiState.update { it.copy(entryForm = it.entryForm.copy(preview = null)) }
            return
        }
        previewJob =
            scope.launch {
                repository
                    .previewEntry(
                        form.personId,
                        form.direction,
                        form.currency,
                        form.amountInput,
                        form.settlementMode,
                        form.targetObligationId,
                        todayProvider(),
                    ).fold(
                        onSuccess = { p ->
                            uiState.update {
                                if (it.entryForm.operationId ==
                                    form.operationId
                                ) {
                                    it.copy(entryForm = it.entryForm.copy(preview = p))
                                } else {
                                    it
                                }
                            }
                        },
                        onFailure = {
                            uiState.update {
                                if (it.entryForm.operationId ==
                                    form.operationId
                                ) {
                                    it.copy(entryForm = it.entryForm.copy(preview = null))
                                } else {
                                    it
                                }
                            }
                        },
                    )
            }
    }

    fun submitEntry(overpaymentChoice: DomainOverpaymentChoice = DomainOverpaymentChoice.REJECT) {
        val form = uiState.value.entryForm
        if (form.isSubmitting) return
        if (form.amountInput.isBlank()) {
            uiState.update { it.copy(entryForm = it.entryForm.copy(errorMessage = "Enter an amount.")) }
            return
        }
        val opId =
            if (overpaymentChoice ==
                DomainOverpaymentChoice.CREATE_OPPOSITE_OBLIGATION
            ) {
                OperationIds.generate()
            } else {
                form.operationId
            }
        scope.launch {
            uiState.update {
                it.copy(
                    entryForm = it.entryForm.copy(isSubmitting = true, errorMessage = null, pendingOverpaymentExcessMinor = null),
                )
            }
            repository
                .recordLinkedPersonEntry(
                    RecordLinkedPersonEntryRequest(
                        opId,
                        form.personId,
                        form.linkedAccountId,
                        form.direction,
                        form.currency,
                        form.amountInput,
                        form.effectiveDate.ifBlank { todayProvider() },
                        form.dueDate.takeIf { it.isNotBlank() },
                        form.note.takeIf { it.isNotBlank() },
                        form.isOpeningBalance,
                        form.settlementMode,
                        form.targetObligationId,
                        overpaymentChoice,
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        val msg = if (form.linkedAccountId == null) "Saved to ledger only." else "Saved and linked to account."
                        uiState.update { it.copy(entryForm = EntryFormState(), bannerMessage = msg) }
                        onDataChanged()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                entryForm =
                                    it.entryForm.copy(
                                        isSubmitting = false,
                                        pendingOverpaymentExcessMinor = (err as? LedgerFailure.OverpaymentRequired)?.excessMinor,
                                        errorMessage = err.toUserMessage(),
                                    ),
                            )
                        }
                    },
                )
        }
    }

    fun openEntryDetail(item: DomainTimelineItem) {
        uiState.update {
            it.copy(
                correctionForm =
                    CorrectionFormState(
                        isOpen = true,
                        item = item,
                        newAmountInput = formatEditableAmount(item.amountMinor, item.currency),
                        newEffectiveDate = item.effectiveDate,
                        newDueDate = item.dueDate.orEmpty(),
                        newNote = item.note.orEmpty(),
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun dismissEntryDetail() {
        uiState.update { it.copy(correctionForm = CorrectionFormState()) }
    }

    fun onCorrectionChanged(transform: (CorrectionFormState) -> CorrectionFormState) {
        uiState.update {
            it.copy(
                correctionForm = transform(it.correctionForm).copy(errorMessage = null, operationId = OperationIds.generate()),
            )
        }
    }

    fun submitObligationCorrection() {
        val form = uiState.value.correctionForm
        val item = form.item ?: return
        if (form.isSubmitting || item.entityType != "obligation") return
        scope.launch {
            uiState.update { it.copy(correctionForm = it.correctionForm.copy(isSubmitting = true, errorMessage = null)) }
            repository
                .correctObligation(
                    CorrectObligationRequest(
                        form.operationId,
                        item.entityId,
                        form.newAmountInput,
                        form.newEffectiveDate,
                        form.newDueDate
                            .takeIf {
                                it.isNotBlank()
                            },
                        form.newNote.takeIf { it.isNotBlank() },
                        nowProvider(),
                    ),
                ).fold(
                    onSuccess = {
                        uiState.update {
                            it.copy(
                                correctionForm = CorrectionFormState(),
                                bannerMessage = "Entry updated and balances recalculated.",
                            )
                        }
                        onDataChanged()
                        onRemindersChanged()
                    },
                    onFailure = { err ->
                        uiState.update {
                            it.copy(
                                correctionForm = it.correctionForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                            )
                        }
                    },
                )
        }
    }

    fun submitReversalOrVoid() {
        val form = uiState.value.correctionForm
        val item = form.item ?: return
        if (form.isSubmitting) return
        scope.launch {
            uiState.update {
                it.copy(
                    correctionForm = it.correctionForm.copy(isSubmitting = true, errorMessage = null, showConfirmReverse = false),
                )
            }
            val result =
                if (item.entityType == "payment") {
                    repository.reversePayment(
                        ReversePaymentRequest(
                            OperationIds.generate(),
                            item.entityId,
                            form.reverseReason.takeIf {
                                it.isNotBlank()
                            },
                            nowProvider(),
                        ),
                    )
                } else {
                    repository.voidObligation(
                        VoidObligationRequest(
                            OperationIds.generate(),
                            item.entityId,
                            form.reverseReason.takeIf {
                                it.isNotBlank()
                            },
                            nowProvider(),
                        ),
                    )
                }
            result.fold(
                onSuccess = {
                    uiState.update {
                        it.copy(
                            correctionForm = CorrectionFormState(),
                            bannerMessage = "Reversal recorded. History preserved.",
                        )
                    }
                    onDataChanged()
                    onRemindersChanged()
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(
                            correctionForm = it.correctionForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()),
                        )
                    }
                },
            )
        }
    }
}
