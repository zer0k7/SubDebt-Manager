package com.subdebt.nativeapp

import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.DomainAccountPassbook
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.OfficialLinks
import com.subdebt.nativeapp.state.AccountsUiState
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.ui.adaptive.AdaptiveLayoutSpec
import com.subdebt.nativeapp.ui.adaptive.FoldPosture
import com.subdebt.nativeapp.ui.adaptive.HingeOrientation
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.TelegramHomeUpdateCard
import com.subdebt.nativeapp.ui.screens.AccountsScreen
import com.subdebt.nativeapp.ui.screens.MoreNavigationSheet
import com.subdebt.nativeapp.ui.screens.OnboardingScreen
import com.subdebt.nativeapp.ui.screens.QuickAddChooserSheet
import com.subdebt.nativeapp.ui.theme.SubDebtTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun doubleTextSizeKeepsRestoreStartAndLastSheetActionsReachable() {
        var screen by mutableStateOf("start")
        var restored = false
        lateinit var input: InputModeManager
        rule.setContent {
            val scale = 2f
            val spec = AdaptiveLayoutSpec.fromBounds(320.dp, 640.dp, fontScale = scale)
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalAdaptiveSpec provides spec,
            ) {
                input = LocalInputModeManager.current
                SubDebtTheme(AppPreferences()) {
                    Box(Modifier.widthIn(max = spec.widthDp).heightIn(max = spec.heightDp)) {
                        when (screen) {
                            "start" -> OnboardingScreen(null, {}, { screen = "more" }, {}, { restored = true })
                            "more" -> MoreNavigationSheet(true, {}, {}, {}, {}, {}, {}, { screen = "quick" }, {})
                            "quick" -> QuickAddChooserSheet(true, AppDestination.OVERVIEW, { screen = "account" }, {}, {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        rule
            .onNodeWithText("Restore a backup")
            .performScrollTo()
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.RequestFocus)
            .assertIsFocused()
            .performClick()
        rule.runOnIdle { assertTrue(restored) }
        for (title in listOf("Open ledger", "Settings & privacy", "Add account")) {
            rule
                .onNodeWithText(title)
                .performScrollTo()
                .assertIsDisplayed()
                .performTouchInput { click() }
        }
        rule.runOnIdle { assertEquals("account", screen) }
    }

    @Test
    fun telegramCardOpensThePublicChannelAndDismissesSeparately() {
        var launched: Intent? = null
        var opened = false
        var dismissed = false
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val context =
            object : ContextWrapper(base) {
                override fun startActivity(intent: Intent) {
                    launched = intent
                }
            }
        rule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                SubDebtTheme(AppPreferences()) {
                    TelegramHomeUpdateCard(onOpened = { opened = true }, onDismiss = { dismissed = true })
                }
            }
        }
        rule.onNodeWithText(OfficialLinks.TELEGRAM_HANDLE).performClick()
        rule.runOnIdle {
            assertTrue(opened)
            assertFalse(dismissed)
            assertEquals(Intent.ACTION_VIEW, launched?.action)
            assertEquals("https://t.me/subdebtapp", launched?.dataString)
        }
        rule.onNodeWithContentDescription(base.getString(R.string.telegram_dismiss)).performClick()
        rule.runOnIdle { assertTrue(dismissed) }
    }

    @Test
    fun selectedAccountSurvivesBookToSinglePaneResize() {
        val bank =
            DomainAccountSummary(
                "bank",
                "Example long account name for household expenses",
                DomainAccountType.BANK,
                "INR",
                "1234",
                0L,
                -123_456_789_000L,
                0L,
                123_456_789_000L,
                false,
                true,
                1L,
                0L,
            )
        val state =
            AccountsUiState(
                isLoading = false,
                accounts = listOf(bank),
                selectedAccountId = bank.id,
                passbook = DomainAccountPassbook(1L, bank, emptyList(), 0, false),
            )
        var wide by mutableStateOf(true)
        var selected: String? = null
        rule.setContent {
            val hinge =
                FoldPosture(
                    isSeparatingOrOccluding = true,
                    orientation = HingeOrientation.VERTICAL,
                    isBookMode = true,
                    hingeStartDp = 380.dp,
                    hingeEndDp = 400.dp,
                    hingeThicknessDp = 20.dp,
                )
            val spec = if (wide) AdaptiveLayoutSpec.fromBounds(800.dp, 640.dp, hinge) else AdaptiveLayoutSpec.fromBounds(360.dp, 640.dp)
            BoxWithConstraints {
                val density = (constraints.maxWidth / 800f).coerceAtMost(1f)
                CompositionLocalProvider(LocalDensity provides Density(density), LocalAdaptiveSpec provides spec) {
                    SubDebtTheme(AppPreferences()) {
                        Box(Modifier.width(spec.widthDp).height(spec.heightDp)) {
                            AccountsScreen(state, {}, {}, {}, {}, {}, {}, {}, { selected = it }, {}, {})
                        }
                    }
                }
            }
        }
        rule.onNodeWithText("Active accounts").assertIsDisplayed()
        rule.onNodeWithText("Passbook").assertIsDisplayed()
        rule.runOnIdle { wide = false }
        rule.onNodeWithText("Active accounts").assertDoesNotExist()
        rule.onNodeWithText("Passbook").assertIsDisplayed()
        rule.onNode(hasTestTag("passbook_list")).performScrollToNode(hasTestTag("account_expense"))
        rule.onNode(hasTestTag("account_expense")).performClick()
        rule.runOnIdle { assertEquals(bank.id, selected) }
    }
}
