package com.subdebt.nativeapp.data

import com.subdebt.core.CreatePlanCommand
import com.subdebt.core.ItemReminderMode
import com.subdebt.core.LedgerEngine
import com.subdebt.core.LinkExpenseToOccurrenceCommand
import com.subdebt.core.OccurrenceStatus
import com.subdebt.core.PlanKind
import com.subdebt.core.PlanLifecycleCommand
import com.subdebt.core.PlanScheduleKind
import com.subdebt.core.PlanStatus
import com.subdebt.core.RecordPlanPaymentCommand
import com.subdebt.core.ReminderChannel
import com.subdebt.core.ReminderRegistryEntry
import com.subdebt.core.SkipOccurrenceCommand
import com.subdebt.core.UnlinkPlanExpenseCommand
import com.subdebt.core.UpdatePlanCommand
import com.subdebt.core.UpdateReminderPreferencesCommand

internal class UniFfiPlansAdapter(
    private val engine: LedgerEngine,
) : PlansEnginePort,
    RemindersEnginePort {
    override fun createPlan(request: CreatePlanRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .createPlan(
                    CreatePlanCommand(
                        request.operationId,
                        request.name,
                        request.kind.toCore(),
                        request.scheduleKind.toCore(),
                        request.customIntervalDays?.toUInt(),
                        request.currency,
                        request.amountInput,
                        request.myShareInput,
                        request.isShared,
                        request.payerMode,
                        request.autoRenewExpected,
                        request.isTrial,
                        request.trialEndDate,
                        request.cutoffLocalTime,
                        request.firstDueDate,
                        request.accountId,
                        request.category,
                        request.note,
                        request.reminderMode.toCore(),
                        request.reminderLeadDays.map { it.coerceAtLeast(0).toUInt() },
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun updatePlan(request: UpdatePlanRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .updatePlan(
                    UpdatePlanCommand(
                        request.operationId,
                        request.planId,
                        request.name,
                        request.amountInput,
                        request.myShareInput,
                        request.nextDueDate,
                        request.cutoffLocalTime,
                        request.accountId,
                        request.category,
                        request.note,
                        request.reminderMode.toCore(),
                        request.reminderLeadDays.map { it.coerceAtLeast(0).toUInt() },
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun setPlanStatus(request: PlanLifecycleRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .setPlanStatus(
                    PlanLifecycleCommand(
                        request.operationId,
                        request.planId,
                        request.newStatus.toCore(),
                        request.detail,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun skipPlanOccurrence(request: SkipOccurrenceRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .skipPlanOccurrence(
                    SkipOccurrenceCommand(request.operationId, request.occurrenceId, request.createdAtEpochMs),
                ).toDomain()
        }

    override fun recordPlanPayment(request: RecordPlanPaymentRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .recordPlanPayment(
                    RecordPlanPaymentCommand(
                        request.operationId,
                        request.occurrenceId,
                        request.accountId,
                        request.amountInput,
                        request.effectiveDate,
                        request.note,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun linkExpenseToOccurrence(request: LinkExpenseToOccurrenceRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .linkExpenseToOccurrence(
                    LinkExpenseToOccurrenceCommand(
                        request.operationId,
                        request.occurrenceId,
                        request.eventId,
                        request.amountInput,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun unlinkPlanExpense(request: UnlinkPlanExpenseRequest): DomainCommandResult =
        runCoreSafe {
            engine
                .unlinkPlanExpense(
                    UnlinkPlanExpenseCommand(
                        request.operationId,
                        request.occurrenceId,
                        request.eventId,
                        request.createdAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun queryPlans(todayDate: String): DomainPlansSnapshot =
        runCoreSafe {
            engine.queryPlans(todayDate).let { s ->
                DomainPlansSnapshot(
                    s.revision.toLong(),
                    s.metrics.map {
                        DomainPlansCurrencyMetrics(
                            it.currency,
                            it.paidMonthlyEquivalentMinor,
                            it.conditionalTrialTotalMinor,
                            it.dueTodayMinor,
                            it.overdueMinor,
                            it.upcoming30dMinor,
                            it.activePaidCount.toInt(),
                            it.activeTrialCount.toInt(),
                        )
                    },
                    s.overdue.map { it.toDomain() },
                    s.dueToday.map { it.toDomain() },
                    s.upcoming.map { it.toDomain() },
                    s.inactive.map { it.toDomain() },
                )
            }
        }

    override fun queryPlanDetail(
        planId: String,
        todayDate: String,
    ): DomainPlanDetailSnapshot =
        runCoreSafe {
            engine.queryPlanDetail(planId, todayDate).let { d ->
                DomainPlanDetailSnapshot(
                    d.revision.toLong(),
                    d.plan.toDomain(),
                    d.occurrences.map { o ->
                        DomainPlanOccurrence(
                            o.id,
                            o.planId,
                            o.dueDate,
                            o.periodStartDate,
                            o.periodEndDate,
                            o.expectedAmountMinor,
                            o.paidMinor,
                            o.remainingMinor,
                            o.status.toDomain(),
                            o.isTrialEvent,
                            o.linkedEventIds,
                        )
                    },
                    d.lifecycleActions,
                )
            }
        }

    override fun getReminderPreferences(): DomainReminderPreferences =
        runCoreSafe {
            engine.getReminderPreferences().toDomain()
        }

    override fun updateReminderPreferences(request: UpdateReminderPreferencesRequest): DomainReminderPreferences =
        runCoreSafe {
            engine
                .updateReminderPreferences(
                    UpdateReminderPreferencesCommand(
                        request.masterEnabled,
                        request.billsRechargesEnabled,
                        request.subscriptionsTrialsEnabled,
                        request.debtsIOweEnabled,
                        request.creditsOwedToMeEnabled,
                        request.monthlyBudgetEnabled,
                        request.categoryBudgetEnabled,
                        request.preferredHour.toUInt(),
                        request.preferredMinute.toUInt(),
                        request.timezoneId,
                        request.updatedAtEpochMs,
                    ),
                ).toDomain()
        }

    override fun planReminders(
        nowEpochMs: Long,
        todayDate: String,
        tzOverride: String?,
    ): DomainReminderPlanSnapshot =
        runCoreSafe {
            engine.planReminders(nowEpochMs, todayDate, tzOverride).let { s ->
                DomainReminderPlanSnapshot(
                    s.revision.toLong(),
                    s.generation.toLong(),
                    s.preferences.toDomain(),
                    s.items.map { it.toDomain() },
                    s.groupedSlots.map { g ->
                        DomainGroupedAlarmSlot(
                            g.slotKey,
                            g.channel.toDomain(),
                            g.fireAtEpochMs,
                            g.generation.toLong(),
                            g.itemCount.toInt(),
                            g.logicalKeys,
                            g.summaryTitle,
                            g.summaryPrivateBody,
                            g.primaryRouteKind,
                            g.primaryItemId,
                        )
                    },
                    s.registry.map { r ->
                        DomainReminderRegistryEntry(
                            r.logicalKey,
                            r.channel.toDomain(),
                            r.fireAtEpochMs,
                            r.generation.toLong(),
                            r.isScheduled,
                            r.lastError,
                        )
                    },
                    s.pendingBudgetAlerts.map { b ->
                        DomainPendingBudgetAlert(
                            b.logicalKey,
                            b.currency,
                            b.monthKey,
                            b.category,
                            b.isMonthlyOverall,
                            b.stage.toInt(),
                            b.percentUsed.toInt(),
                            b.netSpentMinor,
                            b.capMinor,
                        )
                    },
                )
            }
        }

    override fun replaceReminderRegistry(
        entries: List<DomainReminderRegistryEntry>,
        updatedAtEpochMs: Long,
    ) = runCoreSafe {
        engine.replaceReminderRegistry(
            entries.map {
                ReminderRegistryEntry(
                    it.logicalKey,
                    it.channel.toCore(),
                    it.fireAtEpochMs,
                    it.generation.coerceAtLeast(0).toULong(),
                    it.isScheduled,
                    it.lastError,
                )
            },
            updatedAtEpochMs,
        )
    }

    override fun markReminderDelivered(
        logicalKey: String,
        deliveredAtEpochMs: Long,
    ) = runCoreSafe {
        engine.markReminderDelivered(logicalKey, deliveredAtEpochMs)
    }

    override fun checkDeliveryEligibility(
        logicalKey: String,
        expectedGeneration: Long,
        nowEpochMs: Long,
        todayDate: String,
        tzOverride: String?,
    ): DomainDeliveryEligibility =
        runCoreSafe {
            engine
                .checkDeliveryEligibility(
                    logicalKey,
                    expectedGeneration.coerceAtLeast(0).toULong(),
                    nowEpochMs,
                    todayDate,
                    tzOverride,
                ).let { e ->
                    DomainDeliveryEligibility(
                        e.allowed,
                        e.reason,
                        e.currentGeneration.toLong(),
                        e.item?.toDomain(),
                        e.activeGroupCount.toInt(),
                    )
                }
        }

    override fun consumeBudgetAlert(
        currency: String,
        monthKey: String,
        category: String,
        stage: Int,
    ) = runCoreSafe {
        engine.consumeBudgetAlert(currency, monthKey, category, stage.coerceAtLeast(0).toUInt())
    }
}

private fun DomainPlanKind.toCore(): PlanKind = PlanKind.valueOf(name)

private fun PlanKind.toDomain(): DomainPlanKind = DomainPlanKind.valueOf(name)

private fun DomainPlanScheduleKind.toCore(): PlanScheduleKind = PlanScheduleKind.valueOf(name)

private fun PlanScheduleKind.toDomain(): DomainPlanScheduleKind = DomainPlanScheduleKind.valueOf(name)

private fun DomainPlanStatus.toCore(): PlanStatus = PlanStatus.valueOf(name)

private fun PlanStatus.toDomain(): DomainPlanStatus = DomainPlanStatus.valueOf(name)

private fun OccurrenceStatus.toDomain(): DomainOccurrenceStatus = DomainOccurrenceStatus.valueOf(name)

private fun DomainItemReminderMode.toCore(): ItemReminderMode = ItemReminderMode.valueOf(name)

private fun ItemReminderMode.toDomain(): DomainItemReminderMode = DomainItemReminderMode.valueOf(name)

private fun DomainReminderChannel.toCore(): ReminderChannel = ReminderChannel.valueOf(name)

private fun ReminderChannel.toDomain(): DomainReminderChannel = DomainReminderChannel.valueOf(name)

private fun com.subdebt.core.PlanRecord.toDomain(): DomainPlanRecord =
    DomainPlanRecord(
        id,
        name,
        kind.toDomain(),
        scheduleKind.toDomain(),
        customIntervalDays?.toInt(),
        anchorDay?.toInt(),
        currency,
        amountMinor,
        myShareMinor,
        isShared,
        payerMode,
        autoRenewExpected,
        isTrial,
        trialEndDate,
        cutoffLocalTime,
        nextDueDate,
        accountId,
        category,
        note,
        status.toDomain(),
        reminderMode.toDomain(),
        reminderLeadDays.map { it.toInt() },
        remainingDueMinor,
        activeOccurrenceId,
        isOverdue,
        isDueToday,
        brandId,
        paymentMethod,
        cancelUrl,
        autoRecord,
    )

private fun com.subdebt.core.ReminderPreferences.toDomain(): DomainReminderPreferences =
    DomainReminderPreferences(
        masterEnabled,
        billsRechargesEnabled,
        subscriptionsTrialsEnabled,
        debtsIOweEnabled,
        creditsOwedToMeEnabled,
        monthlyBudgetEnabled,
        categoryBudgetEnabled,
        preferredHour.toInt(),
        preferredMinute.toInt(),
        timezoneId,
        generation.toLong(),
        updatedAtEpochMs,
    )

private fun com.subdebt.core.PlannedReminder.toDomain(): DomainPlannedReminder =
    DomainPlannedReminder(
        logicalKey,
        channel.toDomain(),
        fireAtEpochMs,
        fireDate,
        dueDate,
        itemId,
        occurrenceId,
        stage,
        title,
        privateBody,
        amountMinor,
        currency,
        generation.toLong(),
        routeKind,
    )
