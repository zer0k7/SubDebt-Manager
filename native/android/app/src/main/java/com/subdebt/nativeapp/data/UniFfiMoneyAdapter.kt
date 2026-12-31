package com.subdebt.nativeapp.data

import com.subdebt.core.AccountPassbookQuery
import com.subdebt.core.AccountType
import com.subdebt.core.ActivityQuery
import com.subdebt.core.AdjustmentDirection
import com.subdebt.core.CategorySplitInput
import com.subdebt.core.ClearBudgetCommand
import com.subdebt.core.CreateAccountCommand
import com.subdebt.core.FinancialEventKind
import com.subdebt.core.LedgerEngine
import com.subdebt.core.RecordAdjustmentCommand
import com.subdebt.core.RecordExpenseCommand
import com.subdebt.core.RecordIncomeCommand
import com.subdebt.core.RecordRefundCommand
import com.subdebt.core.RecordSharedBillCommand
import com.subdebt.core.RecordTransferCommand
import com.subdebt.core.ReverseFinancialEventCommand
import com.subdebt.core.SetAccountArchivedCommand
import com.subdebt.core.SetBudgetCommand
import com.subdebt.core.SharedParticipantInput
import com.subdebt.core.UpdateAccountCommand
import com.subdebt.core.previewEvenSplit

internal class UniFfiMoneyAdapter(
    private val engine: LedgerEngine,
) : MoneyEnginePort {
    override fun createAccount(request: CreateAccountRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .createAccount(
                    CreateAccountCommand(
                        request.operationId,
                        request.name,
                        request.accountType.toCore(),
                        request.currency,
                        request.maskedIdentifier,
                        request.openingBalanceInput,
                        request.effectiveDate,
                        request.allowOverdraft,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun updateAccount(request: UpdateAccountRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .updateAccount(
                    UpdateAccountCommand(
                        request.operationId,
                        request.accountId,
                        request.newName,
                        request.newMaskedIdentifier,
                        request.allowOverdraft,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun setAccountArchived(request: SetAccountArchivedRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .setAccountArchived(
                    SetAccountArchivedCommand(
                        request.operationId,
                        request.accountId,
                        request.isArchived,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun recordIncome(request: RecordIncomeRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordIncome(
                    RecordIncomeCommand(
                        request.operationId,
                        request.accountId,
                        request.currency,
                        request.amountInput,
                        request.effectiveDate,
                        request.category,
                        request.note,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun recordExpense(request: RecordExpenseRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .saveExpense(
                    RecordExpenseCommand(
                        request.operationId,
                        if (request.unlinked) "" else request.accountId,
                        request.currency,
                        request.amountInput,
                        request.effectiveDate,
                        request.category,
                        request.note,
                        request.splits.map { CategorySplitInput(it.category, it.amountInput) },
                        request.createdAtEpochMs,
                    ),
                    com.subdebt.core.ExpenseDetails(
                        request.unlinked,
                        request.editingId,
                        request.accountId.takeIf {
                            request.unlinked &&
                                it.isNotBlank()
                        },
                        request.merchant,
                        request.paymentMethod,
                        request.localTime,
                        request.receipt?.relativePath,
                        request.receipt?.mimeType,
                        request.receipt?.byteSize ?: 0L,
                    ),
                ).toDomain()
        }

    override fun recordTransfer(request: RecordTransferRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordTransfer(
                    RecordTransferCommand(
                        request.operationId,
                        request.fromAccountId,
                        request.toAccountId,
                        request.currency,
                        request.amountInput,
                        request.feeInput,
                        request.effectiveDate,
                        request.note,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun recordAdjustment(request: RecordAdjustmentRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordAdjustment(
                    RecordAdjustmentCommand(
                        request.operationId,
                        request.accountId,
                        request.currency,
                        if (request.direction ==
                            DomainAdjustmentDirection.INCREASE
                        ) {
                            AdjustmentDirection.INCREASE
                        } else {
                            AdjustmentDirection.DECREASE
                        },
                        request.amountInput,
                        request.effectiveDate,
                        request.note,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun recordSharedBill(request: RecordSharedBillRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordSharedBill(
                    RecordSharedBillCommand(
                        request.operationId,
                        request.payerAccountId,
                        request.currency,
                        request.totalAmountInput,
                        request.userShareInput,
                        request.effectiveDate,
                        request.category,
                        request.note,
                        request.participants.map { SharedParticipantInput(it.personId, it.amountInput) },
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun recordRefund(request: RecordRefundRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordRefund(
                    RecordRefundCommand(
                        request.operationId,
                        request.originalEventId,
                        request.targetAccountId,
                        request.amountInput,
                        request.effectiveDate,
                        request.note,
                        request.categoryAllocations.map { CategorySplitInput(it.category, it.amountInput) },
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun reverseFinancialEvent(request: ReverseFinancialEventRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .reverseFinancialEvent(
                    ReverseFinancialEventCommand(request.operationId, request.eventId, request.reason, request.createdAtEpochMs),
                ).toDomain()
        }

    override fun setBudget(request: SetBudgetRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .setBudget(
                    SetBudgetCommand(
                        request.operationId,
                        request.currency,
                        request.monthKey,
                        request.category,
                        request.capInput,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun clearBudget(request: ClearBudgetRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .clearBudget(
                    ClearBudgetCommand(
                        request.operationId,
                        request.currency,
                        request.monthKey,
                        request.category,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun queryAccounts(): DomainAccountsSnapshot =
        runCoreSafe {
            engine.queryAccounts().let { snap ->
                DomainAccountsSnapshot(
                    snap.revision.toLong(),
                    snap.accounts.map { it.toDomain() },
                    snap.totalsByCurrency.map {
                        DomainAccountCurrencyTotal(it.currency, it.totalBalanceMinor, it.activeAccountsCount.toInt())
                    },
                    snap.importedCategories,
                    snap.importedPreferences,
                )
            }
        }

    override fun queryAccountPassbook(
        accountId: String,
        search: String?,
        limit: Int,
        offset: Int,
    ): DomainAccountPassbook =
        runCoreSafe {
            engine
                .queryAccountPassbook(
                    AccountPassbookQuery(accountId, search, limit.coerceAtLeast(0).toUInt(), offset.coerceAtLeast(0).toUInt()),
                ).let { pb ->
                    DomainAccountPassbook(
                        pb.revision.toLong(),
                        pb.account.toDomain(),
                        pb.events.map { it.toDomain() },
                        pb.totalEventsCount.toInt(),
                        pb.hasMore,
                    )
                }
        }

    override fun queryActivity(
        filter: ActivityFilter,
        limit: Int,
        offset: Int,
    ): DomainActivitySnapshot =
        runCoreSafe {
            engine
                .queryActivity(
                    ActivityQuery(
                        filter.currency,
                        filter.monthKey,
                        filter.search,
                        filter.accountId,
                        filter.category,
                        filter.kindFilter?.toCore(),
                        filter.dateFrom,
                        filter.dateTo,
                        filter.includeReversed,
                        limit.coerceAtLeast(0).toUInt(),
                        offset.coerceAtLeast(0).toUInt(),
                    ),
                ).let { snap ->
                    DomainActivitySnapshot(
                        snap.revision.toLong(),
                        snap.monthKey,
                        snap.currency,
                        snap.netSpentMinor,
                        snap.incomeMinor,
                        snap.hasSpendingHistory,
                        snap.monthlyBudget.toDomain(),
                        snap.categoryBudgets.map { it.toDomain() },
                        snap.events.map { it.toDomain() },
                        snap.totalEventsCount.toInt(),
                        snap.hasMore,
                    )
                }
        }

    override fun queryOverview(
        currency: String,
        monthKey: String,
        todayDate: String,
    ): DomainOverviewSnapshot =
        runCoreSafe {
            engine.queryOverview(currency, monthKey, todayDate).let { snap ->
                DomainOverviewSnapshot(
                    snap.revision.toLong(),
                    snap.monthKey,
                    snap.currency,
                    snap.totalFundsMinor,
                    snap.activeAccountsCount.toInt(),
                    snap.monthNetSpentMinor,
                    snap.monthIncomeMinor,
                    snap.hasSpendingHistory,
                    snap.monthlyBudget.toDomain(),
                    snap.ledgerTotals.map { it.toDomain() },
                    snap.recentEvents.map { it.toDomain() },
                    snap.accountsPreview.map { it.toDomain() },
                )
            }
        }

    override fun previewSplit(
        totalAmountInput: String,
        currency: String,
        shareCount: Int,
    ): DomainEvenSplitPreview =
        runCoreSafe {
            previewEvenSplit(totalAmountInput, currency, shareCount.coerceAtLeast(1).toUInt()).let { p ->
                DomainEvenSplitPreview(
                    p.currency,
                    p.totalMinor,
                    p.shareCount.toInt(),
                    p.sharesMinor,
                    p.hasRemainder,
                    p.summaryMessage,
                )
            }
        }
}

private fun DomainAccountType.toCore(): AccountType =
    when (this) {
        DomainAccountType.BANK -> AccountType.BANK
        DomainAccountType.CASH -> AccountType.CASH
        DomainAccountType.WALLET -> AccountType.WALLET
        DomainAccountType.SAVINGS -> AccountType.SAVINGS
    }

private fun AccountType.toDomain(): DomainAccountType =
    when (this) {
        AccountType.BANK -> DomainAccountType.BANK
        AccountType.CASH -> DomainAccountType.CASH
        AccountType.WALLET -> DomainAccountType.WALLET
        AccountType.SAVINGS -> DomainAccountType.SAVINGS
    }

internal fun DomainEventKind.toCore(): FinancialEventKind =
    when (this) {
        DomainEventKind.OPENING_BALANCE -> FinancialEventKind.OPENING_BALANCE
        DomainEventKind.INCOME -> FinancialEventKind.INCOME
        DomainEventKind.EXPENSE -> FinancialEventKind.EXPENSE
        DomainEventKind.TRANSFER -> FinancialEventKind.TRANSFER
        DomainEventKind.REFUND -> FinancialEventKind.REFUND
        DomainEventKind.SHARED_BILL -> FinancialEventKind.SHARED_BILL
        DomainEventKind.ADJUSTMENT -> FinancialEventKind.ADJUSTMENT
        DomainEventKind.PERSON_LINK -> FinancialEventKind.PERSON_LINK
    }

private fun FinancialEventKind.toDomain(): DomainEventKind =
    when (this) {
        FinancialEventKind.OPENING_BALANCE -> DomainEventKind.OPENING_BALANCE
        FinancialEventKind.INCOME -> DomainEventKind.INCOME
        FinancialEventKind.EXPENSE -> DomainEventKind.EXPENSE
        FinancialEventKind.TRANSFER -> DomainEventKind.TRANSFER
        FinancialEventKind.REFUND -> DomainEventKind.REFUND
        FinancialEventKind.SHARED_BILL -> DomainEventKind.SHARED_BILL
        FinancialEventKind.ADJUSTMENT -> DomainEventKind.ADJUSTMENT
        FinancialEventKind.PERSON_LINK -> DomainEventKind.PERSON_LINK
    }

private fun com.subdebt.core.AccountSummary.toDomain(): DomainAccountSummary =
    DomainAccountSummary(
        id,
        name,
        accountType.toDomain(),
        currency,
        maskedIdentifier,
        openingBalanceMinor,
        currentBalanceMinor,
        totalInflowMinor,
        totalOutflowMinor,
        isArchived,
        allowOverdraft,
        createdAtEpochMs,
        sortOrder,
    )

private fun com.subdebt.core.BudgetStatus.toDomain(): DomainBudgetStatus =
    DomainBudgetStatus(
        currency,
        monthKey,
        category,
        isMonthlyOverall,
        isConfigured,
        capMinor,
        netSpentMinor,
        remainingMinor,
        overByMinor,
        percentUsed.toInt(),
    )

private fun com.subdebt.core.FinancialEventView.toDomain(): DomainFinancialEvent =
    DomainFinancialEvent(
        id,
        kind.toDomain(),
        currency,
        grossAmountMinor,
        feeMinor,
        userShareMinor,
        refundedMinor,
        refundableMinor,
        effectiveDate,
        category,
        note,
        primaryAccountId,
        primaryAccountName,
        targetAccountId,
        targetAccountName,
        accountDeltaMinor,
        runningBalanceAfterMinor,
        relatedEventId,
        personObligationId,
        personPaymentId,
        splits.map { DomainCategorySplitView(it.category, it.amountMinor, it.isUserShare) },
        refundableCategories.map { DomainRefundableCategoryBalance(it.category, it.originalMinor, it.refundedMinor, it.refundableMinor) },
        participants.map { DomainSharedParticipantView(it.personId, it.personName, it.obligationId, it.amountMinor) },
        isReversed,
        createdAtEpochMs,
        sortOrder,
        merchant,
        paymentMethod,
        localTime,
    )
