package com.subdebt.nativeapp.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainObligation
import com.subdebt.nativeapp.data.DomainTimelineItem
import com.subdebt.nativeapp.state.PersonDetailUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.PersonAvatar
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.TimelineRow
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun PersonDetailScreen(
    state: PersonDetailUiState,
    showBack: Boolean = true,
    onBack: () -> Unit,
    onToggleOpenBreakdown: () -> Unit,
    onYouGave: (String, String) -> Unit,
    onYouGot: (String, String) -> Unit,
    onSettleObligation: (DomainObligation, String) -> Unit,
    onOpenTimelineItem: (DomainTimelineItem) -> Unit,
    onLoadMoreTimeline: () -> Unit,
    onShareStatement: (() -> Unit)? = null,
    onComposeReminder: (() -> Unit)? = null,
    onOpenReminderSettings: (() -> Unit)? = null,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val context = LocalContext.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val detail = state.detail
    val primaryBalance = detail?.balances?.firstOrNull()
    val activeCurrency = primaryBalance?.currency ?: "INR"

    var directionFilter by rememberSaveable { mutableStateOf(TimelineDirectionFilter.ALL) }
    var dateFilter by rememberSaveable { mutableStateOf(TimelineDateFilter.ALL) }
    var showReminderSheet by remember { mutableStateOf(false) }
    var reminderDraft by remember { mutableStateOf("") }

    val filteredTimeline =
        remember(detail?.timeline, directionFilter, dateFilter) {
            val source = detail?.timeline.orEmpty()
            val today = LocalDate.now()
            val currentMonth = YearMonth.from(today)
            val thirtyDaysAgo = today.minusDays(30)
            source.filter { item ->
                val dirMatch =
                    when (directionFilter) {
                        TimelineDirectionFilter.ALL -> true
                        TimelineDirectionFilter.GAVE -> item.direction == DomainDirection.GAVE
                        TimelineDirectionFilter.GOT -> item.direction == DomainDirection.GOT
                    }
                val dateMatch =
                    when (dateFilter) {
                        TimelineDateFilter.ALL -> true
                        TimelineDateFilter.THIS_MONTH ->
                            runCatching { YearMonth.from(LocalDate.parse(item.effectiveDate)) == currentMonth }
                                .getOrDefault(true)
                        TimelineDateFilter.LAST_30_DAYS ->
                            runCatching { !LocalDate.parse(item.effectiveDate).isBefore(thirtyDaysAgo) }
                                .getOrDefault(true)
                    }
                dirMatch && dateMatch
            }
        }
    val hasActiveFilter =
        directionFilter != TimelineDirectionFilter.ALL || dateFilter != TimelineDateFilter.ALL

    if (showReminderSheet && detail != null) {
        ReminderComposerSheet(
            isOpen = true,
            draftText = reminderDraft,
            onDraftChange = { reminderDraft = it },
            onDismiss = { showReminderSheet = false },
        )
    }

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = 8.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showBack) {
                    IconButton(
                        onClick = onBack,
                        modifier =
                            Modifier.defaultMinSize(
                                minWidth = metrics.minTouchTarget,
                                minHeight = metrics.minTouchTarget,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to People",
                            tint = palette.textPrimary,
                        )
                    }
                }
                if (detail != null) {
                    PersonAvatar(
                        name = detail.person.displayName,
                        seed = detail.person.id,
                        size = 40.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail?.person?.displayName ?: "Khata",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val phone = detail?.person?.phone
                    if (!phone.isNullOrBlank()) {
                        Text(
                            text = phone,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        if (state.isLoading && detail == null) {
            item(key = "loading") {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
        } else if (detail != null) {
            item(key = "balance_header") {
                PersonBalanceCard(
                    detail = detail,
                    primaryBalance = primaryBalance,
                    activeCurrency = activeCurrency,
                    showOpenBreakdown = state.showOpenBreakdown,
                    onToggleOpenBreakdown = onToggleOpenBreakdown,
                    onYouGave = onYouGave,
                    onYouGot = onYouGot,
                    onSettleObligation = onSettleObligation,
                    onShareStatement = {
                        if (onShareStatement != null) {
                            onShareStatement()
                        } else {
                            val statement = buildLocalPersonStatement(detail)
                            val send =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, statement)
                                }
                            runCatching {
                                context.startActivity(Intent.createChooser(send, "Share statement"))
                            }
                        }
                    },
                    onComposeReminder = {
                        if (onComposeReminder != null) {
                            onComposeReminder()
                        } else {
                            reminderDraft = buildReminderDraft(detail)
                            showReminderSheet = true
                        }
                    },
                    onOpenReminderSettings = onOpenReminderSettings,
                )
            }

            item(key = "history_heading") {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text =
                            if (hasActiveFilter) {
                                "History (${filteredTimeline.size} of ${detail.totalTimelineCount})"
                            } else {
                                "History (${detail.totalTimelineCount})"
                            },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    if (detail.timeline.isNotEmpty()) {
                        TimelineFilterStrip(
                            directionFilter = directionFilter,
                            dateFilter = dateFilter,
                            onDirectionChange = { directionFilter = it },
                            onDateChange = { dateFilter = it },
                        )
                    }
                }
            }

            when {
                detail.timeline.isEmpty() -> {
                    item(key = "empty_history") {
                        EmptyStateView(
                            title = "No entries yet",
                            body = "Use You gave or You got above to start this person's khata.",
                            actionLabel = "You gave",
                            onAction = { onYouGave(detail.person.displayName, activeCurrency) },
                        )
                    }
                }
                filteredTimeline.isEmpty() -> {
                    item(key = "filtered_empty") {
                        EmptyStateView(
                            title = "No matching entries",
                            body = "Adjust direction or date filters to view more history.",
                            actionLabel = "Clear filters",
                            onAction = {
                                directionFilter = TimelineDirectionFilter.ALL
                                dateFilter = TimelineDateFilter.ALL
                            },
                        )
                    }
                }
                else -> {
                    items(filteredTimeline, key = { it.id }) { item ->
                        TimelineRow(
                            item = item,
                            onClick = { onOpenTimelineItem(item) },
                        )
                    }
                    if (state.hasMoreTimeline) {
                        item(key = "load_more_timeline") {
                            SubDebtButton(
                                text = "Load older entries",
                                onClick = onLoadMoreTimeline,
                                variant = SubDebtButtonVariant.SECONDARY,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        } else if (!state.errorMessage.isNullOrBlank()) {
            item(key = "error") {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.payable,
                )
            }
        }
    }
}
