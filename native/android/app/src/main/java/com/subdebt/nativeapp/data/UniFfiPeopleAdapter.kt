package com.subdebt.nativeapp.data

import com.subdebt.core.CorrectObligationCommand
import com.subdebt.core.CreatePersonCommand
import com.subdebt.core.EntryDirection
import com.subdebt.core.LedgerEngine
import com.subdebt.core.OverpaymentChoice
import com.subdebt.core.PeopleFilter
import com.subdebt.core.PeopleQuery
import com.subdebt.core.PersonDetailQuery
import com.subdebt.core.RecordEntryCommand
import com.subdebt.core.RecordLinkedPersonEntryCommand
import com.subdebt.core.ReversePaymentCommand
import com.subdebt.core.SettlementMode
import com.subdebt.core.VoidObligationCommand

internal class UniFfiPeopleAdapter(
    private val engine: LedgerEngine,
) : PeopleEnginePort {
    override fun createPerson(request: CreatePersonRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .createPerson(
                    CreatePersonCommand(request.operationId, request.displayName, request.phone, request.createdAtEpochMs),
                ).toDomain()
        }

    override fun previewEntry(
        personId: String,
        direction: DomainDirection,
        currency: String,
        amountInput: String,
        settlementMode: DomainSettlementMode,
        targetObligationId: String?,
        todayDate: String,
    ): DomainSettlementPreview =
        runCoreSafe {
            engine
                .previewEntry(
                    personId,
                    direction.toCore(),
                    currency,
                    amountInput,
                    settlementMode.toCore(),
                    targetObligationId,
                    todayDate,
                ).let { p ->
                    DomainSettlementPreview(
                        p.personId,
                        p.direction.toDomain(),
                        p.currency,
                        p.requestedAmountMinor,
                        p.allocatedTotalMinor,
                        p.excessMinor,
                        p.currentNetMinor,
                        p.projectedNetMinor,
                        p.affectedEntriesCount.toInt(),
                        p.lines.map {
                            DomainAllocationPreviewLine(
                                it.obligationId,
                                it.obligationDate,
                                it.obligationNote,
                                it.currentRemainingMinor,
                                it.allocatedMinor,
                                it.remainingAfterMinor,
                            )
                        },
                        p.summaryMessage,
                    )
                }
        }

    override fun recordEntry(request: RecordEntryRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordEntry(
                    RecordEntryCommand(
                        request.operationId,
                        request.personId,
                        request.direction.toCore(),
                        request.currency,
                        request.amountInput,
                        request.effectiveDate,
                        request.dueDate,
                        request.note,
                        request.isOpeningBalance,
                        request.settlementMode.toCore(),
                        request.targetObligationId,
                        request.overpaymentChoice.toCore(),
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun recordLinkedPersonEntry(request: RecordLinkedPersonEntryRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordLinkedPersonEntry(
                    RecordLinkedPersonEntryCommand(
                        request.operationId,
                        request.personId,
                        request.accountId,
                        request.direction.toCore(),
                        request.currency,
                        request.amountInput,
                        request.effectiveDate,
                        request.dueDate,
                        request.note,
                        request.isOpeningBalance,
                        request.settlementMode.toCore(),
                        request.targetObligationId,
                        request.overpaymentChoice.toCore(),
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun correctObligation(request: CorrectObligationRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .correctObligation(
                    CorrectObligationCommand(
                        request.operationId,
                        request.obligationId,
                        request.newAmountInput,
                        request.newEffectiveDate,
                        request.newDueDate,
                        request.newNote,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun reversePayment(request: ReversePaymentRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .reversePayment(
                    ReversePaymentCommand(request.operationId, request.paymentId, request.reason, request.createdAtEpochMs),
                ).toDomain()
        }

    override fun voidObligation(request: VoidObligationRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .voidObligation(
                    VoidObligationCommand(request.operationId, request.obligationId, request.reason, request.createdAtEpochMs),
                ).toDomain()
        }

    override fun queryPeople(
        search: String?,
        filter: DomainPeopleFilter,
        todayDate: String,
        limit: Int,
        offset: Int,
    ): DomainPeopleSnapshot =
        runCoreSafe {
            val snap =
                engine.queryPeople(
                    PeopleQuery(search, filter.toCore(), todayDate, limit.coerceAtLeast(0).toUInt(), offset.coerceAtLeast(0).toUInt()),
                )
            DomainPeopleSnapshot(
                snap.revision.toLong(),
                snap.totals.map { it.toDomain() },
                snap.people.map { item ->
                    DomainPersonListItem(
                        item.person.toDomain(),
                        item.balances.map { it.toDomain() },
                        item.primaryCurrency,
                        item.lastActivityDate,
                        item.lastActivityEpochMs,
                        item.openEntriesCount.toInt(),
                        item.hasOverdue,
                    )
                },
                snap.totalPeopleCount.toInt(),
                snap.hasMore,
            )
        }

    override fun queryPersonDetail(
        personId: String,
        todayDate: String,
        timelineLimit: Int,
        timelineOffset: Int,
    ): DomainPersonDetail =
        runCoreSafe {
            val det =
                engine.queryPersonDetail(
                    PersonDetailQuery(
                        personId,
                        todayDate,
                        timelineLimit.coerceAtLeast(0).toUInt(),
                        timelineOffset.coerceAtLeast(0).toUInt(),
                    ),
                )
            DomainPersonDetail(
                det.revision.toLong(),
                det.person.toDomain(),
                det.balances.map { it.toDomain() },
                det.openObligations.map { it.toDomain() },
                det.allObligations.map { it.toDomain() },
                det.timeline.map { t ->
                    DomainTimelineItem(
                        t.id,
                        t.entityType,
                        t.entityId,
                        when (t.kind) {
                            com.subdebt.core.TimelineEntryKind.OBLIGATION_GAVE -> DomainTimelineKind.OBLIGATION_GAVE
                            com.subdebt.core.TimelineEntryKind.OBLIGATION_GOT -> DomainTimelineKind.OBLIGATION_GOT
                            com.subdebt.core.TimelineEntryKind.PAYMENT_GAVE -> DomainTimelineKind.PAYMENT_GAVE
                            com.subdebt.core.TimelineEntryKind.PAYMENT_GOT -> DomainTimelineKind.PAYMENT_GOT
                            com.subdebt.core.TimelineEntryKind.REVERSAL -> DomainTimelineKind.REVERSAL
                        },
                        t.direction.toDomain(),
                        t.currency,
                        t.amountMinor,
                        t.remainingMinor,
                        t.lifetimeRepaidMinor,
                        t.runningBalanceAfterMinor,
                        t.effectiveDate,
                        t.dueDate,
                        t.note,
                        t.isOpeningBalance,
                        t.isReversed,
                        t.isVoided,
                        t.isOverdue,
                        t.createdAtEpochMs,
                        t.sortOrder,
                        t.allocations.map { a ->
                            DomainAllocation(
                                a.id,
                                a.paymentId,
                                a.obligationId,
                                a.amountMinor,
                                a.isActive,
                                a.obligationEffectiveDate,
                                a.obligationNote,
                                a.obligationPrincipalMinor,
                                a.obligationLifetimeRepaidMinor,
                                a.obligationRemainingMinor,
                            )
                        },
                    )
                },
                det.totalTimelineCount.toInt(),
                det.hasMoreTimeline,
            )
        }
}

internal fun DomainDirection.toCore(): EntryDirection = if (this == DomainDirection.GAVE) EntryDirection.GAVE else EntryDirection.GOT

internal fun EntryDirection.toDomain(): DomainDirection = if (this == EntryDirection.GAVE) DomainDirection.GAVE else DomainDirection.GOT

internal fun DomainSettlementMode.toCore(): SettlementMode =
    when (this) {
        DomainSettlementMode.NEW_OBLIGATION -> SettlementMode.NEW_OBLIGATION
        DomainSettlementMode.FIFO_OLDEST_FIRST -> SettlementMode.FIFO_OLDEST_FIRST
        DomainSettlementMode.TARGET_OBLIGATION -> SettlementMode.TARGET_OBLIGATION
    }

internal fun DomainPeopleFilter.toCore(): PeopleFilter =
    when (this) {
        DomainPeopleFilter.ALL -> PeopleFilter.ALL
        DomainPeopleFilter.TO_COLLECT -> PeopleFilter.TO_COLLECT
        DomainPeopleFilter.TO_PAY -> PeopleFilter.TO_PAY
        DomainPeopleFilter.SETTLED -> PeopleFilter.SETTLED
    }

internal fun DomainOverpaymentChoice.toCore(): OverpaymentChoice =
    when (this) {
        DomainOverpaymentChoice.REJECT -> OverpaymentChoice.REJECT
        DomainOverpaymentChoice.CREATE_OPPOSITE_OBLIGATION -> OverpaymentChoice.CREATE_OPPOSITE_OBLIGATION
    }

internal fun com.subdebt.core.CommandResult.toDomain(): DomainCommandResult =
    DomainCommandResult(
        revision.toLong(),
        operationId,
        replayed,
        createdEntityId,
        createdOppositeObligationId,
        allocatedTotalMinor,
        excessMinor,
    )

internal fun com.subdebt.core.CurrencyTotal.toDomain(): DomainCurrencyTotal =
    DomainCurrencyTotal(
        currency,
        grossToCollectMinor,
        grossToPayMinor,
        personNetToCollectMinor,
        personNetToPayMinor,
        netMinor,
        openReceivableCount.toInt(),
        openPayableCount.toInt(),
    )

private fun com.subdebt.core.PersonRecord.toDomain(): DomainPerson =
    DomainPerson(id, displayName, phone, createdAtEpochMs, sortOrder, isArchived)

private fun com.subdebt.core.PersonCurrencyBalance.toDomain(): DomainPersonBalance =
    DomainPersonBalance(
        currency,
        netMinor,
        openReceivableMinor,
        openPayableMinor,
        openReceivableCount.toInt(),
        openPayableCount.toInt(),
        when (status) {
            com.subdebt.core.BalanceStatus.YOU_WILL_GET -> DomainBalanceStatus.YOU_WILL_GET
            com.subdebt.core.BalanceStatus.YOU_WILL_PAY -> DomainBalanceStatus.YOU_WILL_PAY
            com.subdebt.core.BalanceStatus.BALANCED_WITH_OPEN_ENTRIES -> DomainBalanceStatus.BALANCED_WITH_OPEN_ENTRIES
            com.subdebt.core.BalanceStatus.SETTLED -> DomainBalanceStatus.SETTLED
        },
        statusLabel,
        nextDueDate,
        isOverdue,
    )

private fun com.subdebt.core.ObligationView.toDomain(): DomainObligation =
    DomainObligation(
        id,
        personId,
        direction.toDomain(),
        currency,
        principalMinor,
        allocatedMinor,
        remainingMinor,
        effectiveDate,
        dueDate,
        note,
        isOpeningBalance,
        isOverdue,
        isSettled,
        isVoided,
        createdAtEpochMs,
        sortOrder,
        reminderMode,
        reminderLeadDaysCsv,
    )
