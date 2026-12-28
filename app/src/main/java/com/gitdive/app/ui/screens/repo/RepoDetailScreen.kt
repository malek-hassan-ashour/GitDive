package com.gitdive.app.ui.screens.repo

import android.content.Intent
import android.net.Uri
import android.text.method.LinkMovementMethod
import android.widget.TextView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.local.db.CollectionWithFavorites
import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.data.model.ReleaseFull
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.ui.AppStrings
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.Avatar
import com.gitdive.app.ui.components.BackButton
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.SectionHeader
import com.gitdive.app.ui.components.SourceBadge
import com.gitdive.app.ui.components.StateBadge
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.appCardBorder
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.AmberStar
import com.gitdive.app.ui.theme.Green
import com.gitdive.app.ui.theme.GreenDarkBg
import com.gitdive.app.ui.theme.GreenDarkFg
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.ui.theme.GreenVibrant
import com.gitdive.app.ui.theme.JetBrainsMonoFontFamily
import com.gitdive.app.ui.theme.LocalIsDarkTheme
import com.gitdive.app.util.Fmt
import io.noties.markwon.Markwon
import io.noties.markwon.image.coil.CoilImagesPlugin
import kotlinx.coroutines.launch

@Composable
fun RepoDetailScreen(
    container: AppContainer,
    owner: String,
    repo: String,
    onBack: () -> Unit
) {
    val vm: RepoDetailViewModel = viewModel(key = "$owner/$repo", factory = vmFactory {
        RepoDetailViewModel(container.repository, container.library, owner, repo)
    })
    val state by vm.detail.collectAsState()
    val favorite by vm.isFavorite.collectAsState()
    val following by vm.isFollowing.collectAsState()
    val collections by vm.collections.collectAsState()
    val selectedCollectionIds by vm.selectedCollectionIds.collectAsState()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    RepoDetailScreenContent(
        owner = owner,
        repo = repo,
        state = state,
        isFavorite = favorite,
        isFollowing = following,
        collections = collections,
        selectedCollectionIds = selectedCollectionIds,
        onBack = onBack,
        onRetry = { vm.load() },
        onToggleFavorite = {
            vm.toggleFavorite(
                onAdded = { Toast.makeText(context, strings.actionSaved, Toast.LENGTH_SHORT).show() },
                onRemoved = { }
            )
        },
        onToggleFollow = { vm.toggleFollow() },
        onToggleCollection = { colId, included -> vm.toggleCollectionMembership(colId, included) },
        onCreateCollection = { name -> vm.createCollectionAndAdd(name) },
        onDownloadAsset = { assetName, size, contentType, url, source, sha256, pkgId ->
            scope.launch {
                container.downloads.enqueue(
                    owner = owner,
                    repo = repo,
                    assetName = assetName,
                    size = size,
                    contentType = contentType,
                    url = url,
                    source = source,
                    expectedSha256 = sha256,
                    expectedPackageId = pkgId
                )
                Toast.makeText(context, strings.downloadStarted, Toast.LENGTH_SHORT).show()
            }
        }
    )
}

@Composable
fun RepoDetailScreenContent(
    owner: String,
    repo: String,
    state: UiState<RepoDetail>,
    isFavorite: Boolean,
    isFollowing: Boolean,
    collections: List<CollectionWithFavorites>,
    selectedCollectionIds: Set<String>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleCollection: (String, Boolean) -> Unit,
    onCreateCollection: (String) -> Unit,
    onDownloadAsset: (
        assetName: String,
        size: Long,
        contentType: String,
        url: String,
        source: String,
        sha256: String?,
        expectedPackageId: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var showCollectionsDialog by remember { mutableStateOf(false) }

    if (showCollectionsDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCollectionsDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text(strings.addToCollection, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    collections.forEach { col ->
                        val checked = col.collection.id in selectedCollectionIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleCollection(col.collection.id, !checked) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleCollection(col.collection.id, it) }
                            )
                            Text(col.collection.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text(strings.collectionNameHint) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onCreateCollection(newName.trim())
                                newName = ""
                            }
                        }
                    ) { Text(strings.newCollection) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollectionsDialog = false }) { Text(strings.open) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("repo_detail_screen")
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack = onBack)
                Text(
                    text = "$owner/$repo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                IconButton(
                    onClick = onToggleFollow,
                    modifier = Modifier.testTag("follow_button")
                ) {
                    Icon(
                        imageVector = if (isFollowing) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                        contentDescription = if (isFollowing) strings.actionFollowing else strings.actionFollow,
                        tint = if (isFollowing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = { showCollectionsDialog = true },
                    modifier = Modifier.testTag("collection_assign_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = strings.addToCollection,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("favorite_button")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) strings.actionSaved else strings.actionSave,
                        tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

        when (state) {
            is UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(error = state.error, onRetry = onRetry)
            is UiState.Success -> DetailBody(
                detail = state.data,
                strings = strings,
                onDownloadAsset = onDownloadAsset
            )
        }
    }
}

@Composable
private fun DetailBody(
    detail: RepoDetail,
    strings: AppStrings,
    onDownloadAsset: (String, Long, String, String, String, String?, String?) -> Unit
) {
    val card = detail.card
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item(key = "header") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(url = card.avatar, size = 68)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.display,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = card.fullName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SourceBadge(source = card.source)
                                    StateBadge(state = card.contentState)
                                }
                            }
                        }

                        if (!card.license.isNullOrBlank() || !card.language.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                card.license?.let {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                card.language?.let {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    ) {
                                        Text(
                                            text = it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (card.description.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = card.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // Compact metric strip
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = appCardBorder(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatPill(
                                    icon = Icons.Rounded.Star,
                                    tint = AmberStar,
                                    value = Fmt.count(card.stars.toLong())
                                )
                                StatPill(
                                    icon = Icons.Rounded.ForkRight,
                                    tint = MaterialTheme.colorScheme.primary,
                                    value = Fmt.count(card.forks.toLong())
                                )
                                StatPill(
                                    icon = Icons.Rounded.BugReport,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    value = Fmt.count(card.openIssues.toLong())
                                )
                                if (card.pushedAt.isNotBlank()) {
                                    StatPill(
                                        icon = Icons.Rounded.CalendarToday,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        value = strings.relative(card.pushedAt)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val apk = card.release?.apk
                            if (apk != null) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("download_latest_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    onClick = {
                                        onDownloadAsset(
                                            apk.name,
                                            apk.size,
                                            "application/vnd.android.package-archive",
                                            apk.url,
                                            card.source.name.lowercase(),
                                            apk.sha256,
                                            card.fdroidPackage
                                        )
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.actionDownloadLatest,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .then(if (apk == null) Modifier.weight(1f) else Modifier)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = appCardBorder(alpha = 0.6f),
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(card.htmlUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.actionOpenGithub,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- F-Droid package metadata card ---
        detail.fdroidInfo?.let { fdroid ->
            item(key = "fdroid-card") {
                FDroidCard(
                    info = fdroid,
                    strings = strings,
                    onDownload = {
                        onDownloadAsset(
                            fdroid.apkName.substringAfterLast('/'),
                            fdroid.sizeBytes,
                            "application/vnd.android.package-archive",
                            fdroid.downloadUrl,
                            "fdroid",
                            fdroid.sha256,
                            fdroid.packageName
                        )
                    }
                )
            }
        }

        if (card.topics.isNotEmpty()) {
            item(key = "topics") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(card.topics.size) { index ->
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            )
                        ) {
                            Text(
                                text = "#${card.topics[index]}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (detail.releases.isNotEmpty()) {
            item(key = "releases-title") {
                SectionHeader(
                    title = strings.releases,
                    leadingIcon = Icons.Rounded.NewReleases,
                    iconTint = MaterialTheme.colorScheme.primary
                )
            }
            items(detail.releases, key = { "release-${it.id}" }) { release ->
                ReleaseItem(
                    release = release,
                    expectedPackageId = card.fdroidPackage,
                    strings = strings,
                    onDownloadAsset = onDownloadAsset
                )
            }
        }

        if (!detail.readme.isNullOrBlank()) {
            item(key = "readme-title") {
                Spacer(Modifier.height(6.dp))
                SectionHeader(
                    title = strings.readme,
                    leadingIcon = Icons.Rounded.Description,
                    iconTint = MaterialTheme.colorScheme.primary
                )
            }
            item(key = "readme") {
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    MarkdownBlock(markdown = detail.readme)
                }
            }
        }
    }
}

@Composable
private fun FDroidCard(
    info: FDroidPackageInfo,
    strings: AppStrings,
    onDownload: () -> Unit
) {
    val dark = LocalIsDarkTheme.current
    val bg = if (dark) GreenDarkBg.copy(alpha = 0.65f) else GreenSoft.copy(alpha = 0.45f)
    val accent = if (dark) GreenDarkFg else Green
    val border = if (dark) GreenDarkFg.copy(alpha = 0.28f) else GreenVibrant.copy(alpha = 0.30f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("fdroid_info_card"),
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.fdroidSectionTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = info.packageName,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val sizeLabel = if (info.sizeBytes > 0) Fmt.size(info.sizeBytes) else strings.fdroidUnknownSize
            Text(
                text = "${strings.fdroidVersion}: ${info.versionName} (${info.versionCode}) • ${strings.fdroidSize}: $sizeLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            if (!info.sha256.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.55f else 0.75f),
                    border = BorderStroke(1.dp, border.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "${strings.sha256Label}: ${info.sha256.take(24)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("fdroid_download_button"),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF166534),
                onClick = onDownload
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = strings.actionDownloadFDroid,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StatPill(icon: ImageVector, tint: Color, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun ReleaseItem(
    release: ReleaseFull,
    expectedPackageId: String?,
    strings: AppStrings,
    onDownloadAsset: (String, Long, String, String, String, String?, String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = release.tag,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold
                        )
                        if (release.prerelease) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = strings.prerelease,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${Fmt.date(release.publishedAt)} • ${release.assets.size} ${strings.assets}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(Modifier.height(6.dp))
                    release.assets.forEach { asset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onDownloadAsset(
                                        asset.name,
                                        asset.size,
                                        asset.contentType,
                                        asset.url,
                                        "github",
                                        asset.sha256,
                                        expectedPackageId
                                    )
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Fmt.size(asset.size)} • ${Fmt.count(asset.downloads.toLong())} ${strings.downloadsLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownBlock(markdown: String) {
    val context = LocalContext.current
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    val markwon = remember {
        Markwon.builder(context)
            .usePlugin(CoilImagesPlugin.create(context))
            .build()
    }

    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        factory = { ctx ->
            TextView(ctx).apply {
                textSize = 14f
                setLineSpacing(0f, 1.3f)
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { tv ->
            tv.setTextColor(textColor)
            tv.setLinkTextColor(linkColor)
            if (tv.tag != markdown) {
                tv.tag = markdown
                markwon.setMarkdown(tv, markdown.take(60_000))
            }
        }
    )
}
