package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import java.math.BigDecimal

private val TOOL_CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "JPY")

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
    val metrics = SubDebtThemeDefaults.metrics
    var selectedCurrency by rememberSaveable { mutableStateOf(state.fxQuote.ifBlank { "INR" }.uppercase()) }
    val currencySymbol = DisplayFormatters.currencySymbol(selectedCurrency).trim()

    AdaptiveEditorScaffold(onDismissRequest = onDismiss, tabletopHeader = "Tools & calculators") {
        Text("Tools", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Offline calculators and shortcuts.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton(
                text = "Financial Reports",
                onClick = onOpenReports,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                text = "Reminders",
                onClick = onOpenReminders,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Calculator currency", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TOOL_CURRENCIES.forEach { code ->
                FilterChip(
                    selected = selectedCurrency == code,
                    onClick = { selectedCurrency = code },
                    label = { Text("${DisplayFormatters.currencySymbol(code).trim()} $code") },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))

        Text("EMI Calculator", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(
                value = state.emiPrincipalInput,
                onValueChange = { v -> onChange { it.copy(emiPrincipalInput = v) } },
                label = "Principal ($currencySymbol)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            SubDebtTextField(
                value = state.emiRatePercentInput,
                onValueChange = { v -> onChange { it.copy(emiRatePercentInput = v) } },
                label = "Rate %",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(0.7f),
            )
            SubDebtTextField(
                value = state.emiMonthsInput,
                onValueChange = { v -> onChange { it.copy(emiMonthsInput = v) } },
                label = "Months",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(0.7f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton("Calculate EMI", onCalculateEmi, modifier = Modifier.fillMaxWidth())
        state.emiResult?.let { r ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Monthly: ${DisplayFormatters.formatMinorDisplay(r.monthlyEmiMinor, selectedCurrency)} · " +
                    "Interest: ${DisplayFormatters.formatMinorDisplay(r.totalInterestMinor, selectedCurrency)} · " +
                    "Final: ${DisplayFormatters.formatMinorDisplay(r.finalInstallmentMinor, selectedCurrency)}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Single-Debt Payoff Planner", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(
                value = state.payoffPrincipalInput,
                onValueChange = { v -> onChange { it.copy(payoffPrincipalInput = v) } },
                label = "Debt ($currencySymbol)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            SubDebtTextField(
                value = state.payoffRatePercentInput,
                onValueChange = { v -> onChange { it.copy(payoffRatePercentInput = v) } },
                label = "Rate %",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(0.7f),
            )
            SubDebtTextField(
                value = state.payoffMonthlyInput,
                onValueChange = { v -> onChange { it.copy(payoffMonthlyInput = v) } },
                label = "Monthly",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(0.9f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton(
            text = "Plan payoff",
            onClick = onCalculatePayoff,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        state.payoffResult?.let { r ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "${r.monthsToPayoff} months · " +
                    "Interest: ${DisplayFormatters.formatMinorDisplay(r.totalInterestMinor, selectedCurrency)} · " +
                    "Final: ${DisplayFormatters.formatMinorDisplay(r.finalPaymentMinor, selectedCurrency)}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        MultiDebtPayoffSection(currency = selectedCurrency)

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
            SubDebtTextField(
                value = state.fxBase,
                onValueChange = { v -> onChange { it.copy(fxBase = v) } },
                label = "From",
                modifier = Modifier.weight(0.6f),
            )
            SubDebtTextField(
                value = state.fxQuote,
                onValueChange = { v -> onChange { it.copy(fxQuote = v) } },
                label = "To",
                modifier = Modifier.weight(0.6f),
            )
            SubDebtTextField(
                value = state.fxAmountInput,
                onValueChange = { v -> onChange { it.copy(fxAmountInput = v) } },
                label = "Amount",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtTextField(
            value = state.fxRateInput,
            onValueChange = { v -> onChange { it.copy(fxRateInput = v) } },
            label = "Manual rate (1 ${state.fxBase.uppercase()} = ? ${state.fxQuote.uppercase()})",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton(
            text = "Save rate & convert",
            onClick = onConvertFx,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        state.fxConvertedText?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }

        if (state.savedFxRates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Saved exchange rates", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            state.savedFxRates.forEach { rate ->
                val formattedRate = formatScaledRate(rate.rateScaled)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .clickable {
                                onChange {
                                    it.copy(
                                        fxBase = rate.baseCurrency,
                                        fxQuote = rate.quoteCurrency,
                                        fxRateInput = formattedRate,
                                    )
                                }
                            }.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${rate.baseCurrency} → ${rate.quoteCurrency} · $formattedRate",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            DisplayFormatters.formatIsoDate(rate.asOfDate),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                    Text(
                        "Use",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                    )
                }
            }
        }

        state.errorMessage?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable)
        }
        Spacer(modifier = Modifier.height(14.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}

private fun formatScaledRate(rateScaled: Long): String =
    BigDecimal
        .valueOf(rateScaled)
        .movePointLeft(6)
        .stripTrailingZeros()
        .toPlainString()

