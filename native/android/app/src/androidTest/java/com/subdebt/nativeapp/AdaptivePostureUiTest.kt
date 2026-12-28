package com.subdebt.nativeapp

import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.subdebt.nativeapp.reminders.ReminderConstants
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptivePostureUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rotatePreservesActiveDestinationAndPlansIsReachable() {
        val skip = composeRule.onAllNodes(hasText("Skip")).fetchSemanticsNodes()
        if (skip.isNotEmpty()) {
            composeRule.onNodeWithText("Skip").performClick()
        }
        composeRule.waitUntilAtLeastOneExists(hasText("Overview"), 10_000L)
        composeRule.onNodeWithContentDescription("Plans").performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 5_000L)

        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        composeRule.waitForIdle()
        composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 5_000L)

        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        composeRule.waitForIdle()
        composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 5_000L)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun notificationTapRoutesToPlansAfterLaunch() {
        val intent =
            Intent(composeRule.activity, MainActivity::class.java).apply {
                action = ReminderConstants.ACTION_NOTIFICATION_TAP
                putExtra(ReminderConstants.EXTRA_ROUTE_KIND, "plans")
            }
        composeRule.activity.runOnUiThread {
            composeRule.activity.onNewIntent(intent)
        }
        composeRule.waitUntilAtLeastOneExists(hasText("Plans"), 10_000L)
    }
}
