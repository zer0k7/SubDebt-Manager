package com.subdebt.nativeapp

import android.app.ActivityManager
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.subdebt.nativeapp.data.DomainEventKind
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassRenderingPolicy
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.time.ZoneId

@OptIn(ExperimentalTestApi::class)
internal class JourneyCaptures(
    private val rule: ComposeTestRule,
    private val profile: String,
    private val capture: (String) -> Unit,
) {
    var hardwareAccelerated = false

    private fun field(text: String) = rule.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun tap(text: String) = field(text).performClick()

    private fun await(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 8_000L)

    fun empty(repository: LedgerRepository) {
        openAccounts()
        await("No accounts yet")
        capture("accounts_empty")
        rule.onNodeWithContentDescription("Home", useUnmergedTree = true).performClick()
        await("Start your ledger")
        rule.onNodeWithContentDescription("Add entry").performClick()
        await("Add to ledger")
        tap("Expense")
        await("Amount (INR)")
        capture("expense_no_accounts")
        field("Amount (INR)").performTextInput("250")
        val create = rule.onNode(hasTestTag("create_SOURCE"))
        create.performScrollTo().assertIsDisplayed().performClick()
        await("New account")
        capture("account_create")
        rule.onNodeWithText("Cancel").assertIsDisplayed().performClick()
        await("Amount (INR)")
        rule.onNodeWithText("250").assertExists()
        assertTrue(
            runBlocking {
                repository
                    .loadAccounts()
                    .getOrThrow()
                    .accounts
                    .isEmpty()
            },
        )
        create.performScrollTo().performClick()
        await("New account")
        tap("Provider and logo")
        field("Search banks and products").performTextInput("SBI")
        capture("account_bank_results")
        rule
            .onNode(hasTestTag("provider_bank_sbi"))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        field("Account name").performTextReplacement("Example bank")
        field("Opening balance (INR)").performTextInput("10000")
        capture("account_opening_keyboard")
        rule.onNodeWithText("Save account").assertIsDisplayed().performClick()
        rule.waitUntilDoesNotExist(hasText("Save account"), 8_000L)
        await("Example bank")
        rule.onNodeWithText("250").assertExists()
        rule.onNodeWithText("Save").assertIsDisplayed().performTouchInput { doubleClick() }
        rule.waitUntilDoesNotExist(hasText("Amount (INR)"), 8_000L)
        await("Total balance")
        val bank =
            runBlocking {
                repository
                    .loadAccounts()
                    .getOrThrow()
                    .accounts
                    .single()
            }
        assertEquals(975_000L, bank.currentBalanceMinor)
        val history = runBlocking { repository.loadAccountPassbook(bank.id).getOrThrow() }
        val expense = history.events.single { it.kind == DomainEventKind.EXPENSE }
        assertEquals(25_000L, expense.grossAmountMinor)
        checkSpending(repository, expense.effectiveDate)
        capture("after_expense")
        selectBank(bank.id)
        rule.waitUntilAtLeastOneExists(hasText("State Bank of India", substring = true), 5_000L)
        checkPassbookBalance("₹9,750")
        capture("expense_balance")
        val list = rule.onNode(hasTestTag("passbook_list"))
        val entry = hasTestTag("passbook_${expense.id}")
        list.performScrollToNode(entry)
        rule.onNode(entry).assertIsDisplayed()
        capture("expense_history")
        list.performScrollToIndex(0)
        transferToNewAccount(repository, bank.id, expense.effectiveDate)
    }

    private fun checkSpending(
        repository: LedgerRepository,
        day: String,
    ) {
        val diary = runBlocking { repository.loadDailyDiary("INR", day, ZoneId.systemDefault().id).getOrThrow() }
        assertEquals(1, diary.expenseCount)
        assertEquals(25_000L, diary.netSpentMinor)
    }

    private fun checkPassbookBalance(amount: String) {
        val balance = hasTestTag("passbook_balance") and hasText(amount)
        rule.waitUntilAtLeastOneExists(balance, 8_000L)
        rule.onNode(balance).assertIsDisplayed()
    }

    private fun transferToNewAccount(
        repository: LedgerRepository,
        sourceId: String,
        day: String,
    ) {
        val book = rule.onNode(hasTestTag("passbook_list"))
        book.performScrollToNode(hasTestTag("account_transfer"))
        rule.onNode(hasTestTag("account_transfer")).assertIsDisplayed().performClick()
        await("From account")
        field("Amount (INR)").performTextInput("1000")
        rule
            .onNode(hasTestTag("create_DESTINATION"))
            .performScrollTo()
            .assertIsDisplayed()
        rule.waitForIdle()
        rule
            .onNode(hasTestTag("create_DESTINATION"))
            .performClick()
        await("New account")
        tap("Cash")
        field("Account name").performTextInput("Example cash")
        rule.onNodeWithText("Save account").assertIsDisplayed().performClick()
        rule.waitUntilDoesNotExist(hasText("Save account"), 8_000L)
        await("Example cash")
        rule.onNodeWithText("1000").assertExists()
        field("To account")
        capture("transfer_ready")
        rule.onNodeWithText("Save").assertIsDisplayed().performClick()
        rule.waitUntilDoesNotExist(hasText("Amount (INR)"), 8_000L)
        book.performScrollToIndex(0)
        checkPassbookBalance("₹8,750")
        val snapshot = runBlocking { repository.loadAccounts().getOrThrow() }
        assertEquals(875_000L, snapshot.accounts.single { it.id == sourceId }.currentBalanceMinor)
        assertEquals(100_000L, snapshot.accounts.single { it.name == "Example cash" }.currentBalanceMinor)
        assertEquals(975_000L, snapshot.totalsByCurrency.single().totalBalanceMinor)
        checkSpending(repository, day)
        capture("after_transfer")
    }

    private fun openAccounts() {
        if (profile == "compact") {
            rule.onNodeWithContentDescription("More destinations").performClick()
            await("Protected Wallet")
            rule
                .onNode(hasTestTag("more_accounts"))
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
        } else {
            rule.onNodeWithContentDescription("Accounts", useUnmergedTree = true).performClick()
        }
    }

    private fun selectBank(
        bank: String,
        listCapture: String = "expense_accounts",
    ) {
        openAccounts()
        await("Active accounts")
        capture(listCapture)
        val row = hasTestTag("account_$bank")
        rule.onNode(hasTestTag("account_list")).performScrollToNode(row)
        rule.onNode(row).assertIsDisplayed().performClick()
        await("Passbook")
    }

    fun populated(
        bank: String,
        cash: String,
    ) {
        selectBank(bank, "accounts_first")
        capture("account_passbook")
        rule.onNode(hasTestTag("passbook_list")).performScrollToNode(hasTestTag("account_expense"))
        rule.onNode(hasTestTag("account_expense")).assertIsDisplayed().performClick()
        await("Amount (INR)")
        capture("expense_first")
        rule
            .onNodeWithContentDescription("Choose account")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        await("Search accounts")
        capture("account_picker")
        field("Search accounts").performTextInput("Main")
        rule
            .onNode(hasTestTag("pick_$bank"))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        field("Note (optional)")
        capture("expense_end")
        field("Amount (INR)").performClick().assertIsFocused()
        capture("expense_keyboard")
        rule.onNodeWithText("Save").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.waitUntilDoesNotExist(hasText("Amount (INR)"), 5_000L)
        rule.onNode(hasTestTag("passbook_list")).performScrollToNode(hasTestTag("account_transfer"))
        rule.onNode(hasTestTag("account_transfer")).assertIsDisplayed().performClick()
        await("From account")
        rule.onNodeWithContentDescription("Choose destination account").performScrollTo().performClick()
        await("Search accounts")
        rule.onNode(hasTestTag("pick_$bank")).assertDoesNotExist()
        field("Search accounts").performTextInput("Cash Wallet")
        rule
            .onNode(hasTestTag("pick_$cash"))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        await("To account")
        field("To account")
        capture("transfer_destination")
        rule.onNodeWithText("Cancel").performClick()
        rule.waitUntilDoesNotExist(hasText("Amount (INR)"), 5_000L)
        rule.onNodeWithContentDescription("Home", useUnmergedTree = true).performClick()
        await("Total balance")
        android.os.SystemClock.sleep(600L)
        rule.waitForIdle()
    }

    fun compareDock(mode: (GlassRenderMode) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val lowRam = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        val scroll = rule.onNode(hasTestTag("home_scroll"))
        val dock = rule.onNode(hasTestTag("navigation_dock"))

        fun axis() = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

        fun treatment() = dock.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        if (profile == "compact") {
            await("Electricity bill")
            val firstBill = rule.onNodeWithText("Electricity bill").assertIsDisplayed()
            assertTrue(firstBill.fetchSemanticsNode().boundsInRoot.bottom <= dock.fetchSemanticsNode().boundsInRoot.top)
        }
        val marker = rule.onNodeWithText("Fresh market basket")

        fun markerCenter(): Float {
            val row = marker.fetchSemanticsNode()
            return row.positionInRoot.y + row.size.height / 2f
        }
        val center =
            dock
                .fetchSemanticsNode()
                .boundsInRoot.center.y
        val offset = markerCenter() - center
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, offset) }
        rule.waitForIdle()
        android.os.SystemClock.sleep(250L)
        rule.waitForIdle()
        val position = axis().value()
        assertTrue(position > 0f && position < axis().maxValue())
        for (choice in GlassRenderMode.entries) {
            mode(choice)
            val expected =
                GlassRenderingPolicy.resolve(
                    GlassSurfaceRole.FLOATING_CONTROL,
                    choice,
                    Build.VERSION.SDK_INT,
                    lowRam,
                    hasBackdropSource = true,
                    isHardwareAccelerated = hardwareAccelerated,
                )
            assertEquals(expected.label, treatment())
            assertEquals(position, axis().value(), 1f)
            assertEquals(center, markerCenter(), 2f)
            capture("dock_${choice.key}_${expected.name.lowercase()}")
        }
        mode(GlassRenderMode.AUTO)
        rule.onNodeWithContentDescription("Hide balances").performClick()
        rule.waitUntil(5_000L) { treatment() == EffectiveGlassTreatment.SOLID.label }
        capture("dock_private")
        rule.onNodeWithContentDescription("Show balances").performClick()
        rule.waitUntil(5_000L) { treatment() != EffectiveGlassTreatment.SOLID.label }
        val end = axis().maxValue()
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, end) }
        rule.waitForIdle()
        val dismiss = rule.onNodeWithContentDescription(context.getString(R.string.telegram_dismiss))
        dismiss.assertIsDisplayed()
        assertTrue(dismiss.fetchSemanticsNode().boundsInRoot.bottom <= dock.fetchSemanticsNode().boundsInRoot.top)
        capture("home_end")
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -end) }
        rule.waitForIdle()
        assertEquals(0f, axis().value(), 1f)
    }
}
