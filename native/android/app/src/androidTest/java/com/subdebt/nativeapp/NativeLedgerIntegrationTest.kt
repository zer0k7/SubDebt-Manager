package com.subdebt.nativeapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subdebt.nativeapp.data.CreateAccountRequest
import com.subdebt.nativeapp.data.CreatePersonRequest
import com.subdebt.nativeapp.data.CreatePlanRequest
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainOverpaymentChoice
import com.subdebt.nativeapp.data.DomainPeopleFilter
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.data.DomainSharedParticipantInput
import com.subdebt.nativeapp.data.RecordEntryRequest
import com.subdebt.nativeapp.data.RecordExpenseRequest
import com.subdebt.nativeapp.data.RecordIncomeRequest
import com.subdebt.nativeapp.data.RecordLinkedPersonEntryRequest
import com.subdebt.nativeapp.data.RecordPlanPaymentRequest
import com.subdebt.nativeapp.data.RecordRefundRequest
import com.subdebt.nativeapp.data.RecordSharedBillRequest
import com.subdebt.nativeapp.data.RecordTransferRequest
import com.subdebt.nativeapp.data.ReverseFinancialEventRequest
import com.subdebt.nativeapp.data.ReversePaymentRequest
import com.subdebt.nativeapp.data.SetBudgetRequest
import com.subdebt.nativeapp.data.UniFfiLedgerPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class NativeLedgerIntegrationTest {
    @Test
    fun kotlinToRustToSqliteAcceptanceAndReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = File(context.cacheDir, "integration_phase1_${System.nanoTime()}.db")
        try {
            val port = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val a = port.createPerson(CreatePersonRequest("int-pa", "Person A", null, 1L)).createdEntityId!!
            val b = port.createPerson(CreatePersonRequest("int-pb", "Person B", null, 2L)).createdEntityId!!
            val c = port.createPerson(CreatePersonRequest("int-pc", "Person C", null, 3L)).createdEntityId!!
            val d = port.createPerson(CreatePersonRequest("int-pd", "Person D", null, 4L)).createdEntityId!!
            val e = port.createPerson(CreatePersonRequest("int-pe", "Person E", null, 5L)).createdEntityId!!
            val f = port.createPerson(CreatePersonRequest("int-pf", "Person F", null, 6L)).createdEntityId!!

            val aOb = port.recordEntry(newOb("int-a1", a, DomainDirection.GOT, "5000", "2026-11-01", 10L)).createdEntityId!!
            port.recordEntry(target("int-a2", a, DomainDirection.GAVE, "1550", aOb, "2026-11-10", 11L))
            port.recordEntry(target("int-a3", a, DomainDirection.GAVE, "1000", aOb, "2026-11-20", 12L))

            val bOb1 = port.recordEntry(newOb("int-b1", b, DomainDirection.GAVE, "3500", "2026-10-01", 20L)).createdEntityId!!
            port.recordEntry(target("int-b2", b, DomainDirection.GOT, "1200", bOb1, "2026-10-10", 21L))
            port.recordEntry(target("int-b3", b, DomainDirection.GOT, "800", bOb1, "2026-10-20", 22L))
            val bOb2 = port.recordEntry(newOb("int-b4", b, DomainDirection.GAVE, "3800", "2026-11-05", 23L)).createdEntityId!!
            port.recordEntry(target("int-b5", b, DomainDirection.GOT, "697", bOb2, "2026-11-15", 24L))
            port.recordEntry(newOb("int-b6", b, DomainDirection.GOT, "650", "2026-11-25", 25L))

            val cOb = port.recordEntry(newOb("int-c1", c, DomainDirection.GOT, "3200", "2026-10-15", 30L)).createdEntityId!!
            port.recordEntry(target("int-c2", c, DomainDirection.GAVE, "1200", cOb, "2026-11-02", 31L))

            val dOb1 = port.recordEntry(newOb("int-d1", d, DomainDirection.GAVE, "4200", "2026-10-05", 40L)).createdEntityId!!
            port.recordEntry(target("int-d2", d, DomainDirection.GOT, "2200", dOb1, "2026-10-25", 41L))
            val dOb2 = port.recordEntry(newOb("int-d3", d, DomainDirection.GOT, "450", "2026-11-01", 42L)).createdEntityId!!
            port.recordEntry(target("int-d4", d, DomainDirection.GAVE, "450", dOb2, "2026-11-03", 43L))

            port.recordEntry(newOb("int-e1", e, DomainDirection.GAVE, "8500", "2026-11-12", 50L))

            val fOb = port.recordEntry(newOb("int-f1", f, DomainDirection.GAVE, "2500", "2026-09-01", 60L)).createdEntityId!!
            port.recordEntry(target("int-f2", f, DomainDirection.GOT, "2500", fOb, "2026-09-20", 61L))

            val openSnap = port.queryPeople(null, DomainPeopleFilter.ALL, "2026-12-28", 50, 0)
            val inr = openSnap.totals.first { it.currency == "INR" }
            assertEquals(1_510_300L, inr.grossToCollectMinor)
            assertEquals(510_000L, inr.grossToPayMinor)
            assertEquals(1_445_300L, inr.personNetToCollectMinor)
            assertEquals(445_000L, inr.personNetToPayMinor)
            assertEquals(1_000_300L, inr.netMinor)

            val payCmd = target("int-d-final", d, DomainDirection.GOT, "2000", dOb1, "2026-12-20", 100L)
            val payRes = port.recordEntry(payCmd)
            assertTrue(port.recordEntry(payCmd).replayed)

            port.reversePayment(ReversePaymentRequest("int-d-rev", payRes.createdEntityId!!, "Undo", 101L))
            val reopened = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val restored = reopened.queryPeople(null, DomainPeopleFilter.ALL, "2026-12-28", 50, 0)
            assertEquals(1_510_300L, restored.totals.first { it.currency == "INR" }.grossToCollectMinor)
        } finally {
            cleanupDb(dbFile)
        }
    }

    @Test
    fun phase2EndToEndMoneyVectorAcrossUniFfiAndReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = File(context.cacheDir, "integration_phase2_${System.nanoTime()}.db")
        try {
            val port = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val bank =
                port
                    .createAccount(
                        CreateAccountRequest("p2-b", "Bank", DomainAccountType.BANK, "INR", null, "10000", "2026-12-01", false, 1L),
                    ).createdEntityId!!
            val cash =
                port
                    .createAccount(
                        CreateAccountRequest("p2-c", "Cash", DomainAccountType.CASH, "INR", null, "1000", "2026-12-01", false, 2L),
                    ).createdEntityId!!
            port.setBudget(SetBudgetRequest("p2-cap", "INR", "2026-12", null, "2000", 3L))
            port.recordIncome(RecordIncomeRequest("p2-inc", bank, "INR", "5000", "2026-12-02", "Salary", null, 4L))
            port.recordTransfer(RecordTransferRequest("p2-xf", bank, cash, "INR", "2000", null, "2026-12-03", null, 5L))
            val groc =
                port
                    .recordExpense(
                        RecordExpenseRequest("p2-exp", cash, "INR", "800", "2026-12-04", "Groceries", null, emptyList(), 6L),
                    ).createdEntityId!!
            port.recordRefund(RecordRefundRequest("p2-ref", groc, cash, "200", "2026-12-05", null, emptyList(), 7L))
            val p1 = port.createPerson(CreatePersonRequest("p2-p1", "P1", null, 8L)).createdEntityId!!
            val p2 = port.createPerson(CreatePersonRequest("p2-p2", "P2", null, 9L)).createdEntityId!!
            port.recordSharedBill(
                RecordSharedBillRequest(
                    "p2-bill",
                    bank,
                    "INR",
                    "900",
                    "300",
                    "2026-12-06",
                    "Dining",
                    null,
                    listOf(DomainSharedParticipantInput(p1, "300"), DomainSharedParticipantInput(p2, "300")),
                    10L,
                ),
            )
            port.recordLinkedPersonEntry(
                RecordLinkedPersonEntryRequest(
                    "p2-col",
                    p1,
                    bank,
                    DomainDirection.GOT,
                    "INR",
                    "125",
                    "2026-12-07",
                    null,
                    null,
                    false,
                    DomainSettlementMode.FIFO_OLDEST_FIRST,
                    null,
                    DomainOverpaymentChoice.REJECT,
                    11L,
                ),
            )

            val reopened = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val overview = reopened.queryOverview("INR", "2026-12", "2026-12-28")
            assertEquals(1_462_500L, overview.totalFundsMinor)
            assertEquals(90_000L, overview.monthNetSpentMinor)
            assertEquals(500_000L, overview.monthIncomeMinor)
            assertEquals(45, overview.monthlyBudget.percentUsed)
            assertEquals(110_000L, overview.monthlyBudget.remainingMinor)
            assertEquals(47_500L, overview.ledgerTotals.first().grossToCollectMinor)

            val lastEventId =
                reopened
                    .queryAccountPassbook(bank, null, 10, 0)
                    .events
                    .first()
                    .id
            reopened.reverseFinancialEvent(ReverseFinancialEventRequest("p2-rev", lastEventId, "Undo", 20L))
            assertEquals(
                60_000L,
                reopened
                    .queryOverview("INR", "2026-12", "2026-12-28")
                    .ledgerTotals
                    .first()
                    .grossToCollectMinor,
            )
        } finally {
            cleanupDb(dbFile)
        }
    }

    @Test
    fun phase3PlansAndRemindersAcrossUniFfiAndReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = File(context.cacheDir, "integration_phase3_${System.nanoTime()}.db")
        try {
            val port = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val bank =
                port
                    .createAccount(
                        CreateAccountRequest("p3-b", "Bank", DomainAccountType.BANK, "INR", null, "5000", "2027-01-01", false, 1L),
                    ).createdEntityId!!
            val billId =
                port
                    .createPlan(
                        CreatePlanRequest(
                            "p3-bill",
                            "Electricity",
                            DomainPlanKind.BILL,
                            DomainPlanScheduleKind.ONE_OFF,
                            null,
                            "INR",
                            "1200",
                            null,
                            false,
                            "self",
                            false,
                            false,
                            null,
                            null,
                            "2027-01-20",
                            bank,
                            "Bills",
                            null,
                            DomainItemReminderMode.BOTH,
                            emptyList(),
                            2L,
                        ),
                    ).createdEntityId!!
            val occId = port.queryPlanDetail(billId, "2027-01-10").plan.activeOccurrenceId!!
            port.recordPlanPayment(RecordPlanPaymentRequest("p3-pay1", occId, bank, "500", "2027-01-12", null, 3L))
            val reopened = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            assertEquals(70_000L, reopened.queryPlanDetail(billId, "2027-01-12").plan.remainingDueMinor)
            assertEquals(
                450_000L,
                reopened
                    .queryAccounts()
                    .accounts
                    .first()
                    .currentBalanceMinor,
            )
            assertTrue(reopened.planReminders(1_799_550_000_000L, "2027-01-10", "Asia/Kolkata").items.isNotEmpty())
        } finally {
            cleanupDb(dbFile)
        }
    }

    @Test
    fun expenseAndTransferSurviveReopenAndReverseIndependently() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = File(context.cacheDir, "journey_${System.nanoTime()}.db")
        val day = "2026-12-04"
        try {
            val port = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val bank =
                port
                    .createAccount(
                        CreateAccountRequest("bank", "Example bank", DomainAccountType.BANK, "INR", null, "10000", day, false, 1L),
                    ).createdEntityId!!
            val request = RecordExpenseRequest("expense", bank, "INR", "250", day, "Groceries", null, emptyList(), 2L)
            val expense = port.recordExpense(request).createdEntityId!!
            assertTrue(port.recordExpense(request).replayed)
            val reopened = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val book = reopened.queryAccountPassbook(bank, null, 20, 0)
            assertEquals(975_000L, book.account.currentBalanceMinor)
            assertEquals(1, book.events.count { it.id == expense })
            val diary = reopened.queryDailyDiary("INR", day, "Asia/Kolkata")
            assertEquals(25_000L, diary.netSpentMinor)
            assertEquals(1, diary.expenseCount)
            val cash =
                reopened
                    .createAccount(
                        CreateAccountRequest("cash", "Cash", DomainAccountType.CASH, "INR", null, "0", day, false, 3L),
                    ).createdEntityId!!
            val transfer =
                reopened
                    .recordTransfer(
                        RecordTransferRequest("transfer", bank, cash, "INR", "1000", null, day, null, 4L),
                    ).createdEntityId!!
            val persisted = UniFfiLedgerPort.openAtPath(dbFile.absolutePath)
            val accounts = persisted.queryAccounts()
            assertEquals(875_000L, accounts.accounts.single { it.id == bank }.currentBalanceMinor)
            assertEquals(100_000L, accounts.accounts.single { it.id == cash }.currentBalanceMinor)
            assertEquals(975_000L, accounts.totalsByCurrency.single().totalBalanceMinor)
            assertEquals(25_000L, persisted.queryDailyDiary("INR", day, "Asia/Kolkata").netSpentMinor)
            persisted.reverseFinancialEvent(ReverseFinancialEventRequest("undo-transfer", transfer, "Undo transfer", 5L))
            assertEquals(975_000L, persisted.queryAccountPassbook(bank, null, 20, 0).account.currentBalanceMinor)
            persisted.reverseFinancialEvent(ReverseFinancialEventRequest("undo-expense", expense, "Undo expense", 6L))
            assertEquals(
                1_000_000L,
                persisted
                    .queryAccounts()
                    .totalsByCurrency
                    .single()
                    .totalBalanceMinor,
            )
            assertEquals(0L, persisted.queryDailyDiary("INR", day, "Asia/Kolkata").netSpentMinor)
        } finally {
            cleanupDb(dbFile)
        }
    }

    private fun cleanupDb(dbFile: File) {
        dbFile.delete()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
    }

    private fun newOb(
        op: String,
        personId: String,
        dir: DomainDirection,
        amount: String,
        date: String,
        ts: Long,
    ) = RecordEntryRequest(
        op,
        personId,
        dir,
        "INR",
        amount,
        date,
        null,
        null,
        false,
        DomainSettlementMode.NEW_OBLIGATION,
        null,
        DomainOverpaymentChoice.REJECT,
        ts,
    )

    private fun target(
        op: String,
        personId: String,
        dir: DomainDirection,
        amount: String,
        targetId: String,
        date: String,
        ts: Long,
    ) = RecordEntryRequest(
        op,
        personId,
        dir,
        "INR",
        amount,
        date,
        null,
        null,
        false,
        DomainSettlementMode.TARGET_OBLIGATION,
        targetId,
        DomainOverpaymentChoice.REJECT,
        ts,
    )
}
