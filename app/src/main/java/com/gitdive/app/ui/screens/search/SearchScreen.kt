package com.gitdive.app.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.BackButton
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.RepoCardItem
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.appCardBorder
import com.gitdive.app.ui.components.vmFactory

@Composable
fun SearchScreen(
    container: AppContainer,
    onBack: () -> Unit = {},
    onOpenRepo: (String, String) -> Unit
) {
    val vm: SearchViewModel = viewModel(factory = vmFactory {
        SearchViewModel(container.repository, container.library, container.hyperSearch)
    })
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val appsOnly by vm.scopeAppsOnly.collectAsStateWithLifecycle()
    val sortNewest by vm.sortNewest.collectAsStateWithLifecycle()
    val recent by vm.recentSearches.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val canLoadMore by vm.canLoadMore.collectAsStateWithLifecycle()
    val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    SearchScreenContent(
        query = query,
        results = results,
        appsOnly = appsOnly,
        sortNewest = sortNewest,
        recent = recent,
        loadingMore = loadingMore,
        canLoadMore = canLoadMore,
        isRefreshing = isRefreshing,
        total = total,
        focusRequester = focusRequester,
        onBack = onBack,
        onQueryChange = { vm.setQuery(it) },
        onScopeChange = { vm.setScope(it) },
        onSortChange = { vm.setSortNewest(it) },
        onPickRecent = { vm.setQuery(it); vm.search(it, fresh = true) },
        onClearRecent = { vm.clearRecent() },
        onRetry = { vm.search(query, fresh = true, forceRefresh = true) },
        onLoadMore = { vm.loadMore() },
        onOpenRepo = onOpenRepo
    )
}

@Composable
fun SearchScreenContent(
    query: String,
    results: UiState<List<RepoCard>>?,
    appsOnly: Boolean,
    recent: List<String>,
    loadingMore: Boolean,
    total: Int,
    sortNewest: Boolean = true,
    canLoadMore: Boolean = false,
    isRefreshing: Boolean = false,
    focusRequester: FocusRequester? = null,
    onBack: (() -> Unit)? = null,
    onQueryChange: (String) -> Unit,
    onScopeChange: (Boolean) -> Unit,
    onSortChange: (Boolean) -> Unit = {},
    onPickRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenRepo: (String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("search_screen")
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (onBack != null) 4.dp else 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        BackButton(onBack = onBack)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(strings.searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = strings.clear,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(15.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                            .testTag("search_input")
                    )
                }

                Spacer(Modifier.height(10.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ScopeSegment(
                            label = strings.searchScopeAll,
                            selected = !appsOnly,
                            modifier = Modifier.weight(1f)
                        ) { onScopeChange(false) }
                        ScopeSegment(
                            label = strings.searchScopeApps,
                            selected = appsOnly,
                            modifier = Modifier.weight(1f)
                        ) { onScopeChange(true) }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SortPill(
                        label = strings.sortNewest,
                        selected = sortNewest,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_sort_newest")
                    ) { onSortChange(true) }
                    SortPill(
                        label = strings.sortRelevance,
                        selected = !sortNewest,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_sort_relevance")
                    ) { onSortChange(false) }
                }
            }
        }
        if (isRefreshing && results is UiState.Success) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .testTag("search_refreshing_bar"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))

        when (results) {
            null -> {
                if (recent.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = strings.emptySearchTitle,
                        body = strings.emptySearchBody
                    )
                } else {
                    RecentSearches(
                        recent = recent,
                        onPick = onPickRecent,
                        onClear = onClearRecent
                    )
                }
            }
            is UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(error = results.error, onRetry = onRetry)
            is UiState.Success -> {
                if (results.data.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = strings.noResults,
                        body = strings.emptySearchBody
                    )
                } else {
                    val listState = rememberLazyListState()
                    val shouldLoadMore by remember(results.data.size, canLoadMore, loadingMore, isRefreshing) {
                        derivedStateOf {
                            if (!canLoadMore || loadingMore || isRefreshing) return@derivedStateOf false
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            lastVisible >= (results.data.size - 4).coerceAtLeast(0)
                        }
                    }
                    LaunchedEffect(shouldLoadMore) {
                        if (shouldLoadMore) onLoadMore()
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp),
                        modifier = Modifier.testTag("search_results_list")
                    ) {
                        if (total > 0) {
                            item(key = "results-count") {
                                Text(
                                    text = "${results.data.size} / $total",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                                )
                            }
                        }
                        items(
                            items = results.data,
                            key = { it.id },
                            contentType = { "repo_card" }
                        ) { card ->
                            RepoCardItem(card = card) {
                                onOpenRepo(card.owner, card.repo)
                            }
                        }
                        if (loadingMore) {
                            item(key = "loading-more") { LoadingBox(Modifier.height(80.dp)) }
                        } else if (canLoadMore || results.data.size < total) {
                            item(key = "load-more-button") {
                                Surface(
                                    onClick = onLoadMore,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .heightIn(min = 48.dp)
                                        .testTag("search_load_more")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = strings.loadMore,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        border = if (selected) appCardBorder(alpha = 0.7f) else null,
        onClick = onClick
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SortPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) null else appCardBorder(alpha = 0.65f),
        onClick = onClick
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentSearches(
    recent: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.recentSearches,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Transparent,
                onClick = onClear,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                    Text(
                        text = strings.clear,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        recent.forEach { entry ->
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                onClick = { onPick(entry) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        entry,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
