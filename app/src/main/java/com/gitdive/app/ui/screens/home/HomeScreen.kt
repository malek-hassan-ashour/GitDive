package com.gitdive.app.ui.screens.home

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.gitdive.app.AppContainer
import com.gitdive.app.R
import com.gitdive.app.data.APP_CATALOG
import com.gitdive.app.data.HOME_CATEGORY_ORDER
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.Avatar
import com.gitdive.app.ui.components.CategoryTile
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.GitDiveLogo
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.SectionHeader
import com.gitdive.app.ui.components.SourceBadge
import com.gitdive.app.ui.components.StateBadge
import com.gitdive.app.ui.components.TrendingCard
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.appCardBorder
import com.gitdive.app.ui.components.categoryColor
import com.gitdive.app.ui.components.categoryIcon
import com.gitdive.app.ui.components.categoryLabel
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.AmberStar
import com.gitdive.app.ui.theme.BrandCyan
import com.gitdive.app.ui.theme.BrandNavy
import com.gitdive.app.ui.theme.BrandNavyDeep
import com.gitdive.app.ui.theme.GreenDarkBg
import com.gitdive.app.ui.theme.GreenDarkFg
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.ui.theme.GreenVibrant
import com.gitdive.app.ui.theme.LocalIsDarkTheme
import com.gitdive.app.util.Fmt
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    container: AppContainer,
    scrollToTopSignal: Int = 0,
    onOpenSearch: () -> Unit,
    onOpenDiscover: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: HomeViewModel = viewModel(factory = vmFactory { HomeViewModel(container.repository) })
    val featured by vm.featured.collectAsStateWithLifecycle()
    val trending by vm.trending.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current

    HomeScreenContent(
        featured = featured,
        trending = trending,
        scrollToTopSignal = scrollToTopSignal,
        onOpenSearch = onOpenSearch,
        onOpenDiscover = onOpenDiscover,
        onOpenSettings = onOpenSettings,
        onOpenRepo = onOpenRepo,
        onRetry = { vm.refresh(forceRefresh = true) },
        onRetryFeatured = { vm.retryFeatured() },
        onRetryTrending = { vm.retryTrending() },
        onDownloadFeatured = { card ->
            val apk = card.release?.apk ?: return@HomeScreenContent
            scope.launch {
                container.downloads.enqueue(
                    owner = card.owner,
                    repo = card.repo,
                    assetName = apk.name,
                    size = apk.size,
                    contentType = "application/vnd.android.package-archive",
                    url = apk.url,
                    source = card.source.name.lowercase(),
                    expectedSha256 = apk.sha256,
                    expectedPackageId = card.fdroidPackage
                )
                Toast.makeText(context, strings.downloadStarted, Toast.LENGTH_SHORT).show()
            }
        }
    )
}

@Composable
fun HomeScreenContent(
    featured: UiState<RepoCard?>,
    trending: UiState<List<RepoCard>>,
    scrollToTopSignal: Int = 0,
    onOpenSearch: () -> Unit,
    onOpenDiscover: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRepo: (String, String) -> Unit,
    onRetry: () -> Unit,
    onRetryFeatured: () -> Unit = onRetry,
    onRetryTrending: () -> Unit = onRetry,
    onDownloadFeatured: (RepoCard) -> Unit
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 20.dp)
            .testTag("home_screen")
    ) {
        HomeHeader(onRefresh = onRetry, onOpenSettings = onOpenSettings)
        SearchBarRow(onOpenSearch = onOpenSearch, onOpenDiscover = { onOpenDiscover(null) })
        Spacer(Modifier.height(16.dp))
        HeroBanner(onCta = { onOpenDiscover(null) })
        Spacer(Modifier.height(18.dp))
        CategorySection(onOpenDiscover = onOpenDiscover)
        Spacer(Modifier.height(12.dp))
        SuggestedSection(
            state = featured,
            onOpenRepo = onOpenRepo,
            onRetry = onRetryFeatured,
            onDownload = onDownloadFeatured
        )
        Spacer(Modifier.height(12.dp))
        TrendingSection(
            state = trending,
            onOpenRepo = onOpenRepo,
            onRetry = onRetryTrending
        )
        Spacer(Modifier.height(18.dp))
        SecurityBanner()
    }
}

@Composable
private fun HomeHeader(
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            GitDiveLogo(Modifier.size(42.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "GitDive",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_refresh_button"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = appCardBorder(),
                onClick = onRefresh
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = strings.refresh,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("open_settings_button"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = appCardBorder(),
                onClick = onOpenSettings
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.settings,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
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
        AppCard(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .testTag("home_search_bar"),
            shape = RoundedCornerShape(15.dp),
            onClick = onOpenSearch
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = strings.searchHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            modifier = Modifier
                .size(50.dp)
                .testTag("home_filter_button"),
            shape = RoundedCornerShape(15.dp),
            color = MaterialTheme.colorScheme.primary,
            onClick = onOpenDiscover
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = strings.filter,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun HeroBanner(onCta: () -> Unit) {
    val strings = LocalAppStrings.current
    val isPreview = LocalInspectionMode.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(BrandNavy, BrandNavyDeep)))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(BrandCyan.copy(alpha = 0.35f), Color.White.copy(alpha = 0.08f))
                ),
                shape = RoundedCornerShape(24.dp)
            )
    ) {
        AsyncImage(
            model = R.drawable.img_hero_banner_1798416504811,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = if (isPreview) painterResource(R.drawable.img_hero_banner_1798416504811) else null,
            error = if (isPreview) painterResource(R.drawable.img_hero_banner_1798416504811) else null,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            BrandNavyDeep.copy(alpha = 0.88f),
                            BrandNavy.copy(alpha = 0.62f),
                            BrandNavyDeep.copy(alpha = 0.45f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = BrandCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = strings.sourceBoth,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = strings.heroTitle,
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.heroBody,
                color = Color(0xFFD2DDF3),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(16.dp))
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hero_cta_button"),
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                onClick = onCta
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.heroCta,
                        color = BrandNavy,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = BrandNavy,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategorySection(onOpenDiscover: (String?) -> Unit) {
    val strings = LocalAppStrings.current
    val slugs = HOME_CATEGORY_ORDER
    SectionHeader(
        title = strings.categories,
        leadingIcon = Icons.Rounded.Category,
        actionLabel = strings.seeAll
    ) {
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
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SuggestedSection(
    state: UiState<RepoCard?>,
    onOpenRepo: (String, String) -> Unit,
    onRetry: () -> Unit,
    onDownload: (RepoCard) -> Unit
) {
    val strings = LocalAppStrings.current
    SectionHeader(
        title = strings.suggested,
        leadingIcon = Icons.Rounded.AutoAwesome,
        iconTint = MaterialTheme.colorScheme.primary
    )

    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error -> ErrorBox(error = state.error, onRetry = onRetry)
        is UiState.Success -> {
            val card = state.data
            if (card != null) {
                FeaturedCard(
                    card = card,
                    onOpen = { onOpenRepo(card.owner, card.repo) },
                    onDownload = { onDownload(card) }
                )
            } else {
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
                        Spacer(Modifier.height(8.dp))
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
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onOpen
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GitDiveLogo(Modifier.size(38.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(display, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
    onOpen: () -> Unit,
    onDownload: () -> Unit
) {
    val strings = LocalAppStrings.current
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        ),
        onClick = onOpen
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle accent top highlight bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(MaterialTheme.colorScheme.primary, BrandCyan)
                        )
                    )
            )
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(url = card.avatar, size = 58)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = card.display,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            SourceBadge(source = card.source)
                        }
                        Text(
                            text = card.fullName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (card.description.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = card.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StateBadge(state = card.contentState)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = null,
                            tint = AmberStar,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            " ${Fmt.count(card.stars.toLong())}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    card.release?.apk?.let { apk ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                " ${Fmt.count(apk.downloads.toLong())} ${strings.downloadsLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val apk = card.release?.apk
                if (apk != null) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("featured_download_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        onClick = onDownload
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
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
}

@Composable
private fun TrendingSection(
    state: UiState<List<RepoCard>>,
    onOpenRepo: (String, String) -> Unit,
    onRetry: () -> Unit
) {
    val strings = LocalAppStrings.current
    SectionHeader(
        title = strings.trendingWeek,
        leadingIcon = Icons.Rounded.LocalFireDepartment,
        iconTint = Color(0xFFEA580C)
    )

    when (state) {
        is UiState.Loading -> LoadingBox(Modifier.testTag("trending_loading"))
        is UiState.Error -> ErrorBox(
            error = state.error,
            onRetry = onRetry,
            modifier = Modifier.testTag("trending_error")
        )
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.LocalFireDepartment,
                    title = strings.emptyTrendingTitle,
                    body = strings.emptyTrendingBody,
                    ctaLabel = strings.actionRetry,
                    onCta = onRetry,
                    modifier = Modifier.testTag("trending_empty")
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("trending_list")
                ) {
                    itemsIndexed(state.data, key = { _, card -> card.id }) { index, card ->
                        TrendingCard(
                            card = card,
                            rank = index + 1
                        ) { onOpenRepo(card.owner, card.repo) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityBanner() {
    val strings = LocalAppStrings.current
    val dark = LocalIsDarkTheme.current
    val isPreview = LocalInspectionMode.current
    val accentBg = if (dark) GreenDarkBg.copy(alpha = 0.72f) else GreenSoft.copy(alpha = 0.55f)
    val accentBorder = if (dark) GreenDarkFg.copy(alpha = 0.25f) else GreenVibrant.copy(alpha = 0.28f)
    val titleColor = if (dark) GreenDarkFg else Color(0xFF14532D)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        color = accentBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, accentBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BrandNavy)
                    .border(1.dp, accentBorder, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = R.drawable.img_security_shield_1798416505562,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholder = if (isPreview) painterResource(R.drawable.img_security_shield_1798416505562) else null,
                    error = if (isPreview) painterResource(R.drawable.img_security_shield_1798416505562) else null,
                    modifier = Modifier.size(56.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.securityTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = strings.securityBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
