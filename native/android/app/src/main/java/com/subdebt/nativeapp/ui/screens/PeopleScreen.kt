package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainPeopleFilter
import com.subdebt.nativeapp.data.DomainPersonListItem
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

private enum class PersonSortOption(
    val label: String,
) {
    RECENT("Recent"),
    HIGHEST_TO_COLLECT("Highest to collect"),
    HIGHEST_TO_PAY("Highest to pay"),
    NAME_ASC("Name A-Z"),
}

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
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved

    var sortOption by rememberSaveable { mutableStateOf(PersonSortOption.RECENT) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var settledExpanded by rememberSaveable { mutableStateOf(false) }

    val sortedPeople =
        remember(state.people, sortOption) {
            sortPeople(state.people, sortOption)
        }
    val shouldGroupSettled = state.filter == DomainPeopleFilter.ALL && state.searchQuery.isBlank()
    val openPeople =
        remember(sortedPeople, shouldGroupSettled) {
            if (shouldGroupSettled) {
                sortedPeople.filter { it.openEntriesCount > 0 || it.balances.any { b -> b.netMinor != 0L } }
            } else {
                sortedPeople
            }
        }
    val settledPeople =
        remember(sortedPeople, shouldGroupSettled) {
            if (shouldGroupSettled) {
                sortedPeople.filter { it.openEntriesCount == 0 && it.balances.all { b -> b.netMinor == 0L } }
            } else {
                emptyList()
            }
        }
    val collapseSettledSection = shouldGroupSettled && openPeople.isNotEmpty() && settledPeople.isNotEmpty()

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = if (spec.isCompactHeight) 8.dp else 16.dp,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${sortedPeople.size} shown",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textTertiary,
                    )
                    Box {
                        FilterChip(
                            selected = sortOption != PersonSortOption.RECENT,
                            onClick = { sortMenuExpanded = true },
                            label = { Text("Sort: ${sortOption.label}") },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.ExpandMore,
                                    contentDescription = "Change sort order",
                                )
                            },
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.accentSoft,
                                    selectedLabelColor = palette.accent,
                                ),
                            border =
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = sortOption != PersonSortOption.RECENT,
                                    borderColor = palette.divider,
                                    selectedBorderColor = palette.accent,
                                ),
                            modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                        )
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = palette.surfaceElevated,
                        ) {
                            PersonSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            color = if (option == sortOption) palette.accent else palette.textPrimary,
                                        )
                                    },
                                    onClick = {
                                        sortOption = option
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            item(key = "error") {
                val errShape = RoundedCornerShape(metrics.radiusSmall)
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.payable,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(palette.payableSoft, errShape)
                            .border(BorderStroke(1.dp, palette.payable.copy(alpha = 0.25f)), errShape)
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
            sortedPeople.isEmpty() && (state.searchQuery.isNotBlank() || state.filter != DomainPeopleFilter.ALL) -> {
                val (emptyTitle, emptyBody) =
                    when {
                        state.searchQuery.isNotBlank() ->
                            "No matching people" to
                                "No contact matched \"${state.searchQuery.trim()}\". Clear search to see everyone."
                        state.filter == DomainPeopleFilter.TO_COLLECT ->
                            "Nothing to collect" to "No one currently has an open receivable balance."
                        state.filter == DomainPeopleFilter.TO_PAY ->
                            "Nothing to pay" to "You have no open payable balances right now."
                        else ->
                            "No settled contacts" to "People appear here once all open entries are cleared."
                    }
                item(key = "no_matches") {
                    EmptyStateView(
                        title = emptyTitle,
                        body = emptyBody,
                        actionLabel = "Show all",
                        onAction = onResetSearch,
                    )
                }
            }
            sortedPeople.isEmpty() -> {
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
                val primaryList = if (collapseSettledSection) openPeople else sortedPeople
                items(primaryList, key = { it.person.id }) { item ->
                    PersonRow(
                        item = item,
                        onClick = { onOpenPerson(item.person.id) },
                    )
                }
                if (collapseSettledSection) {
                    item(key = "settled_toggle") {
                        val toggleShape = RoundedCornerShape(metrics.radiusSmall)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = metrics.minTouchTarget)
                                    .clip(toggleShape)
                                    .background(palette.surfaceSubtle, toggleShape)
                                    .clickable { settledExpanded = !settledExpanded }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Settled (${settledPeople.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textSecondary,
                            )
                            Icon(
                                imageVector =
                                    if (settledExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription =
                                    if (settledExpanded) "Collapse settled contacts" else "Expand settled contacts",
                                tint = palette.textSecondary,
                            )
                        }
                    }
                    if (settledExpanded) {
                        items(settledPeople, key = { it.person.id }) { item ->
                            PersonRow(
                                item = item,
                                onClick = { onOpenPerson(item.person.id) },
                            )
                        }
                    }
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

private fun sortPeople(
    people: List<DomainPersonListItem>,
    option: PersonSortOption,
): List<DomainPersonListItem> =
    when (option) {
        PersonSortOption.RECENT ->
            people.sortedWith(
                compareByDescending<DomainPersonListItem> { it.lastActivityEpochMs }
                    .thenByDescending { it.person.createdAtEpochMs },
            )
        PersonSortOption.HIGHEST_TO_COLLECT ->
            people.sortedWith(
                compareByDescending<DomainPersonListItem> {
                    it.balances
                        .firstOrNull()
                        ?.netMinor
                        ?.coerceAtLeast(0L) ?: 0L
                }.thenBy { it.person.displayName.lowercase() },
            )
        PersonSortOption.HIGHEST_TO_PAY ->
            people.sortedWith(
                compareByDescending<DomainPersonListItem> {
                    val net = it.balances.firstOrNull()?.netMinor ?: 0L
                    if (net < 0L) -net else 0L
                }.thenBy { it.person.displayName.lowercase() },
            )
        PersonSortOption.NAME_ASC ->
            people.sortedBy { it.person.displayName.lowercase() }
    }
