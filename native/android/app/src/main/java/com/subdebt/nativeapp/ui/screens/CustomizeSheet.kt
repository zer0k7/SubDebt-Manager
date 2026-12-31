package com.subdebt.nativeapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.adaptive.singlePanePadding
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.components.SettingsRow
import com.subdebt.nativeapp.ui.components.TelegramLinkLauncher
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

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

    BackHandler(onBack = onDismiss)
    val spec = LocalAdaptiveSpec.current
    val appearance: @Composable () -> Unit = {
        AppearanceSettingsSection(
            preferences = preferences,
            onAppearanceChange = onAppearanceChange,
            onAccentChange = onAccentChange,
            onDensityChange = onDensityChange,
            onReduceMotionChange = onReduceMotionChange,
            onGlassRenderModeChange = onGlassRenderModeChange,
        )
    }
    val sections: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader("Privacy & data")
            GroupedSection {
                SettingsRow(
                    title = "Privacy & lock",
                    subtitle = if (preferences.privacyMaskEnabled) "Balances hidden" else "PIN, biometrics and balance visibility",
                    icon = Icons.Outlined.Lock,
                    showDivider = true,
                    onClick = {
                        onDismiss()
                        onOpenPrivacy()
                    },
                )
                SettingsRow(
                    title = "Protected Wallet",
                    subtitle = "Cards and private notes",
                    icon = Icons.Outlined.Shield,
                    showDivider = true,
                    onClick = {
                        onDismiss()
                        onOpenWallet()
                    },
                )
                SettingsRow(
                    title = "Backups & restore",
                    subtitle = "Local, folder, and Google Drive",
                    icon = Icons.Outlined.CloudDone,
                    showDivider = true,
                    onClick = {
                        onDismiss()
                        onOpenBackups()
                    },
                )
                SettingsRow(
                    title = "Offline reminders",
                    subtitle = "Bills, plans, debts and budget alerts",
                    icon = Icons.Outlined.Notifications,
                    onClick = onOpenReminders,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader("Preferences")
            GroupedSection {
                SettingsRow(
                    title = "Restore Home sections",
                    subtitle =
                        if (preferences.hiddenHomeSections.isEmpty()) {
                            "All sections visible"
                        } else {
                            "${preferences.hiddenHomeSections.size} hidden"
                        },
                    showChevron = false,
                    icon = Icons.Outlined.Visibility,
                    showDivider = true,
                    onClick = onRestoreHomeSections,
                )
                SettingsRow(
                    title = "Show introduction again",
                    showChevron = false,
                    icon = Icons.Outlined.Replay,
                    onClick = onShowIntroAgain,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(stringResource(R.string.telegram_about_title))
            GroupedSection {
                SettingsRow(
                    title = "Version & updates",
                    subtitle = "Check for new releases",
                    trailingText = "v${BuildConfig.VERSION_NAME}",
                    icon = Icons.Outlined.Info,
                    showDivider = true,
                    onClick = {
                        onDismiss()
                        onOpenAboutUpdates()
                    },
                )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { if (TelegramLinkLauncher.openChannel(context)) onTelegramOpened() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(36.dp)
                                .background(palette.surfaceSubtle, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_brand_telegram),
                            contentDescription = OfficialLinks.TELEGRAM_CHANNEL_NAME,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            OfficialLinks.TELEGRAM_CHANNEL_NAME,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary,
                        )
                        Text(
                            OfficialLinks.TELEGRAM_HANDLE,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                    IconButton(
                        onClick = { TelegramLinkLauncher.copyLink(context) },
                        modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                    ) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.telegram_copy_link),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (preferences.telegramHomeDismissed || preferences.telegramOpenedOnce) {
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(start = 62.dp),
                    )
                    SettingsRow(
                        title = stringResource(R.string.telegram_show_home_card),
                        icon = Icons.Outlined.Campaign,
                        onClick = onShowTelegramHomeAgain,
                    )
                }
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(spec.singlePanePadding())
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 1080.dp).fillMaxSize()) {
            val split = maxWidth >= 840.dp * spec.fontScale.coerceAtLeast(1f)
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = if (split) 1080.dp else 580.dp)
                    .fillMaxSize()
                    .padding(horizontal = metrics.screenHorizontal),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Settings", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                    IconButton(
                        onClick = onDismiss,
                        modifier =
                            Modifier
                                .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                                .background(palette.surface, CircleShape),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textPrimary)
                    }
                }
                val scroll = rememberScrollState()
                val spacing = Arrangement.spacedBy(metrics.sectionGap)
                if (split) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 12.dp), verticalArrangement = spacing) {
                            appearance()
                        }
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = spacing,
                        ) {
                            sections()
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = 12.dp), verticalArrangement = spacing) {
                        appearance()
                        sections()
                    }
                }
            }
        }
    }
}
