package com.subdebt.nativeapp

import com.subdebt.nativeapp.data.DomainGroupedAlarmSlot
import com.subdebt.nativeapp.data.DomainPendingBudgetAlert
import com.subdebt.nativeapp.data.DomainPlannedReminder
import com.subdebt.nativeapp.data.DomainReminderChannel
import com.subdebt.nativeapp.data.DomainReminderPlanSnapshot
import com.subdebt.nativeapp.data.DomainReminderPreferences
import com.subdebt.nativeapp.data.DomainReminderRegistryEntry
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.UpdateReminderPreferencesRequest
import com.subdebt.nativeapp.reminders.ReminderNotifierPort
import com.subdebt.nativeapp.reminders.ReminderReconciler
import com.subdebt.nativeapp.reminders.ReminderSchedulerPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlansAndRemindersTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun raceFiftySavesAndMasterOffLeavesNoScheduledOrVisibleReminders() =
        runTest {
            val port = ScriptedReminderPort()
            val repo = LedgerRepository({ port }, dispatcher)
            val scheduler = FakeScheduler()
            val notifier = FakeNotifier()
            val reconciler = ReminderReconciler(repo, scheduler, notifier, { 1_000L }, { "2027-01-10" }, { "Asia/Kolkata" })

            val jobs = (1..50).map { async { reconciler.reconcile() } }
            jobs.awaitAll()
            assertEquals(1, scheduler.scheduled.size)

            val staleGen = port.getReminderPreferences().generation
            port.updateReminderPreferences(
                UpdateReminderPreferencesRequest(false, true, true, true, true, true, true, 9, 0, "Asia/Kolkata", 2_000L),
            )
            val lateFired = reconciler.handleAlarmFired("slot:1", listOf("plan:1:2027-01-12:lead_1"), "bills_recharges", staleGen)
            assertFalse(lateFired)

            val offResult = reconciler.reconcile().getOrThrow()
            assertEquals(0, offResult.scheduledCount)
            assertTrue(scheduler.scheduled.isEmpty())
            assertTrue(notifier.posted.isEmpty())

            port.updateReminderPreferences(
                UpdateReminderPreferencesRequest(true, true, true, true, true, true, true, 9, 0, "Asia/Kolkata", 3_000L),
            )
            val reEnabled = reconciler.reconcile().getOrThrow()
            assertEquals(1, reEnabled.scheduledCount)
        }

    @Test
    fun rejectedScheduleAndMutedChannelReportStatusSafely() =
        runTest {
            val port = ScriptedReminderPort()
            val repo = LedgerRepository({ port }, dispatcher)
            val scheduler = FakeScheduler(rejectSchedules = true, mutedChannel = true)
            val notifier = FakeNotifier()
            val reconciler = ReminderReconciler(repo, scheduler, notifier, { 1_000L }, { "2027-01-10" }, { "Asia/Kolkata" })

            val res = reconciler.reconcile().getOrThrow()
            assertEquals(1, res.failedCount)
            assertTrue(port.savedRegistry.any { !it.isScheduled && it.lastError != null })

            val fired = reconciler.handleAlarmFired("slot:1", listOf("plan:1:2027-01-12:lead_1"), "bills_recharges", 1L)
            assertFalse(fired)
            assertTrue(notifier.posted.isEmpty())
        }

    @Test
    fun rebootForcesReregisterEvenWithExistingRegistry() =
        runTest {
            val port = ScriptedReminderPort()
            val repo = LedgerRepository({ port }, dispatcher)
            val scheduler = FakeScheduler()
            val notifier = FakeNotifier()
            val reconciler = ReminderReconciler(repo, scheduler, notifier, { 1_000L }, { "2027-01-10" }, { "Asia/Kolkata" })

            reconciler.reconcile().getOrThrow()
            scheduler.scheduled.clear()
            val repaired = reconciler.reconcile(forceReregister = true).getOrThrow()
            assertEquals(1, repaired.scheduledCount)
            assertEquals(1, scheduler.scheduled.size)
        }

    private class FakeScheduler(
        private val rejectSchedules: Boolean = false,
        private val mutedChannel: Boolean = false,
        private val canPost: Boolean = true,
    ) : ReminderSchedulerPort {
        val scheduled = linkedMapOf<String, DomainGroupedAlarmSlot>()

        override fun scheduleSlot(slot: DomainGroupedAlarmSlot): Result<Unit> =
            if (rejectSchedules) {
                Result.failure(SecurityException("os_rejected"))
            } else {
                scheduled[slot.slotKey] = slot
                Result.success(Unit)
            }

        override fun cancelSlot(slotKey: String) {
            scheduled.remove(slotKey)
        }

        override fun currentScheduledKeys(): Set<String> = scheduled.keys.toSet()

        override fun canPostNotifications(): Boolean = canPost

        override fun isChannelMuted(channelId: String): Boolean = mutedChannel
    }

    private class FakeNotifier : ReminderNotifierPort {
        val posted = mutableListOf<String>()

        override fun ensureChannels() = Unit

        override fun postSlot(
            slot: DomainGroupedAlarmSlot,
            title: String,
            body: String,
        ) {
            posted.add(slot.slotKey)
        }

        override fun postBudgetAlert(
            alert: DomainPendingBudgetAlert,
            title: String,
            body: String,
        ) {
            posted.add(alert.logicalKey)
        }

        override fun postTestReminder(): Boolean = true

        override fun dismiss(slotKey: String) {
            posted.remove(slotKey)
        }

        override fun dismissTestReminder() = Unit

        override fun dismissAllOwned() {
            posted.clear()
        }
    }

    private class ScriptedReminderPort : com.subdebt.nativeapp.data.LedgerEnginePort by LedgerViewModelTest.FakeLedgerPort() {
        var prefs = DomainReminderPreferences()
        var savedRegistry: List<DomainReminderRegistryEntry> = emptyList()
        private val item =
            DomainPlannedReminder(
                "plan:1:2027-01-12:lead_1",
                DomainReminderChannel.BILLS_RECHARGES,
                50_000L,
                "2027-01-11",
                "2027-01-12",
                "1",
                "occ1",
                "lead_1",
                "Fiber due",
                "Upcoming payment reminder",
                69900L,
                "INR",
                1L,
                "plan",
            )
        private val slot =
            DomainGroupedAlarmSlot(
                "slot:1",
                DomainReminderChannel.BILLS_RECHARGES,
                50_000L,
                1L,
                1,
                listOf(item.logicalKey),
                item.title,
                item.privateBody,
                "plan",
                "1",
            )

        override fun getReminderPreferences(): DomainReminderPreferences = prefs

        override fun updateReminderPreferences(request: UpdateReminderPreferencesRequest): DomainReminderPreferences {
            prefs =
                prefs.copy(
                    masterEnabled = request.masterEnabled,
                    generation = prefs.generation + 1,
                    updatedAtEpochMs = request.updatedAtEpochMs,
                )
            return prefs
        }

        override fun planReminders(
            nowEpochMs: Long,
            todayDate: String,
            tzOverride: String?,
        ): DomainReminderPlanSnapshot =
            DomainReminderPlanSnapshot(
                1L,
                prefs.generation,
                prefs,
                if (prefs.masterEnabled) listOf(item.copy(generation = prefs.generation)) else emptyList(),
                if (prefs.masterEnabled) listOf(slot.copy(generation = prefs.generation)) else emptyList(),
                savedRegistry,
                emptyList(),
            )

        override fun replaceReminderRegistry(
            entries: List<DomainReminderRegistryEntry>,
            updatedAtEpochMs: Long,
        ) {
            savedRegistry = entries
        }

        override fun checkDeliveryEligibility(
            logicalKey: String,
            expectedGeneration: Long,
            nowEpochMs: Long,
            todayDate: String,
            tzOverride: String?,
        ) = if (!prefs.masterEnabled || expectedGeneration < prefs.generation) {
            com.subdebt.nativeapp.data
                .DomainDeliveryEligibility(false, "stale_or_off", prefs.generation, null, 0)
        } else {
            com.subdebt.nativeapp.data.DomainDeliveryEligibility(
                true,
                "eligible",
                prefs.generation,
                item.copy(generation = prefs.generation),
                1,
            )
        }
    }
}
