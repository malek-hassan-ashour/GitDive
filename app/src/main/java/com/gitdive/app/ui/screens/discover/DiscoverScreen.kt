package com.gitdive.app.ui.screens.discover

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.CATEGORIES
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.RepoCardItem
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.appCardBorder
import com.gitdive.app.ui.components.categoryColor
import com.gitdive.app.ui.components.categoryIcon
import com.gitdive.app.ui.components.categoryLabel
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DiscoverScreen(
    container: AppContainer,
    initialCategory: String?,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: DiscoverViewModel = viewModel(factory = vmFactory {
        DiscoverViewModel(container.repository, container.hyperExplore)
    })
    val feedState by vm.feedState.collectAsStateWithLifecycle()

    var selectedSlug by remember { mutableStateOf(initialCategory ?: "all") }
    var type by remember { mutableStateOf(CategoryType.ALL) }
    var selectedWindow by remember {
        mutableStateOf<DiscoverWindow?>(
            if (initialCategory.isNullOrBlank()) DiscoverWindow.JUST_NOW else null
        )
    }

    LaunchedEffect(selectedSlug, type, selectedWindow) {
        vm.load(selectedSlug, type, selectedWindow)
    }

    DiscoverScreenContent(
        state = feedState,
        selectedSlug = selectedSlug,
        type = type,
        selectedWindow = selectedWindow,
        onSelectType = { type = it },
        onSelectWindow = { selectedWindow = it },
        onSelectCategory = { selectedSlug = it },
        onRetry = { vm.retry() },
        onLoadMore = { vm.loadMore() },
        onOpenRepo = onOpenRepo
    )
}

@Composable
fun DiscoverScreenContent(
    state: UiState<DiscoverFeedState>,
    selectedSlug: String,
    type: CategoryType,
    selectedWindow: DiscoverWindow?,
    onSelectType: (CategoryType) -> Unit,
    onSelectWindow: (DiscoverWindow?) -> Unit,
    onSelectCategory: (String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit = {},
    onOpenRepo: (String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discover_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(top = 12.dp, bottom = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Explore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = strings.discoverScreenTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("discover_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.refresh,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Fresh Discover time window strip
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("fresh_window_row")
                ) {
                    item(key = "win-just-now") {
                        WindowChip(
                            label = strings.windowJustNow,
                            icon = Icons.Rounded.Bolt,
                            selected = selectedWindow == DiscoverWindow.JUST_NOW,
                            modifier = Modifier.testTag("window_just_now")
                        ) { onSelectWindow(DiscoverWindow.JUST_NOW) }
                    }
                    item(key = "win-last-hour") {
                        WindowChip(
                            label = strings.windowLastHour,
                            icon = Icons.Rounded.Schedule,
                            selected = selectedWindow == DiscoverWindow.LAST_HOUR
                        ) { onSelectWindow(DiscoverWindow.LAST_HOUR) }
                    }
                    item(key = "win-today") {
                        WindowChip(
                            label = strings.windowToday,
                            icon = Icons.Rounded.Today,
                            selected = selectedWindow == DiscoverWindow.TODAY
                        ) { onSelectWindow(DiscoverWindow.TODAY) }
                    }
                    item(key = "win-this-week") {
                        WindowChip(
                            label = strings.windowThisWeek,
                            icon = Icons.Rounded.DateRange,
                            selected = selectedWindow == DiscoverWindow.THIS_WEEK
                        ) { onSelectWindow(DiscoverWindow.THIS_WEEK) }
                    }
                    item(key = "win-new-releases") {
                        WindowChip(
                            label = strings.windowNewReleases,
                            icon = Icons.Rounded.NewReleases,
                            selected = selectedWindow == DiscoverWindow.NEW_RELEASES
                        ) { onSelectWindow(DiscoverWindow.NEW_RELEASES) }
                    }
                    item(key = "win-recent") {
                        WindowChip(
                            label = strings.windowRecentlyUpdated,
                            icon = Icons.Rounded.Update,
                            selected = selectedWindow == DiscoverWindow.RECENTLY_UPDATED
                        ) { onSelectWindow(DiscoverWindow.RECENTLY_UPDATED) }
                    }
                    item(key = "win-cat") {
                        WindowChip(
                            label = strings.windowCategories,
                            icon = Icons.Rounded.Category,
                            selected = selectedWindow == null
                        ) { onSelectWindow(null) }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Unified segmented pill control for Apps / Projects / All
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
                        TypeSegment(
                            label = strings.searchScopeApps,
                            selected = type == CategoryType.APPS,
                            modifier = Modifier.weight(1f)
                        ) { onSelectType(CategoryType.APPS) }
                        TypeSegment(
                            label = strings.searchScopeProjects,
                            selected = type == CategoryType.PROJECTS,
                            modifier = Modifier.weight(1f)
                        ) { onSelectType(CategoryType.PROJECTS) }
                        TypeSegment(
                            label = strings.searchScopeAll,
                            selected = type == CategoryType.ALL,
                            modifier = Modifier.weight(1f)
                        ) { onSelectType(CategoryType.ALL) }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Category chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CATEGORIES, key = { it.slug }) { category ->
                        val selected = category.slug == selectedSlug
                        val accent = categoryColor(category.slug)
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = if (selected) null else BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                            ),
                            onClick = { onSelectCategory(category.slug) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = categoryIcon(category.slug),
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = categoryLabel(category.slug),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        if ((state as? UiState.Success)?.data?.isRefreshing == true) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .testTag("discover_refreshing_bar"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))

        when (state) {
            is UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(error = state.error, onRetry = onRetry)
            is UiState.Success -> {
                val data = state.data
                when {
                    data.rateLimited -> {
                        EmptyState(
                            icon = Icons.Rounded.HourglassEmpty,
                            title = strings.freshRateLimitedTitle,
                            body = strings.freshRateLimitedBody,
                            ctaLabel = strings.actionRetry,
                            onCta = onRetry,
                            modifier = Modifier.testTag("discover_rate_limited")
                        )
                    }
                    data.items.isEmpty() && !data.isRefreshing -> {
                        EmptyState(
                            icon = Icons.Rounded.Schedule,
                            title = strings.freshEmptyTitle,
                            body = strings.freshEmptyBody,
                            ctaLabel = strings.actionRetry,
                            onCta = onRetry
                        )
                    }
                    data.items.isEmpty() && data.isRefreshing -> LoadingBox()
                    else -> {
                        val listState = rememberLazyListState()
                        val shouldLoadMore by remember(
                            data.items.size,
                            data.canLoadMore,
                            data.loadingMore,
                            data.isRefreshing
                        ) {
                            derivedStateOf {
                                if (!data.canLoadMore || data.loadingMore || data.isRefreshing) return@derivedStateOf false
                                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                lastVisible >= (data.items.size - 4).coerceAtLeast(0)
                            }
                        }
                        LaunchedEffect(shouldLoadMore) {
                            if (shouldLoadMore) onLoadMore()
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("discover_results_list"),
                            contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp)
                        ) {
                            if (data.queryUsed.isNotBlank()) {
                                item(key = "fresh-query-meta") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = appCardBorder(alpha = 0.5f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Code,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = data.queryUsed,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            items(
                                items = data.items,
                                key = { it.id },
                                contentType = { "repo_card" }
                            ) { card ->
                                RepoCardItem(
                                    card = card,
                                    showAbsoluteTimestamp = data.isFreshMode
                                ) {
                                    onOpenRepo(card.owner, card.repo)
                                }
                            }
                            if (data.loadingMore) {
                                item(key = "discover-loading-more") { LoadingBox(Modifier.height(80.dp)) }
                            } else if (data.canLoadMore) {
                                item(key = "discover-load-more") {
                                    Surface(
                                        onClick = onLoadMore,
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                            .heightIn(min = 48.dp)
                                            .testTag("discover_load_more")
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
}

@Composable
private fun WindowChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = if (selected) BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        ) else null,
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TypeSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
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
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
