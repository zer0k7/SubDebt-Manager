package com.subdebt.nativeapp

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KhataUiJourneyTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun onboardingSkipThenPeopleKhataFlowWorksOffline() {
        composeRule.waitUntilAtLeastOneExists(hasText("Skip") or hasText("Home"), 10_000L)
        val skipNodes = composeRule.onAllNodesWithText("Skip").fetchSemanticsNodes()
        if (skipNodes.isNotEmpty()) {
            composeRule.onNodeWithText("Skip").performClick()
        }

        composeRule.waitUntilAtLeastOneExists(hasText("Home"), 10_000L)
        composeRule.onNodeWithContentDescription("People").performClick()
        composeRule.waitUntilAtLeastOneExists(hasText("Add person"), 10_000L)
        composeRule.onAllNodesWithText("Add person").onFirst().performClick()

        composeRule.waitUntilExactlyOneExists(hasText("New person"), 5_000L)
        composeRule.onNodeWithText("Name").performTextInput("Test Contact")
        composeRule.onAllNodesWithText("Add person").onLast().performClick()

        composeRule.waitUntilAtLeastOneExists(hasText("You gave"), 10_000L)
        composeRule.onAllNodesWithText("You gave").onFirst().performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Amount (INR)"), 5_000L)
        composeRule
            .onNodeWithText("Amount (INR)")
            .performScrollTo()
            .performTextInput("1000")
        composeRule
            .onNodeWithText("Save gave")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeRule.waitUntilExactlyOneExists(hasText("You’ll get ₹1,000"), 10_000L)
        composeRule.onNodeWithText("You’ll get ₹1,000").assertIsDisplayed()

        composeRule.onNodeWithText("You got").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Amount (INR)"), 5_000L)
        composeRule
            .onNodeWithText("Amount (INR)")
            .performScrollTo()
            .performTextInput("400")
        composeRule
            .onNodeWithText("Save settlement")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeRule.waitUntilExactlyOneExists(hasText("You’ll get ₹600"), 10_000L)
        composeRule.onNodeWithText("You’ll get ₹600").assertIsDisplayed()
    }
}
