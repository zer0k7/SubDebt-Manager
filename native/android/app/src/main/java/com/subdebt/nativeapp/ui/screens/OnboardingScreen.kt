package com.subdebt.nativeapp.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.OnboardingGoal
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.adaptive.singlePanePadding
import com.subdebt.nativeapp.ui.components.AmbientBackdrop
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun OnboardingScreen(
    selectedGoal: OnboardingGoal?,
    onSelectGoal: (OnboardingGoal) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    onRestoreBackup: () -> Unit = {},
) {
    val palette = SubDebtThemeDefaults.palette
    val compact = LocalAdaptiveSpec.current.heightDp < 720.dp
    val metrics = SubDebtThemeDefaults.metrics

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        AmbientBackdrop()
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(LocalAdaptiveSpec.current.singlePanePadding())
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SubDebtBrandMark(size = 34.dp)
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
                    Text("Skip", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                }
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (compact) 4.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (compact) "Your private ledger" else "Every rupee,\nclear and private.",
                        style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Track balances and bills offline.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textSecondary,
                    )
                }

                GroupedSection {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Dinner split · ₹900", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Row(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.weight(1f).fillMaxHeight().background(palette.textPrimary))
                            Box(Modifier.weight(2f).fillMaxHeight().background(palette.receivable))
                        }
                        Text("Your share ₹300 · Collect ₹600", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Where would you like to start?",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    GroupedSection(Modifier.selectableGroup()) {
                        OnboardingGoal.entries.forEachIndexed { index, goal ->
                            val selected = selectedGoal == goal
                            val bg by animateColorAsState(
                                targetValue = if (selected) palette.accentSoft else Color.Transparent,
                                animationSpec = tween(if (SubDebtThemeDefaults.reduceMotion) 0 else SubDebtMotion.SMALL_STATE_MS),
                                label = "goal_bg",
                            )
                            val icon =
                                when (goal) {
                                    OnboardingGoal.TRACK_SPENDING -> Icons.AutoMirrored.Outlined.ReceiptLong
                                    OnboardingGoal.MANAGE_ACCOUNTS -> Icons.Outlined.AccountBalanceWallet
                                    OnboardingGoal.KEEP_KHATA -> Icons.Outlined.People
                                }
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .background(bg)
                                        .selectable(selected, role = Role.RadioButton) { onSelectGoal(goal) }
                                        .defaultMinSize(minHeight = metrics.minTouchTarget)
                                        .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) palette.accent else palette.textSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = goal.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = palette.textPrimary,
                                    )
                                    if (!compact) {
                                        Text(
                                            text = goal.description,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.textSecondary,
                                        )
                                    }
                                }
                                Box(
                                    modifier =
                                        Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) palette.accent else Color.Transparent)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (selected) palette.accent else palette.textTertiary,
                                                shape = CircleShape,
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = palette.onAccent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                            if (index < OnboardingGoal.entries.lastIndex) {
                                HorizontalDivider(
                                    color = palette.divider,
                                    thickness = 0.75.dp,
                                    modifier = Modifier.padding(start = 48.dp),
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SubDebtButton(
                    text = if (selectedGoal != null) "Get started" else "Open ledger",
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth(),
                )
                SubDebtButton(
                    text = "Restore a backup",
                    onClick = onRestoreBackup,
                    variant = SubDebtButtonVariant.TEXT,
                )
            }
        }
    }
}
