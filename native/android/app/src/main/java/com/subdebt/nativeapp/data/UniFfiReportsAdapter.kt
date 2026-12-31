package com.subdebt.nativeapp.data

import com.subdebt.core.CsvImportBatchRequest
import com.subdebt.core.CsvImportRowInput
import com.subdebt.core.LedgerEngine
import com.subdebt.core.ManualFxRateRecord
import com.subdebt.core.ReportRequest
import com.subdebt.core.calculateEmi as coreCalculateEmi
import com.subdebt.core.calculatePayoff as coreCalculatePayoff
import com.subdebt.core.convertManualFx as coreConvertManualFx

internal class UniFfiReportsAdapter(
    private val engine: LedgerEngine,
) : ReportsEnginePort {
    private val moneyAdapter = UniFfiMoneyAdapter(engine)
    private val peopleAdapter = UniFfiPeopleAdapter(engine)

    override fun queryReport(request: DomainReportRequest): DomainReportSnapshot =
        runCoreSafe {
            engine.queryReport(request.toCore()).let { r ->
                DomainReportSnapshot(
                    r.revision.toLong(),
                    r.currency,
                    r.dateFrom,
                    r.dateTo,
                    r.openingBalanceMinor,
                    r.closingBalanceMinor,
                    r.grossExpenseMinor,
                    r.refundsMinor,
                    r.netSpentMinor,
                    r.feesMinor,
                    r.incomeMinor,
                    r.transferPrincipalNetMinor,
                    r.adjustmentsNetMinor,
                    r.netReceivablesChangeMinor,
                    r.recordedSurplusMinor,
                    r.hasHistory,
                    r.categories.map {
                        DomainCategoryBreakdownRow(
                            it.category,
                            it.grossExpenseMinor,
                            it.refundedMinor,
                            it.netSpentMinor,
                            it.sharePercent.toInt(),
                            it.entryCount.toInt(),
                        )
                    },
                    r.dailySeries.map {
                        DomainDailySeriesPoint(
                            it.date,
                            it.grossExpenseMinor,
                            it.refundMinor,
                            it.netSpentMinor,
                            it.incomeMinor,
                            it.expenseCount.toInt(),
                            it.hasRecords,
                        )
                    },
                    r.events.map { it.toDomainEvent() },
                    r.forecast12m.map {
                        DomainForecastMonthRow(
                            it.monthKey,
                            it.knownChargesMinor,
                            it.conditionalTrialMinor,
                            it.itemCount.toInt(),
                        )
                    },
                )
            }
        }

    override fun queryDailyDiary(
        currency: String,
        date: String,
        tzId: String,
    ): DomainDailyDiarySnapshot =
        runCoreSafe {
            engine.queryDailyDiary(currency, date, tzId).let { d ->
                DomainDailyDiarySnapshot(
                    d.revision.toLong(),
                    d.date,
                    d.currency,
                    d.grossExpenseMinor,
                    d.refundsMinor,
                    d.netSpentMinor,
                    d.expenseCount.toInt(),
                    d.hasRecords,
                    d.entries.map { it.toDomainEvent() },
                    d.categories.map {
                        DomainCategoryBreakdownRow(
                            it.category,
                            it.grossExpenseMinor,
                            it.refundedMinor,
                            it.netSpentMinor,
                            it.sharePercent.toInt(),
                            it.entryCount.toInt(),
                        )
                    },
                )
            }
        }

    override fun queryPersonStatement(
        personId: String,
        currency: String,
        dateFrom: String,
        dateTo: String,
    ): DomainPersonStatement =
        runCoreSafe {
            engine.queryPersonStatement(personId, currency, dateFrom, dateTo).let { s ->
                val detail = peopleAdapter.queryPersonDetail(personId, dateTo, 0, 0)
                DomainPersonStatement(
                    s.revision.toLong(),
                    s.personId,
                    s.displayName,
                    s.currency,
                    s.dateFrom,
                    s.dateTo,
                    s.openingNetMinor,
                    s.closingNetMinor,
                    s.openReceivableMinor,
                    s.openPayableMinor,
                    detail.timeline.filter { it.currency == s.currency && it.effectiveDate >= s.dateFrom && it.effectiveDate <= s.dateTo },
                    detail.openObligations.filter { it.currency == s.currency && it.effectiveDate <= s.dateTo },
                )
            }
        }

    override fun queryAccountStatement(
        accountId: String,
        dateFrom: String,
        dateTo: String,
    ): DomainAccountStatement =
        runCoreSafe {
            engine.queryAccountStatement(accountId, dateFrom, dateTo).let { s ->
                val pb = moneyAdapter.queryAccountPassbook(accountId, null, 0, 0)
                DomainAccountStatement(
                    s.revision.toLong(),
                    pb.account,
                    s.dateFrom,
                    s.dateTo,
                    s.openingBalanceMinor,
                    s.closingBalanceMinor,
                    s.depositsMinor,
                    s.withdrawalsMinor,
                    s.feesMinor,
                    s.adjustmentsMinor,
                    s.events.map { it.toDomainEvent() },
                )
            }
        }

    override fun addReceiptAttachment(
        eventId: String,
        relativePath: String,
        mimeType: String,
        byteSize: Long,
        displayName: String,
        createdAtEpochMs: Long,
    ): DomainReceiptAttachment =
        runCoreSafe {
            engine
                .addReceiptAttachment(
                    eventId,
                    relativePath,
                    mimeType,
                    byteSize.coerceAtLeast(0).toULong(),
                    displayName,
                    createdAtEpochMs,
                ).toDomain()
        }

    override fun listReceiptAttachments(eventId: String): List<DomainReceiptAttachment> =
        runCoreSafe {
            engine.listReceiptAttachments(eventId).map { it.toDomain() }
        }

    override fun deleteReceiptAttachment(attachmentId: String) =
        runCoreSafe {
            engine.deleteReceiptAttachment(attachmentId)
        }

    override fun upsertManualFxRate(rate: DomainManualFxRate) =
        runCoreSafe {
            engine.upsertManualFxRate(
                ManualFxRateRecord(rate.baseCurrency, rate.quoteCurrency, rate.rateScaled, rate.asOfDate, rate.note, rate.updatedAtEpochMs),
            )
        }

    override fun listManualFxRates(): List<DomainManualFxRate> =
        runCoreSafe {
            engine.listManualFxRates().map {
                DomainManualFxRate(it.baseCurrency, it.quoteCurrency, it.rateScaled, it.asOfDate, it.note, it.updatedAtEpochMs)
            }
        }

    override fun saveReportPreset(
        name: String,
        configJson: String,
        ts: Long,
    ): DomainReportPreset =
        runCoreSafe {
            engine.saveReportPreset(name, configJson, ts).let { DomainReportPreset(it.id, it.name, it.configJson, it.updatedAtEpochMs) }
        }

    override fun listReportPresets(): List<DomainReportPreset> =
        runCoreSafe {
            engine.listReportPresets().map { DomainReportPreset(it.id, it.name, it.configJson, it.updatedAtEpochMs) }
        }

    override fun exportReportCsv(
        request: DomainReportRequest,
        maskNames: Boolean,
    ): String =
        runCoreSafe {
            engine.exportReportCsv(request.toCore(), maskNames)
        }

    override fun importCsvBatch(request: DomainCsvImportRequest): DomainCsvImportResult =
        runCoreSafe {
            engine
                .importCsvBatch(
                    CsvImportBatchRequest(
                        request.batchId,
                        request.sourceName,
                        request.accountId,
                        request.currency,
                        request.rows.map {
                            CsvImportRowInput(
                                it.rowKey,
                                it.effectiveDate,
                                it.kind,
                                it.currency,
                                it.amountInput,
                                it.category,
                                it.note,
                            )
                        },
                        request.createdAtEpochMs,
                    ),
                ).let {
                    DomainCsvImportResult(
                        it.batchId,
                        it.importedCount.toInt(),
                        it.skippedCount.toInt(),
                        it.failedCount.toInt(),
                        it.errors,
                        it.netTotalMinor,
                    )
                }
        }

    override fun calculateEmi(
        principalMinor: Long,
        annualRateBps: Int,
        months: Int,
    ): DomainEmiResult =
        runCoreSafe {
            coreCalculateEmi(principalMinor, annualRateBps.coerceAtLeast(0).toUInt(), months.coerceAtLeast(1).toUInt()).let {
                DomainEmiResult(
                    it.monthlyEmiMinor,
                    it.totalPaymentMinor,
                    it.totalInterestMinor,
                    it.finalInstallmentMinor,
                    it.months.toInt(),
                )
            }
        }

    override fun calculatePayoff(
        principalMinor: Long,
        annualRateBps: Int,
        monthlyPaymentMinor: Long,
    ): DomainPayoffResult =
        runCoreSafe {
            coreCalculatePayoff(principalMinor, annualRateBps.coerceAtLeast(0).toUInt(), monthlyPaymentMinor).let {
                DomainPayoffResult(it.monthsToPayoff.toInt(), it.totalPaidMinor, it.totalInterestMinor, it.finalPaymentMinor)
            }
        }

    override fun convertManualFx(
        amountMinor: Long,
        rateScaled: Long,
    ): Long =
        runCoreSafe {
            coreConvertManualFx(amountMinor, rateScaled)
        }
}

private fun DomainReportRequest.toCore(): ReportRequest =
    ReportRequest(currency, dateFrom, dateTo, accountId, category, personId, search, timezoneId, includeReversed, kindFilter?.toCore())

private fun com.subdebt.core.ReceiptAttachmentRecord.toDomain(): DomainReceiptAttachment =
    DomainReceiptAttachment(id, eventId, relativePath, mimeType, byteSize.toLong(), displayName, createdAtEpochMs)

private fun com.subdebt.core.FinancialEventView.toDomainEvent(): DomainFinancialEvent =
    DomainFinancialEvent(
        id,
        DomainEventKind.valueOf(kind.name),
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
