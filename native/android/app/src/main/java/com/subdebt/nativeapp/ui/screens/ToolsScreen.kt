package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.state.ToolsUiState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun ToolsSheet(
    state: ToolsUiState,
    onChange: ((ToolsUiState) -> ToolsUiState) -> Unit,
    onCalculateEmi: () -> Unit,
    onCalculatePayoff: () -> Unit,
    onConvertFx: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenReminders: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.isOpen) return
    val palette = SubDebtThemeDefaults.palette

    AdaptiveEditorScaffold(onDismissRequest = onDismiss, tabletopHeader = "Tools & calculators") {
        Text("Tools", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text("Offline calculators and shortcuts.", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Statements", onOpenReports, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton("Reminders", onOpenReminders, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))

        Text("EMI Calculator", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(state.emiPrincipalInput, { v ->
                onChange {
                    it.copy(emiPrincipalInput = v)
                }
            }, "Principal", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            SubDebtTextField(state.emiRatePercentInput, { v ->
                onChange {
                    it.copy(emiRatePercentInput = v)
                }
            }, "Rate %", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.7f))
            SubDebtTextField(state.emiMonthsInput, { v ->
                onChange {
                    it.copy(emiMonthsInput = v)
                }
            }, "Months", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.7f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton("Calculate EMI", onCalculateEmi, modifier = Modifier.fillMaxWidth())
        state.emiResult?.let { r ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Monthly: ${DisplayFormatters.formatMinorDisplay(
                    r.monthlyEmiMinor,
                    "INR",
                )} · Total interest: ${DisplayFormatters.formatMinorDisplay(
                    r.totalInterestMinor,
                    "INR",
                )} · Final: ${DisplayFormatters.formatMinorDisplay(r.finalInstallmentMinor, "INR")}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Payoff Planner", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(state.payoffPrincipalInput, { v ->
                onChange {
                    it.copy(payoffPrincipalInput = v)
                }
            }, "Debt", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            SubDebtTextField(state.payoffRatePercentInput, { v ->
                onChange {
                    it.copy(payoffRatePercentInput = v)
                }
            }, "Rate %", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.7f))
            SubDebtTextField(state.payoffMonthlyInput, { v ->
                onChange {
                    it.copy(payoffMonthlyInput = v)
                }
            }, "Monthly", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.9f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton("Plan payoff", onCalculatePayoff, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        state.payoffResult?.let { r ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "${r.monthsToPayoff} months · Interest: ${DisplayFormatters.formatMinorDisplay(
                    r.totalInterestMinor,
                    "INR",
                )} · Final: ${DisplayFormatters.formatMinorDisplay(r.finalPaymentMinor, "INR")}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Manual Offline FX Converter", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Text(
            "Offline estimates only. Always displays your saved rate and date.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(state.fxBase, { v -> onChange { it.copy(fxBase = v) } }, "From", modifier = Modifier.weight(0.6f))
            SubDebtTextField(state.fxQuote, { v -> onChange { it.copy(fxQuote = v) } }, "To", modifier = Modifier.weight(0.6f))
            SubDebtTextField(state.fxAmountInput, { v ->
                onChange {
                    it.copy(fxAmountInput = v)
                }
            }, "Amount", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtTextField(
            state.fxRateInput,
            { v ->
                onChange {
                    it.copy(fxRateInput = v)
                }
            },
            "Manual rate (1 ${state.fxBase.uppercase()} = ? ${state.fxQuote.uppercase()})",
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                ),
        )
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton("Save rate & convert", onConvertFx, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        state.fxConvertedText?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
        state.errorMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable) }
        Spacer(modifier = Modifier.height(14.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
