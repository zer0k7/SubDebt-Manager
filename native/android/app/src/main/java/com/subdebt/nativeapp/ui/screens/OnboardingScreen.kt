package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.OnboardingGoal
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun OnboardingScreen(
    selectedGoal: OnboardingGoal?,
    onSelectGoal: (OnboardingGoal) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    onRestoreBackup: () -> Unit = {},
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background)
                .systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SubDebtBrandMark(size = 36.dp)
                    Text(
                        text = "SubDebt",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                ) {
                    Text("Skip", color = palette.textSecondary)
                }
            }

            Text(
                text = "Offline money ledger for INR",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            Text(
                text = "Stored only on this device. No account, no sync, and no bank connection required.",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textSecondary,
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surface, RoundedCornerShape(metrics.radiusMedium))
                        .border(BorderStroke(1.dp, palette.divider), RoundedCornerShape(metrics.radiusMedium))
                        .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DirectionBadge(label = "Example preview", tone = BadgeTone.NEUTRAL)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Shared dinner", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                    Text("₹900", style = SubDebtType.rowAmount, color = palette.textPrimary)
                }
                Text(
                    text = "Your spending ₹300 · Two people owe ₹300 each. Numbers start empty until you add your own.",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textTertiary,
                )
            }

            Text(
                text = "What would you like to start with?",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )

            OnboardingGoal.entries.forEach { goal ->
                val selected = selectedGoal == goal
                val shape = RoundedCornerShape(metrics.radiusMedium)
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(if (selected) palette.accentSoft else palette.surface, shape)
                            .border(
                                BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) palette.accent else palette.divider),
                                shape,
                            ).clickable { onSelectGoal(goal) }
                            .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selected) palette.accent else palette.textPrimary,
                    )
                    Text(
                        text = goal.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SubDebtButton(
                    text = "Skip for now",
                    onClick = onSkip,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
                SubDebtButton(
                    text = if (selectedGoal != null) "Start" else "Open ledger",
                    onClick = onContinue,
                    modifier = Modifier.weight(1.4f),
                )
            }
            SubDebtButton(
                text = "Restore backup",
                onClick = onRestoreBackup,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
