package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import kotlin.math.abs
import kotlin.math.roundToLong

private const val MAX_DEBTS = 6
private const val MAX_SIMULATION_MONTHS = 600

data class SimulatorDebtItem(
    val id: Int,
    val name: String,
    val balanceInput: String,
    val ratePercentInput: String,
    val minPaymentInput: String,
)

data class DebtStrategySummary(
    val strategyName: String,
    val monthsToPayoff: Int,
    val totalInterestMinor: Long,
    val totalPaidMinor: Long,
    val payoffOrder: List<String>,
    val completed: Boolean,
)

data class DebtPayoffComparison(
    val snowball: DebtStrategySummary,
    val avalanche: DebtStrategySummary,
    val interestSavedMinor: Long,
    val monthsSaved: Int,
    val recommendedStrategy: String,
)

private enum class PayoffStrategy(
    val label: String,
) {
    SNOWBALL("Snowball"),
    AVALANCHE("Avalanche"),
}

private data class ActiveDebt(
    val name: String,
    var balanceMinor: Long,
    val aprPercent: Double,
    val minPaymentMinor: Long,
    var paidOff: Boolean = false,
)

internal fun minorDivisorFor(currency: String): Long =
    when (currency.trim().uppercase()) {
        "JPY", "KRW", "VND" -> 1L
        "BHD", "KWD", "OMR" -> 1000L
        else -> 100L
    }

internal fun parseToMinor(
    input: String,
    currency: String,
): Long? {
    val parsed = input.trim().toDoubleOrNull() ?: return null
    if (!parsed.isFinite()) return null
    return (parsed * minorDivisorFor(currency)).roundToLong()
}

internal fun simulatePayoffComparison(
    items: List<SimulatorDebtItem>,
    extraMonthlyMinor: Long,
    currency: String,
): DebtPayoffComparison? {
    val validDebts =
        items.mapNotNull { item ->
            val balance = parseToMinor(item.balanceInput, currency) ?: return@mapNotNull null
            val rate = item.ratePercentInput.trim().toDoubleOrNull() ?: return@mapNotNull null
            val minPay = parseToMinor(item.minPaymentInput, currency) ?: return@mapNotNull null
            if (balance <= 0L || !rate.isFinite() || rate < 0.0 || minPay < 0L) return@mapNotNull null
            ActiveDebt(
                name = item.name.trim().ifBlank { "Debt ${item.id}" },
                balanceMinor = balance,
                aprPercent = rate,
                minPaymentMinor = minPay,
            )
        }
    if (validDebts.isEmpty()) return null
    val extra = extraMonthlyMinor.coerceAtLeast(0L)
    val snowball = runSimulation(validDebts, extra, PayoffStrategy.SNOWBALL)
    val avalanche = runSimulation(validDebts, extra, PayoffStrategy.AVALANCHE)
    val interestDiff = snowball.totalInterestMinor - avalanche.totalInterestMinor
    val monthsDiff = snowball.monthsToPayoff - avalanche.monthsToPayoff
    val recommended =
        when {
            !avalanche.completed && !snowball.completed -> "Increase payment"
            avalanche.completed && !snowball.completed -> PayoffStrategy.AVALANCHE.label
            snowball.completed && !avalanche.completed -> PayoffStrategy.SNOWBALL.label
            interestDiff > 0L -> PayoffStrategy.AVALANCHE.label
            interestDiff < 0L -> PayoffStrategy.SNOWBALL.label
            monthsDiff > 0 -> PayoffStrategy.AVALANCHE.label
            monthsDiff < 0 -> PayoffStrategy.SNOWBALL.label
            else -> "Tie"
        }
    return DebtPayoffComparison(
        snowball = snowball,
        avalanche = avalanche,
        interestSavedMinor = abs(interestDiff),
        monthsSaved = abs(monthsDiff),
        recommendedStrategy = recommended,
    )
}

private fun runSimulation(
    source: List<ActiveDebt>,
    extraMonthlyMinor: Long,
    strategy: PayoffStrategy,
): DebtStrategySummary {
    val debts = source.map { it.copy() }
    val order = mutableListOf<String>()
    var months = 0
    var totalInterest = 0L
    var totalPaid = 0L

    while (months < MAX_SIMULATION_MONTHS && debts.any { !it.paidOff }) {
        months += 1
        var extraPool = extraMonthlyMinor

        for (debt in debts) {
            if (debt.paidOff) {
                extraPool += debt.minPaymentMinor
                continue
            }
            val interest = (debt.balanceMinor * (debt.aprPercent / 100.0 / 12.0)).roundToLong().coerceAtLeast(0L)
            debt.balanceMinor = (debt.balanceMinor + interest).coerceAtLeast(0L)
            totalInterest += interest
            val minApplied = minOf(debt.balanceMinor, debt.minPaymentMinor)
            debt.balanceMinor -= minApplied
            totalPaid += minApplied
            if (debt.minPaymentMinor > minApplied) {
                extraPool += debt.minPaymentMinor - minApplied
            }
            if (debt.balanceMinor <= 0L) {
                debt.balanceMinor = 0L
                debt.paidOff = true
                order.add(debt.name)
            }
        }

        val ordered =
            when (strategy) {
                PayoffStrategy.SNOWBALL ->
                    debts
                        .filter { !it.paidOff }
                        .sortedWith(compareBy<ActiveDebt> { it.balanceMinor }.thenByDescending { it.aprPercent })
                PayoffStrategy.AVALANCHE ->
                    debts
                        .filter { !it.paidOff }
                        .sortedWith(compareByDescending<ActiveDebt> { it.aprPercent }.thenBy { it.balanceMinor })
            }

        for (debt in ordered) {
            if (extraPool <= 0L) break
            val payment = minOf(debt.balanceMinor, extraPool)
            debt.balanceMinor -= payment
            extraPool -= payment
            totalPaid += payment
            if (debt.balanceMinor <= 0L) {
                debt.balanceMinor = 0L
                debt.paidOff = true
                order.add(debt.name)
            }
        }
    }

    return DebtStrategySummary(
        strategyName = strategy.label,
        monthsToPayoff = months,
        totalInterestMinor = totalInterest,
        totalPaidMinor = totalPaid,
        payoffOrder = order,
        completed = debts.all { it.paidOff },
    )
}

@Composable
internal fun MultiDebtPayoffSection(currency: String) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val symbol = DisplayFormatters.currencySymbol(currency).trim()
    val cardShape = RoundedCornerShape(metrics.radiusSmall)

    var nextId by remember { mutableIntStateOf(3) }
    var debts by remember {
        mutableStateOf(
            listOf(
                SimulatorDebtItem(1, "Credit Card", "45000", "36", "2500"),
                SimulatorDebtItem(2, "Personal Loan", "120000", "14", "4500"),
            ),
        )
    }
    var extraMonthlyInput by remember { mutableStateOf("5000") }
    var comparison by remember { mutableStateOf<DebtPayoffComparison?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Multi-Debt Payoff Simulator", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Text(
            "Compare Snowball (smallest balance first) vs Avalanche (highest rate first).",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        debts.forEachIndexed { idx, item ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surface, cardShape)
                        .border(BorderStroke(1.dp, palette.divider), cardShape)
                        .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SubDebtTextField(
                        value = item.name,
                        onValueChange = { v ->
                            debts = debts.mapIndexed { i, d -> if (i == idx) d.copy(name = v) else d }
                        },
                        label = "Debt ${idx + 1}",
                        modifier = Modifier.weight(1f),
                    )
                    if (debts.size > 1) {
                        IconButton(
                            onClick = { debts = debts.filterIndexed { i, _ -> i != idx } },
                            modifier =
                                Modifier.defaultMinSize(
                                    minWidth = metrics.minTouchTarget,
                                    minHeight = metrics.minTouchTarget,
                                ),
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove debt",
                                tint = palette.payable,
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubDebtTextField(
                        value = item.balanceInput,
                        onValueChange = { v ->
                            debts = debts.mapIndexed { i, d -> if (i == idx) d.copy(balanceInput = v) else d }
                        },
                        label = "Balance ($symbol)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    SubDebtTextField(
                        value = item.ratePercentInput,
                        onValueChange = { v ->
                            debts = debts.mapIndexed { i, d -> if (i == idx) d.copy(ratePercentInput = v) else d }
                        },
                        label = "APR %",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.75f),
                    )
                    SubDebtTextField(
                        value = item.minPaymentInput,
                        onValueChange = { v ->
                            debts = debts.mapIndexed { i, d -> if (i == idx) d.copy(minPaymentInput = v) else d }
                        },
                        label = "Min/mo",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.9f),
                    )
                }
            }
        }

        SubDebtTextField(
            value = extraMonthlyInput,
            onValueChange = { extraMonthlyInput = it },
            label = "Extra monthly payment ($symbol)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (debts.size < MAX_DEBTS) {
                SubDebtButton(
                    text = "Add debt",
                    onClick = {
                        val id = nextId
                        nextId += 1
                        debts = debts + SimulatorDebtItem(id, "Debt $id", "", "", "")
                    },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
            SubDebtButton(
                text = "Compare",
                onClick = {
                    val extraMinor =
                        if (extraMonthlyInput.isBlank()) 0L else parseToMinor(extraMonthlyInput, currency)
                    if (extraMinor == null || extraMinor < 0L) {
                        validationError = "Enter a valid non-negative extra payment."
                        comparison = null
                    } else {
                        val res = simulatePayoffComparison(debts, extraMinor, currency)
                        if (res == null) {
                            validationError = "Enter at least one debt with a positive balance."
                            comparison = null
                        } else {
                            validationError = null
                            comparison = res
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }

        validationError?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = palette.payable)
        }

        comparison?.let { res ->
            Spacer(modifier = Modifier.height(2.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrategyCard(res.snowball, currency, res.recommendedStrategy == "Snowball", Modifier.weight(1f))
                StrategyCard(res.avalanche, currency, res.recommendedStrategy == "Avalanche", Modifier.weight(1f))
            }
            val summaryText =
                when (res.recommendedStrategy) {
                    "Increase payment" ->
                        "Monthly payments do not cover interest on one or more debts."
                    "Tie" ->
                        "Both strategies finish at the same time with the same interest cost."
                    else -> {
                        val saved = DisplayFormatters.formatMinorDisplay(res.interestSavedMinor, currency)
                        val timePart =
                            if (res.monthsSaved > 0) {
                                " and ${res.monthsSaved} mo"
                            } else {
                                ""
                            }
                        "${res.recommendedStrategy} saves $saved in interest$timePart."
                    }
                }
            Text(summaryText, style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }
    }
}

@Composable
private fun StrategyCard(
    summary: DebtStrategySummary,
    currency: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusSmall)
    val borderColor = if (highlighted) palette.accent else palette.divider
    Column(
        modifier =
            modifier
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, borderColor), shape)
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = if (highlighted) "${summary.strategyName} · Best" else summary.strategyName,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlighted) palette.accent else palette.textPrimary,
        )
        Text(
            text = if (summary.completed) "${summary.monthsToPayoff} months" else "$MAX_SIMULATION_MONTHS+ months",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
        )
        Text(
            text = "Interest: ${DisplayFormatters.formatMinorDisplay(summary.totalInterestMinor, currency)}",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
        )
        if (summary.payoffOrder.isNotEmpty()) {
            Text(
                text = "Order: ${summary.payoffOrder.joinToString(" → ")}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary,
            )
        }
    }
}
