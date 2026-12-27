package com.gitdive.app.ui.screens.home

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.APP_CATALOG
import com.gitdive.app.data.HOME_CATEGORY_ORDER
import com.gitdive.app.data.findCategory
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.Avatar
import com.gitdive.app.ui.components.CategoryTile
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.GitDiveLogo
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.SectionHeader
import com.gitdive.app.ui.components.StateBadge
import com.gitdive.app.ui.components.TrendingCard
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.categoryColor
import com.gitdive.app.ui.components.categoryIcon
import com.gitdive.app.ui.components.categoryLabel
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.BrandNavy
import com.gitdive.app.ui.theme.BrandNavyDeep
import com.gitdive.app.util.Fmt
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenSearch: () -> Unit,
    onOpenDiscover: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: HomeViewModel = viewModel(factory = vmFactory { HomeViewModel(container.repository) })
    val featured by vm.featured.collectAsState()
    val trending by vm.trending.collectAsState()
    val strings = LocalAppStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp)
    ) {
        HomeHeader(
            onOpenSettings = onOpenSettings
        )
        SearchBarRow(onOpenSearch = onOpenSearch, onOpenDiscover = { onOpenDiscover(null) })
        Spacer(Modifier.height(16.dp))
        HeroBanner(onCta = { onOpenDiscover(null) })
        Spacer(Modifier.height(20.dp))
        CategorySection(onOpenDiscover = onOpenDiscover)
        Spacer(Modifier.height(8.dp))
        SuggestedSection(
            state = featured,
            onOpenRepo = onOpenRepo,
            onRetry = { vm.refresh() },
            container = container
        )
        Spacer(Modifier.height(8.dp))
        TrendingSection(
            state = trending,
            onOpenRepo = onOpenRepo,
            onRetry = { vm.refresh() }
        )
        Spacer(Modifier.height(16.dp))
        SecurityBanner()
    }
}

/* -------------------- header + search -------------------- */

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GitDiveLogo(Modifier.size(40.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "GitDive",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Surface(
            modifier = Modifier.clickable(onClick = onOpenSettings),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = strings.settings,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(10.dp).size(20.dp)
            )
        }
    }
}

@Composable
private fun SearchBarRow(onOpenSearch: () -> Unit, onOpenDiscover: () -> Unit) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenSearch),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = strings.searchHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            modifier = Modifier.clickable(onClick = onOpenDiscover),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary
        ) {
            Icon(
                Icons.Rounded.Tune,
                contentDescription = strings.filter,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(10.dp).size(20.dp)
            )
        }
    }
}

/* -------------------- hero banner (matches approved design) -------------------- */

@Composable
private fun HeroBanner(onCta: () -> Unit) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(listOf(BrandNavy, BrandNavyDeep))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.heroTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.heroBody,
                        color = Color(0xFFB9C8E8),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(12.dp))
                GitDiveLogo(Modifier.size(56.dp))
            }
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.clickable(onClick = onCta),
                shape = RoundedCornerShape(12.dp),
                color = Color.White
            ) {
                Text(
                    text = strings.heroCta,
                    color = BrandNavy,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/* -------------------- categories (mirrors approved design grid) -------------------- */

@Composable
private fun CategorySection(onOpenDiscover: (String?) -> Unit) {
    val strings = LocalAppStrings.current
    val slugs = HOME_CATEGORY_ORDER
    SectionHeader(title = strings.categories, actionLabel = strings.seeAll) {
        onOpenDiscover(null)
    }
    val rows = slugs.chunked(3)
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { slug ->
                    CategoryTile(
                        title = categoryLabel(slug),
                        icon = categoryIcon(slug),
                        accent = categoryColor(slug),
                        modifier = Modifier.weight(1f)
                    ) { onOpenDiscover(slug) }
                }
                // pad the last row so tiles keep equal width
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/* -------------------- suggested for you -------------------- */

@Composable
private fun SuggestedSection(
    state: UiState<RepoCard?>,
    container: AppContainer,
    onOpenRepo: (String, String) -> Unit,
    onRetry: () -> Unit
) {
    val strings = LocalAppStrings.current
    SectionHeader(title = strings.suggested)

    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error -> ErrorBox(error = state.error, onRetry = onRetry)
        is UiState.Success -> {
            val card = state.data
            if (card != null) {
                FeaturedCard(card = card, container = container, onOpen = {
                    onOpenRepo(card.owner, card.repo)
                })
            } else {
                // Honest fallback: the curated catalog itself (no invented stats).
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = strings.catalogFallback,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    APP_CATALOG.take(3).forEach { entry ->
                        CatalogRow(
                            display = entry.display,
                            owner = entry.owner,
                            repo = entry.repo,
                            onOpen = { onOpenRepo(entry.owner, entry.repo) }
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(
    display: String,
    owner: String,
    repo: String,
    onOpen: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GitDiveLogo(Modifier.size(36.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(display, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Text(
                    text = "$owner/$repo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FeaturedCard(
    card: RepoCard,
    container: AppContainer,
    onOpen: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(url = card.avatar, size = 56)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = card.display,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = card.fullName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (card.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = card.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StateBadge(state = card.contentState)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.Star, contentDescription = null,
                    tint = Color(0xFFF59E0B), modifier = Modifier.size(14.dp))
                Text(" ${Fmt.count(card.stars.toLong())}",
                    style = MaterialTheme.typography.labelMedium)
                card.release?.apk?.let { apk ->
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Rounded.Download, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Text(" ${Fmt.count(apk.downloads.toLong())} ${strings.downloadsLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))

            // Real download action — enqueues the latest APK through the
            // system DownloadManager (only shown when an APK was verified).
            val apk = card.release?.apk
            if (apk != null) {
                Surface(
                    modifier = Modifier.clickable {
                        scope.launch {
                            container.downloads.start(
                                owner = card.owner,
                                repo = card.repo,
                                assetName = apk.name,
                                size = apk.size,
                                contentType = "application/vnd.android.package-archive",
                                url = apk.url
                            )
                            Toast.makeText(context, strings.downloadStarted, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.actionDownloadLatest,
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/* -------------------- trending -------------------- */

@Composable
private fun TrendingSection(
    state: UiState<List<RepoCard>>,
    onOpenRepo: (String, String) -> Unit,
    onRetry: () -> Unit
) {
    val strings = LocalAppStrings.current
    SectionHeader(title = strings.trendingWeek)

    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error -> ErrorBox(error = state.error, onRetry = onRetry)
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                // Honest empty (e.g. rate-limited sub-query) — no fake items.
                ErrorBox(error = com.gitdive.app.data.model.AppException.Generic(), onRetry = onRetry)
            } else {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.data, key = { it.id }) { card ->
                        TrendingCard(
                            card = card,
                            rank = state.data.indexOf(card) + 1
                        ) { onOpenRepo(card.owner, card.repo) }
                    }
                }
            }
        }
    }
}

/* -------------------- security banner (matches approved design) -------------------- */

@Composable
private fun SecurityBanner() {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = strings.securityTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.securityBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
