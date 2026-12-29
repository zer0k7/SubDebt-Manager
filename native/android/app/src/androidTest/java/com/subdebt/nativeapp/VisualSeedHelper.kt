package com.subdebt.nativeapp

import com.subdebt.nativeapp.data.CreateAccountRequest
import com.subdebt.nativeapp.data.CreatePersonRequest
import com.subdebt.nativeapp.data.CreatePlanRequest
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainOverpaymentChoice
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.data.DomainSharedParticipantInput
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.RecordEntryRequest
import com.subdebt.nativeapp.data.RecordExpenseRequest
import com.subdebt.nativeapp.data.RecordIncomeRequest
import com.subdebt.nativeapp.data.RecordSharedBillRequest
import com.subdebt.nativeapp.data.RecordTransferRequest
import com.subdebt.nativeapp.data.SetBudgetRequest
import java.time.LocalDate
import java.time.YearMonth

internal object VisualSeedHelper {
    suspend fun seedIfNeeded(repo: LedgerRepository) {
        val info = repo.loadStartupInfo().getOrThrow()
        if (info.hasExistingData) return
        val today = LocalDate.now()
        val monthKey = YearMonth.from(today).toString()
        val todayIso = today.toString()
        val d1 = today.minusDays(1).toString()
        val d2 = today.minusDays(2).toString()
        val d3 = today.minusDays(3).toString()
        val dueSoon = today.plusDays(2).toString()
        val overdue = today.minusDays(1).toString()
        val now = System.currentTimeMillis()

        val mainBank =
            repo
                .createAccount(
                    CreateAccountRequest("vs-acc-1", "Main Bank", DomainAccountType.BANK, "INR", "4210", "85000", d3, false, now),
                ).getOrThrow()
                .createdEntityId!!
        val cash =
            repo
                .createAccount(
                    CreateAccountRequest("vs-acc-2", "Cash Wallet", DomainAccountType.CASH, "INR", null, "6500", d3, false, now + 1),
                ).getOrThrow()
                .createdEntityId!!
        val savings =
            repo
                .createAccount(
                    CreateAccountRequest(
                        "vs-acc-3",
                        "Savings Vault",
                        DomainAccountType.SAVINGS,
                        "INR",
                        "9012",
                        "42000",
                        d3,
                        false,
                        now + 2,
                    ),
                ).getOrThrow()
                .createdEntityId!!

        repo.setBudget(SetBudgetRequest("vs-bud-1", "INR", monthKey, null, "25000", now + 3))
        repo.recordIncome(RecordIncomeRequest("vs-inc-1", mainBank, "INR", "52000", d3, "Salary", "Monthly payout", now + 4))
        repo.recordTransfer(RecordTransferRequest("vs-xf-1", mainBank, cash, "INR", "3000", null, d2, "ATM withdrawal", now + 5))

        listOf(
            Triple("Groceries", "Fresh market basket", "840") to todayIso,
            Triple("Dining", "Evening tea and snacks", "220") to todayIso,
            Triple("Fuel", "Scooter refill", "650") to d1,
            Triple("Utilities", "Fiber broadband bill", "999") to d2,
            Triple("Health", "Pharmacy essentials", "410") to d2,
            Triple("Shopping", "Household supplies", "1580") to d3,
        ).forEachIndexed { idx, (meta, date) ->
            repo.recordExpense(
                RecordExpenseRequest(
                    "vs-exp-$idx",
                    if (idx % 2 == 0) cash else mainBank,
                    "INR",
                    meta.third,
                    date,
                    meta.first,
                    meta.second,
                    emptyList(),
                    now + 10 + idx,
                ),
            )
        }

        val p1 = repo.createPerson(CreatePersonRequest("vs-p1", "Friend A", null, now + 30)).getOrThrow().createdEntityId!!
        val p2 = repo.createPerson(CreatePersonRequest("vs-p2", "Friend B", null, now + 31)).getOrThrow().createdEntityId!!
        repo.recordSharedBill(
            RecordSharedBillRequest(
                "vs-bill-1",
                mainBank,
                "INR",
                "1800",
                "600",
                d1,
                "Dining",
                "Weekend dinner split",
                listOf(
                    DomainSharedParticipantInput(p1, "600"),
                    DomainSharedParticipantInput(p2, "600"),
                ),
                now + 32,
            ),
        )
        repo.recordEntry(
            RecordEntryRequest(
                "vs-k1",
                p1,
                DomainDirection.GAVE,
                "INR",
                "2500",
                d2,
                null,
                "Short-term loan",
                false,
                DomainSettlementMode.NEW_OBLIGATION,
                null,
                DomainOverpaymentChoice.REJECT,
                now + 33,
            ),
        )
        repo.recordEntry(
            RecordEntryRequest(
                "vs-k2",
                p2,
                DomainDirection.GOT,
                "INR",
                "1200",
                d3,
                null,
                "Borrowed cash",
                false,
                DomainSettlementMode.NEW_OBLIGATION,
                null,
                DomainOverpaymentChoice.REJECT,
                now + 34,
            ),
        )

        repo.createPlan(
            CreatePlanRequest(
                "vs-pl-1",
                "Mobile recharge",
                DomainPlanKind.RECHARGE,
                DomainPlanScheduleKind.CUSTOM_DAYS,
                28,
                "INR",
                "299",
                null,
                false,
                "self",
                false,
                false,
                null,
                null,
                dueSoon,
                mainBank,
                "Telecom",
                null,
                DomainItemReminderMode.BOTH,
                emptyList(),
                now + 40,
            ),
        )
        repo.createPlan(
            CreatePlanRequest(
                "vs-pl-2",
                "Electricity bill",
                DomainPlanKind.BILL,
                DomainPlanScheduleKind.MONTHLY,
                null,
                "INR",
                "1450",
                null,
                false,
                "self",
                false,
                false,
                null,
                null,
                overdue,
                savings,
                "Bills",
                null,
                DomainItemReminderMode.BOTH,
                emptyList(),
                now + 41,
            ),
        )
    }
}
