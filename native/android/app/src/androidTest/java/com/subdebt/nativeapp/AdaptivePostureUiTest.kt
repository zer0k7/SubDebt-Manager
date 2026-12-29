package com.subdebt.nativeapp

import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subdebt.nativeapp.reminders.ReminderConstants
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptivePostureUiTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rotatePreservesActiveDestinationAndPlansIsReachable() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { }
            composeRule.waitUntil(15_000L) {
                runCatching {
                    composeRule.onAllNodes(hasText("Skip") or hasText("Home")).fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
            if (composeRule.onAllNodes(hasText("Skip")).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithText("Skip").performClick()
            }
            composeRule.waitUntilAtLeastOneExists(hasText("Home"), 10_000L)
            composeRule.onNodeWithContentDescription("Plans").performClick()
            composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 5_000L)

            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            composeRule.waitForIdle()
            composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 5_000L)

            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            composeRule.waitForIdle()
            composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 5_000L)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun notificationTapRoutesToPlansAfterLaunch() {
        val intent =
            Intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                MainActivity::class.java,
            ).apply {
                action = ReminderConstants.ACTION_NOTIFICATION_TAP
                putExtra(ReminderConstants.EXTRA_ROUTE_KIND, "plans")
            }
        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntilAtLeastOneExists(hasText("Skip") or hasText("Plans"), 10_000L)
            if (composeRule.onAllNodes(hasText("Skip")).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithText("Skip").performClick()
            }
            composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 10_000L)
        }
    }
}
