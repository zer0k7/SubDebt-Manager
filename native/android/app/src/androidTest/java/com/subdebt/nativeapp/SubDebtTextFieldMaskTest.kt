package com.subdebt.nativeapp

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubDebtTextFieldMaskTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun maskedAndOrdinaryInputsPreserveVisualTransformationContract() {
        composeRule.setContent {
            SubDebtTheme(preferences = AppPreferences()) {
                Column {
                    SubDebtTextField(
                        value = "123456",
                        onValueChange = {},
                        label = "Secret PIN",
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    SubDebtTextField(
                        value = "Tea",
                        onValueChange = {},
                        label = "Note",
                    )
                }
            }
        }

        composeRule
            .onNodeWithText("Secret PIN")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        composeRule
            .onNodeWithText("Note")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Password))
        composeRule.onNodeWithText("Tea").assertIsDisplayed()
    }
}
