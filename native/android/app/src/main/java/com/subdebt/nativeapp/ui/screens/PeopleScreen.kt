package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainPeopleFilter
import com.subdebt.nativeapp.state.PeopleUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.PersonRow
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.components.SummaryStrip
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

private val peopleFilters =
    listOf(
        DomainPeopleFilter.ALL to "All",
        DomainPeopleFilter.TO_COLLECT to "To collect",
        DomainPeopleFilter.TO_PAY to "To pay",
        DomainPeopleFilter.SETTLED to "Settled",
    )

@Composable
fun PeopleScreen(
    state: PeopleUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (DomainPeopleFilter) -> Unit,
    onResetSearch: () -> Unit,
    onAddPerson: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenCustomize: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = statusTop + if (spec.isCompactHeight) 8.dp else 16.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "People",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Khata & linked repayments",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                IconButton(
                    onClick = onOpenCustomize,
                    modifier =
                        Modifier.defaultMinSize(
                            minWidth = metrics.minTouchTarget,
                            minHeight = metrics.minTouchTarget,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Customize appearance",
                        tint = palette.textPrimary,
                    )
                }
            }
        }

        if (state.totals.isNotEmpty()) {
            item(key = "summary") {
                SummaryStrip(totals = state.totals)
            }
        }

        item(key = "search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    label = "Search people",
                    placeholder = "Name or phone",
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(peopleFilters, key = { it.first.name }) { (filter, label) ->
                        val selected = state.filter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onFilterChange(filter) },
                            label = { Text(label) },
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.accentSoft,
                                    selectedLabelColor = palette.accent,
                                ),
                            border =
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = palette.divider,
                                    selectedBorderColor = palette.accent,
                                ),
                            modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                        )
                    }
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            item(key = "error") {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.payable,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(palette.payableSoft, RoundedCornerShape(metrics.radiusSmall))
                            .border(BorderStroke(1.dp, palette.payable.copy(alpha = 0.25f)), RoundedCornerShape(metrics.radiusSmall))
                            .padding(12.dp),
                )
            }
        }

        when {
            state.isLoading && state.people.isEmpty() -> {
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
            }
            state.people.isEmpty() && (state.searchQuery.isNotBlank() || state.filter != DomainPeopleFilter.ALL) -> {
                item(key = "no_matches") {
                    EmptyStateView(
                        title = "No matching people",
                        body = "Try clearing your search or filter to view everyone in your ledger.",
                        actionLabel = "Reset search",
                        onAction = onResetSearch,
                    )
                }
            }
            state.people.isEmpty() -> {
                item(key = "empty") {
                    EmptyStateView(
                        title = "Start your first khata",
                        body = "Add a person to track money given, received, and partial settlements offline.",
                        actionLabel = "Add person",
                        onAction = onAddPerson,
                    )
                }
            }
            else -> {
                items(state.people, key = { it.person.id }) { item ->
                    PersonRow(
                        item = item,
                        onClick = { onOpenPerson(item.person.id) },
                    )
                }
                item(key = "add_person_footer") {
                    Spacer(modifier = Modifier.height(4.dp))
                    SubDebtButton(
                        text = "Add person",
                        onClick = onAddPerson,
                        variant = SubDebtButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.hasMore) {
                    item(key = "load_more") {
                        SubDebtButton(
                            text = "Load more",
                            onClick = onLoadMore,
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
