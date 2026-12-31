package com.subdebt.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.data.OfficialLinks
import com.subdebt.nativeapp.data.WhatsNewRegistry
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.TelegramLinkLauncher
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.updates.DistributionPolicy
import com.subdebt.nativeapp.updates.UpdateCheckState
import com.subdebt.nativeapp.updates.UpdateSource
import com.subdebt.nativeapp.updates.UpdateStatus
import com.subdebt.nativeapp.updates.UpdateVersionPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LAST_CHECK_FORMATTER = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.getDefault())

@Composable
fun AboutUpdatesSheet(
    isOpen: Boolean,
    updateState: UpdateCheckState,
    showTelegramHomeToggle: Boolean,
    onCheckNow: () -> Unit,
    onSelectSource: (UpdateSource) -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onSkipCandidate: () -> Unit,
    onShowWhatsNewOpened: () -> Unit,
    onShowTelegramHomeAgain: () -> Unit,
    onTelegramOpened: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val shape = RoundedCornerShape(metrics.radiusMedium)
    var showWhatsNew by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    val eligibleSources = remember(updateState.distribution) { DistributionPolicy.eligibleSources(updateState.distribution) }
    val bundled = remember(updateState.installedVersionName) { WhatsNewRegistry.currentFor(updateState.installedVersionName) }

    AdaptiveEditorScaffold(onDismissRequest = onDismiss, tabletopHeader = stringResource(R.string.telegram_about_title)) {
        Text("SubDebt Manager", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Version ${updateState.installedVersionName} · ${updateState.status.label}",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        updateState.message?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
        Spacer(modifier = Modifier.height(10.dp))

        SubDebtButton(
            text = if (updateState.isBusy) "Checking…" else "Check for updates",
            onClick = onCheckNow,
            enabled = !updateState.isBusy,
            loading = updateState.isBusy,
            modifier = Modifier.fillMaxWidth(),
        )

        updateState.candidate?.let { cand ->
            if (updateState.status == UpdateStatus.AVAILABLE_INSTALLABLE ||
                updateState.status == UpdateStatus.RELEASE_PUBLISHED_INFO_ONLY
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(
                                palette.surface,
                                shape,
                            ).border(BorderStroke(1.dp, palette.divider), shape)
                            .padding(metrics.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("v${cand.versionName}", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(cand.plainNotes, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cand.releasePageUrl?.takeIf { UpdateVersionPolicy.isSafeGitHubReleaseUrl(it) }?.let { url ->
                            SubDebtButton(
                                text = if (cand.isInstallableForThisBuild) "Open release" else "View release",
                                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        SubDebtButton(
                            "Skip version",
                            onSkipCandidate,
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Update source", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            eligibleSources.forEach { src ->
                FilterChip(
                    selected = updateState.effectiveSource == src,
                    onClick = { onSelectSource(src) },
                    label = { Text(src.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Check automatically once a day",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Switch(checked = updateState.autoCheckEnabled, onCheckedChange = onToggleAutoCheck)
        }
        Text(
            "Contacts only the selected source at most once per day after unlock. Default is manual.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = if (showWhatsNew) "Hide What's new" else "What's new in this version",
            onClick = {
                showWhatsNew = !showWhatsNew
                if (showWhatsNew) onShowWhatsNewOpened()
            },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        if (showWhatsNew) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            palette.surface,
                            shape,
                        ).border(BorderStroke(1.dp, palette.divider), shape)
                        .padding(metrics.cardPadding),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                bundled.highlights.forEach { h -> Text("• $h", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary) }
                Spacer(modifier = Modifier.height(4.dp))
                SubDebtButton(
                    text = stringResource(R.string.telegram_follow_updates),
                    onClick = { if (TelegramLinkLauncher.openChannel(context)) onTelegramOpened() },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = if (showDetails) "Hide app details" else "Show app details",
            onClick = { showDetails = !showDetails },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        if (showDetails) {
            Text(
                text =
                    listOf(
                        "App ID: ${updateState.installedPackage}",
                        "Build number: ${updateState.installedVersionCode}",
                        "Source: ${updateState.distribution.label}",
                        "Last successful check: ${formatLastCheckEpochMs(updateState.lastSuccessEpochMs)}",
                    ).joinToString("\n"),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Community", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Text(
            "${OfficialLinks.TELEGRAM_CHANNEL_NAME} (${OfficialLinks.TELEGRAM_HANDLE}) — ${OfficialLinks.TELEGRAM_PURPOSE}",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton(stringResource(R.string.telegram_join_action), {
                if (TelegramLinkLauncher.openChannel(context)) onTelegramOpened()
            }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1.2f))
            SubDebtButton(stringResource(R.string.telegram_copy_link), {
                TelegramLinkLauncher.copyLink(context)
            }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
        }
        if (showTelegramHomeToggle) {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtButton(
                stringResource(R.string.telegram_show_home_card),
                onShowTelegramHomeAgain,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

private fun formatLastCheckEpochMs(epochMs: Long?): String {
    if (epochMs == null || epochMs <= 0L) return "Never"
    return runCatching {
        Instant
            .ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(LAST_CHECK_FORMATTER)
    }.getOrDefault("Unavailable")
}
