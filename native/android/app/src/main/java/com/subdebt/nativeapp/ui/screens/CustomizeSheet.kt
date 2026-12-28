package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.BuildConfig
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.data.OfficialLinks
import com.subdebt.nativeapp.data.RowDensity
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.TelegramLinkLauncher
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun CustomizeSheet(
    isOpen: Boolean,
    preferences: AppPreferences,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onAccentChange: (AccentOption) -> Unit,
    onDensityChange: (RowDensity) -> Unit,
    onReducedEffectsChange: (Boolean) -> Unit,
    onReduceMotionChange: (Boolean) -> Unit,
    onGlassRenderModeChange: (GlassRenderMode) -> Unit = {},
    onShowIntroAgain: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenBackups: () -> Unit,
    onRestoreHomeSections: () -> Unit,
    onShowTelegramHomeAgain: () -> Unit = {},
    onTelegramOpened: () -> Unit = {},
    onOpenAboutUpdates: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(
            text = "Customize",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(14.dp))

        Text("Theme", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppearanceMode.entries.forEach { mode ->
                FilterChip(
                    selected = preferences.appearanceMode == mode,
                    onClick = { onAppearanceChange(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Accent", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AccentOption.entries, key = { it.key }) { option ->
                FilterChip(
                    selected = preferences.accentOption == option,
                    onClick = { onAccentChange(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Row density", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RowDensity.entries.forEach { density ->
                FilterChip(
                    selected = preferences.rowDensity == density,
                    onClick = { onDensityChange(density) },
                    label = { Text(density.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("Glass style", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassRenderMode.entries.forEach { mode ->
                FilterChip(
                    selected = preferences.glassRenderMode == mode,
                    onClick = { onGlassRenderModeChange(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        val activeTreatment = SubDebtThemeDefaults.resolveGlassTreatment(GlassSurfaceRole.FLOATING_CONTROL, hasBackdropSource = false)
        Text(
            text = "${preferences.glassRenderMode.summary} Active: ${activeTreatment.label}.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        GlassSurface(
            backdrop = null,
            role = GlassSurfaceRole.FLOATING_CONTROL,
            shape = RoundedCornerShape(metrics.radiusMedium),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Preview (sample)", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Text("₹1,250.00", style = SubDebtType.rowAmount, color = palette.textPrimary)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = metrics.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Reduce motion", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Switch(checked = preferences.reduceMotion, onCheckedChange = onReduceMotionChange)
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(14.dp))
        SubDebtButton(
            text = "Privacy & security",
            onClick = {
                onDismiss()
                onOpenPrivacy()
            },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Protected Wallet",
            onClick = {
                onDismiss()
                onOpenWallet()
            },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Backups & restore",
            onClick = {
                onDismiss()
                onOpenBackups()
            },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Offline reminders",
            onClick = onOpenReminders,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Restore hidden Home sections",
            onClick = onRestoreHomeSections,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Show introduction again",
            onClick = onShowIntroAgain,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Never deletes or resets any local records.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.telegram_about_title), style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            SubDebtButton(
                text = "About & updates (v${BuildConfig.VERSION_NAME})",
                onClick = {
                    onDismiss()
                    onOpenAboutUpdates()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Community · ${OfficialLinks.TELEGRAM_CHANNEL_NAME} (${OfficialLinks.TELEGRAM_HANDLE})",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton(
                    text = stringResource(R.string.telegram_join_action),
                    onClick = { if (TelegramLinkLauncher.openChannel(context)) onTelegramOpened() },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1.2f),
                )
                SubDebtButton(
                    text = stringResource(R.string.telegram_copy_link),
                    onClick = { TelegramLinkLauncher.copyLink(context) },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
            if (preferences.telegramHomeDismissed || preferences.telegramOpenedOnce) {
                SubDebtButton(
                    text = stringResource(R.string.telegram_show_home_card),
                    onClick = onShowTelegramHomeAgain,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SubDebtButton(
            text = "Done",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
