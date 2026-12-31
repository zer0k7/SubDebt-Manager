package com.subdebt.nativeapp

import android.graphics.Bitmap
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class VisualScreenshotTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun app(): SubDebtApplication =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SubDebtApplication

    private fun arg(
        key: String,
        default: String,
    ): String = InstrumentationRegistry.getArguments().getString(key) ?: default

    private fun saveFullWindow(
        name: String,
        settleMs: Long = 650L,
    ) {
        composeRule.waitForIdle()
        SystemClock.sleep(settleMs)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        val dir = File(ctx.filesDir, "visual_screenshots").apply { mkdirs() }
        val outFile = File(dir, "$name.png")
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        if (bitmap != null) {
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
        } else {
            val pfd = instrumentation.uiAutomation.executeShellCommand("screencap -p")
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                FileOutputStream(outFile).use { out ->
                    input.copyTo(out)
                }
            }
        }
    }

    private fun applyPrefs(
        appearance: AppearanceMode? = null,
        accent: AccentOption? = null,
        glass: GlassRenderMode? = null,
        onboardingDone: Boolean? = null,
    ) {
        val store = app().preferencesStore
        runBlocking {
            if (appearance != null) store.setAppearanceMode(appearance)
            if (accent != null) store.setAccentOption(accent)
            if (glass != null) store.setGlassRenderMode(glass)
            if (onboardingDone != null) store.setOnboardingDone(onboardingDone, null)
        }
        SystemClock.sleep(350L)
        composeRule.waitForIdle()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun captureEmptyAndOnboarding() {
        if (arg("visual_capture", "false") != "true") return
        if (arg("phase", "empty") != "empty") return
        val profile = arg("profile", "standard")
        applyPrefs(AppearanceMode.LIGHT, AccentOption.TEAL, GlassRenderMode.AUTO, onboardingDone = false)
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntilAtLeastOneExists(hasText("Skip"), 15_000L)
            saveFullWindow("${profile}_01_onboarding_light", 900L)

            if (profile == "standard") {
                applyPrefs(appearance = AppearanceMode.DARK)
                saveFullWindow("${profile}_02_onboarding_dark", 800L)
                applyPrefs(appearance = AppearanceMode.LIGHT)
            }

            composeRule.onNodeWithText("Restore a backup").performScrollTo().assertIsDisplayed()
            saveFullWindow("${profile}_onboarding_end")
            it.onActivity { activity -> activity.window.decorView.requestFocusFromTouch() }
            composeRule
                .onNodeWithText("Restore a backup")
                .performSemanticsAction(SemanticsActions.RequestFocus)
                .assertIsFocused()
            composeRule
                .onNodeWithText("Skip")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            composeRule.waitUntilAtLeastOneExists(hasText("Start your ledger"), 10_000L)
            saveFullWindow("${profile}_03_home_empty_light", 800L)

            if (profile == "standard") {
                applyPrefs(appearance = AppearanceMode.DARK)
                saveFullWindow("${profile}_04_home_empty_dark", 800L)
            }
            journey(profile).empty(app().ledgerRepository)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun capturePopulatedMatrix() {
        if (arg("visual_capture", "false") != "true") return
        if (arg("phase", "populated") != "populated") return
        val profile = arg("profile", "standard")
        val (bank, cash) =
            runBlocking {
                val repo = app().ledgerRepository
                VisualSeedHelper.seedIfNeeded(repo)
                val accounts = repo.loadAccounts().getOrThrow().accounts
                val id = accounts.single { it.name == "Main Bank" }.id
                app().preferencesStore.setAccountBrand(id, "bank_sbi")
                id to accounts.single { it.name == "Cash Wallet" }.id
            }
        applyPrefs(AppearanceMode.LIGHT, AccentOption.TEAL, GlassRenderMode.AUTO, onboardingDone = true)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntilAtLeastOneExists(hasText("Total balance"), 15_000L)
            val captures = journey(profile)
            captures.populated(bank, cash)
            if (profile == "compact" || profile == "standard") {
                it.onActivity { activity ->
                    captures.hardwareAccelerated = activity.window.decorView.isHardwareAccelerated
                }
                captures.compareDock { mode -> applyPrefs(glass = mode) }
            }
            when (profile) {
                "standard" -> runStandardCaptures()
                "compact" -> runCompactCaptures()
                "large" -> runLargeCaptures()
                "tablet" -> runTabletCaptures()
            }
        }
    }

    private fun journey(profile: String) = JourneyCaptures(composeRule, profile) { saveFullWindow("${profile}_$it") }

    @OptIn(ExperimentalTestApi::class)
    private fun runStandardCaptures() {
        saveFullWindow("standard_05_home_populated_light_live", 900L)

        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("standard_06_home_populated_dark_live", 750L)

        applyPrefs(appearance = AppearanceMode.AMOLED)
        saveFullWindow("standard_07_home_populated_amoled", 750L)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyPrefs(appearance = AppearanceMode.DARK, accent = AccentOption.DYNAMIC)
            saveFullWindow("standard_08_home_populated_dynamic_dark", 750L)
            applyPrefs(appearance = AppearanceMode.LIGHT, accent = AccentOption.DYNAMIC)
            saveFullWindow("standard_09_home_populated_dynamic_light", 750L)
        }

        applyPrefs(appearance = AppearanceMode.LIGHT, accent = AccentOption.TEAL, glass = GlassRenderMode.LIGHTWEIGHT)
        saveFullWindow("standard_10_home_populated_lightweight_light", 750L)
        applyPrefs(appearance = AppearanceMode.DARK, accent = AccentOption.TEAL, glass = GlassRenderMode.LIGHTWEIGHT)
        saveFullWindow("standard_11_home_populated_lightweight_dark", 750L)

        applyPrefs(appearance = AppearanceMode.LIGHT, accent = AccentOption.TEAL, glass = GlassRenderMode.AUTO)
        composeRule.onNode(hasTestTag("home_scroll")).performTouchInput { swipeUp() }
        saveFullWindow("standard_12_home_scrolled_behind_dock_light", 750L)
        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("standard_13_home_scrolled_behind_dock_dark", 750L)

        applyPrefs(appearance = AppearanceMode.LIGHT)
        composeRule.onNodeWithContentDescription("Add entry").assertIsDisplayed().performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Add to ledger"), 5_000L)
        saveFullWindow("standard_14_quick_add_light", 700L)
        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("standard_15_quick_add_dark", 700L)

        composeRule
            .onNodeWithText("Expense")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Amount (INR)"), 5_000L)
        composeRule
            .onNodeWithText("Amount (INR)")
            .assertIsDisplayed()
            .performClick()
            .assertIsFocused()
        saveFullWindow("standard_20_keyboard_expense_form_dark", 3_000L)
        applyPrefs(appearance = AppearanceMode.LIGHT)
        saveFullWindow("standard_21_keyboard_expense_form_light", 850L)

        closeEditor()
        composeRule.onNodeWithText("Total balance").performScrollTo().assertIsDisplayed()

        openSettings()
        applyPrefs(appearance = AppearanceMode.LIGHT, accent = AccentOption.TEAL, glass = GlassRenderMode.AUTO)
        saveFullWindow("standard_16_settings_appearance_light", 750L)
        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("standard_17_settings_appearance_dark", 750L)

        composeRule.onNodeWithText("Version & updates").performScrollTo()
        saveFullWindow("standard_18_settings_scrolled_dark", 700L)
        val purple = composeRule.onNodeWithContentDescription("Purple accent")
        purple.performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Appearance").performScrollTo()
        saveFullWindow("standard_19_accent_purple_settings_dark", 750L)
        purple.assertIsSelected()
        closeSettings()
        saveFullWindow("standard_19_accent_purple_home_dark", 750L)

        composeRule.onNodeWithContentDescription("People", useUnmergedTree = true).performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Friend A"), 5_000L)
        saveFullWindow("standard_22_people_screen_dark", 750L)
    }

    @OptIn(ExperimentalTestApi::class)
    private fun openSettings() {
        composeRule.onNodeWithContentDescription("Settings").assertIsDisplayed().performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Appearance"), 5_000L)
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun closeSettings() {
        composeRule.onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Total balance"), 5_000L)
    }

    @OptIn(ExperimentalTestApi::class)
    private fun closeEditor() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK,
        )
        SystemClock.sleep(400L)
        if (composeRule.onAllNodesWithText("Cancel").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Cancel").assertIsDisplayed().performClick()
            SystemClock.sleep(400L)
        }
        composeRule.waitUntilAtLeastOneExists(hasText("Home"), 5_000L)
        composeRule.onNodeWithText("Amount (INR)").assertDoesNotExist()
    }

    private fun dismissSheetOrBack() {
        val closeNodes = composeRule.onAllNodes(hasContentDescription("Close"))
        if (closeNodes.fetchSemanticsNodes().isNotEmpty()) {
            closeNodes.onFirst().performClick()
        } else {
            InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK,
            )
        }
    }

    @OptIn(ExperimentalTestApi::class)
    private fun runCompactCaptures() {
        saveFullWindow("compact_home_populated_light", 900L)
        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("compact_home_populated_dark", 750L)

        composeRule.onNode(hasTestTag("home_scroll")).performTouchInput { swipeUp() }
        saveFullWindow("compact_home_scrolled_behind_dock_dark", 750L)

        applyPrefs(appearance = AppearanceMode.LIGHT)
        composeRule.onNodeWithContentDescription("More destinations").assertIsDisplayed().performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Protected Wallet"), 5_000L)
        saveFullWindow("compact_more_sheet_light", 700L)
        composeRule.onNodeWithText("Settings & privacy").performScrollTo().assertIsDisplayed()
        saveFullWindow("compact_more_end")
        dismissSheetOrBack()
        SystemClock.sleep(450L)

        applyPrefs(appearance = AppearanceMode.DARK)
        composeRule.onNodeWithContentDescription("Add entry").assertIsDisplayed().performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Add to ledger"), 5_000L)
        saveFullWindow("compact_quick_add_dark", 700L)
        composeRule.onNodeWithText("Add account").performScrollTo().assertIsDisplayed()
        saveFullWindow("compact_quick_add_end")

        composeRule
            .onNodeWithText("Expense")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Amount (INR)"), 5_000L)
        composeRule
            .onNodeWithText("Amount (INR)")
            .assertIsDisplayed()
            .performClick()
            .assertIsFocused()
        saveFullWindow("compact_keyboard_expense_form_dark", 3_000L)

        closeEditor()
        composeRule.onNodeWithText("Total balance").performScrollTo().assertIsDisplayed()
        openSettings()
        saveFullWindow("compact_settings_appearance_dark", 750L)
    }

    @OptIn(ExperimentalTestApi::class)
    private fun runLargeCaptures() {
        saveFullWindow("large_home_populated_light", 900L)
        applyPrefs(appearance = AppearanceMode.AMOLED)
        saveFullWindow("large_home_populated_amoled", 750L)

        openSettings()
        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("large_settings_appearance_dark", 750L)
        closeSettings()

        applyPrefs(appearance = AppearanceMode.LIGHT)
        composeRule.onNodeWithContentDescription("Add entry").assertIsDisplayed().performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Add to ledger"), 5_000L)
        saveFullWindow("large_quick_add_light", 700L)
    }

    @OptIn(ExperimentalTestApi::class)
    private fun runTabletCaptures() {
        saveFullWindow("tablet_home_populated_light", 900L)
        applyPrefs(appearance = AppearanceMode.DARK)
        saveFullWindow("tablet_home_populated_dark", 750L)

        composeRule.onNodeWithContentDescription("People", useUnmergedTree = true).performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Friend A"), 5_000L)
        saveFullWindow("tablet_people_two_pane_dark", 750L)

        applyPrefs(appearance = AppearanceMode.LIGHT)
        openSettings()
        saveFullWindow("tablet_settings_appearance_light", 750L)
    }
}
