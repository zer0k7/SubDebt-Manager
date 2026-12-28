package com.subdebt.nativeapp.reminders

import com.subdebt.nativeapp.data.DomainGroupedAlarmSlot
import com.subdebt.nativeapp.data.DomainReminderChannel
import com.subdebt.nativeapp.data.DomainReminderRegistryEntry
import com.subdebt.nativeapp.data.LedgerRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

data class ReconcileResult(
    val generation: Long,
    val scheduledCount: Int,
    val cancelledCount: Int,
    val failedCount: Int,
    val lastError: String?,
)

class ReminderReconciler(
    private val repository: LedgerRepository,
    private val scheduler: ReminderSchedulerPort,
    private val notifier: ReminderNotifierPort,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val todayProvider: () -> String = { LocalDate.now().toString() },
    private val zoneIdProvider: () -> String = { ZoneId.systemDefault().id },
) {
    private val mutex = Mutex()

    suspend fun reconcile(forceReregister: Boolean = false): Result<ReconcileResult> =
        mutex.withLock {
            runCatching {
                val now = nowProvider()
                val today = todayProvider()
                val tz = zoneIdProvider()
                val plan = repository.planReminders(now, today, tz).getOrThrow()

                val desiredSlots =
                    if (plan.preferences.masterEnabled) {
                        plan.groupedSlots.take(ReminderConstants.MAX_SCHEDULED_SLOTS)
                    } else {
                        emptyList()
                    }
                val desiredMap = desiredSlots.associateBy { it.slotKey }
                val existingRegistry = plan.registry.associateBy { it.logicalKey }
                val existingOsKeys = scheduler.currentScheduledKeys()

                var cancelled = 0
                val toCancel = (existingRegistry.keys + existingOsKeys) - desiredMap.keys
                for (oldKey in toCancel) {
                    scheduler.cancelSlot(oldKey)
                    notifier.dismiss(oldKey)
                    cancelled++
                }
                if (!plan.preferences.masterEnabled) {
                    notifier.dismissAllOwned()
                }

                var scheduled = 0
                var failed = 0
                var lastError: String? = null
                val newRegistry = mutableListOf<DomainReminderRegistryEntry>()

                for (slot in desiredSlots) {
                    val prev = existingRegistry[slot.slotKey]
                    val unchanged =
                        !forceReregister &&
                            prev != null &&
                            prev.isScheduled &&
                            prev.fireAtEpochMs == slot.fireAtEpochMs &&
                            prev.generation == slot.generation &&
                            slot.slotKey in existingOsKeys

                    if (unchanged) {
                        newRegistry.add(prev)
                        scheduled++
                        continue
                    }

                    val res = scheduler.scheduleSlot(slot)
                    if (res.isSuccess) {
                        scheduled++
                        newRegistry.add(
                            DomainReminderRegistryEntry(
                                logicalKey = slot.slotKey,
                                channel = slot.channel,
                                fireAtEpochMs = slot.fireAtEpochMs,
                                generation = slot.generation,
                                isScheduled = true,
                                lastError = null,
                            ),
                        )
                    } else {
                        failed++
                        val err = res.exceptionOrNull()?.message ?: "schedule_rejected"
                        lastError = err
                        newRegistry.add(
                            DomainReminderRegistryEntry(
                                logicalKey = slot.slotKey,
                                channel = slot.channel,
                                fireAtEpochMs = slot.fireAtEpochMs,
                                generation = slot.generation,
                                isScheduled = false,
                                lastError = err,
                            ),
                        )
                    }
                }

                repository.replaceReminderRegistry(newRegistry, now)
                emitPendingBudgetAlerts(plan.pendingBudgetAlerts, plan.preferences.masterEnabled)
                ReconcileResult(plan.generation, scheduled, cancelled, failed, lastError)
            }
        }

    suspend fun handleAlarmFired(
        slotKey: String,
        logicalKeys: List<String>,
        channelId: String,
        expectedGeneration: Long,
    ): Boolean =
        mutex.withLock {
            val now = nowProvider()
            val today = todayProvider()
            val tz = zoneIdProvider()
            val eligibleItems = mutableListOf<com.subdebt.nativeapp.data.DomainPlannedReminder>()
            for (key in logicalKeys) {
                val check = repository.checkDeliveryEligibility(key, expectedGeneration, now, today, tz).getOrNull()
                if (check != null && check.allowed && check.item != null) {
                    eligibleItems.add(check.item)
                }
            }
            if (eligibleItems.isEmpty()) {
                notifier.dismiss(slotKey)
                return@withLock false
            }
            val channel =
                DomainReminderChannel.entries.firstOrNull { it.id == channelId }
                    ?: eligibleItems.first().channel
            val resolvedChannelId = ReminderCopy.channelId(channel)
            if (!scheduler.canPostNotifications() || scheduler.isChannelMuted(resolvedChannelId)) {
                return@withLock false
            }
            val first = eligibleItems.first()
            val slot =
                DomainGroupedAlarmSlot(
                    slotKey = slotKey,
                    channel = channel,
                    fireAtEpochMs = first.fireAtEpochMs,
                    generation = expectedGeneration,
                    itemCount = eligibleItems.size,
                    logicalKeys = eligibleItems.map { it.logicalKey },
                    summaryTitle = first.title,
                    summaryPrivateBody = first.privateBody,
                    primaryRouteKind = if (eligibleItems.size == 1) first.routeKind else "plans",
                    primaryItemId = first.itemId,
                )
            val (title, body) = ReminderCopy.slotContent(slot, eligibleItems)
            notifier.postSlot(slot, title, body)
            for (item in eligibleItems) {
                repository.markReminderDelivered(item.logicalKey, now)
            }
            true
        }

    private suspend fun emitPendingBudgetAlerts(
        alerts: List<com.subdebt.nativeapp.data.DomainPendingBudgetAlert>,
        masterEnabled: Boolean,
    ) {
        if (!masterEnabled || alerts.isEmpty()) return
        if (!scheduler.canPostNotifications() || scheduler.isChannelMuted(ReminderConstants.CHANNEL_BUDGETS)) {
            return
        }
        for (alert in alerts) {
            val (title, body) = ReminderCopy.budgetAlertContent(alert)
            notifier.postBudgetAlert(alert, title, body)
            repository.consumeBudgetAlert(alert.currency, alert.monthKey, alert.category, alert.stage)
        }
    }
}
