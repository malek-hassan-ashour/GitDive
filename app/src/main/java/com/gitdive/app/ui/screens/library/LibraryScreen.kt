package com.gitdive.app.ui.screens.library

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.APP_CATALOG
import com.gitdive.app.data.CatalogApp
import com.gitdive.app.data.EDITORIAL_COLLECTIONS
import com.gitdive.app.data.local.db.CollectionWithFavorites
import com.gitdive.app.data.local.db.FavoriteEntity
import com.gitdive.app.data.local.db.FollowEntity
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.Avatar
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.SectionHeader
import com.gitdive.app.ui.components.SourceBadge
import com.gitdive.app.ui.components.StateBadge
import com.gitdive.app.ui.components.categoryColor
import com.gitdive.app.ui.components.categoryLabel
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.AmberStar
import com.gitdive.app.util.Fmt

@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenDiscover: () -> Unit,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: LibraryViewModel = viewModel(factory = vmFactory {
        LibraryViewModel(container.library)
    })
    val favorites by vm.favorites.collectAsState()
    val collections by vm.collections.collectAsState()
    val follows by vm.follows.collectAsState()

    LibraryScreenContent(
        favorites = favorites,
        collections = collections,
        follows = follows,
        onOpenDiscover = onOpenDiscover,
        onOpenRepo = onOpenRepo,
        onCreateCollection = { name -> vm.createCollection(name) },
        onDeleteCollection = { id -> vm.deleteCollection(id) },
        onRemoveFromCollection = { colId, favId -> vm.removeFromCollection(colId, favId) },
        onUnfollow = { id -> vm.unfollow(id) }
    )
}

@Composable
fun LibraryScreenContent(
    favorites: List<FavoriteEntity>,
    collections: List<CollectionWithFavorites>,
    follows: List<FollowEntity>,
    onOpenDiscover: () -> Unit,
    onOpenRepo: (String, String) -> Unit,
    onCreateCollection: (String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onRemoveFromCollection: (String, String) -> Unit,
    onUnfollow: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var newColName by remember { mutableStateOf("") }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text(strings.newCollection, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newColName,
                    onValueChange = { newColName = it },
                    placeholder = { Text(strings.collectionNameHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_name_input")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newColName.isNotBlank()) {
                        onCreateCollection(newColName.trim())
                        newColName = ""
                        showCreateDialog = false
                    }
                }) { Text(strings.create) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_screen")
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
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
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = strings.libraryScreenTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
        ) {
            // --- saved favorites ---
            if (favorites.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Bookmarks,
                        title = strings.emptyLibrary,
                        body = strings.emptyLibraryBody,
                        ctaLabel = strings.emptyLibraryCta,
                        onCta = onOpenDiscover
                    )
                    Spacer(Modifier.height(4.dp))
                }
            } else {
                items(favorites, key = { it.id }) { fav ->
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        shape = RoundedCornerShape(16.dp),
                        onClick = { onOpenRepo(fav.owner, fav.repo) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(url = fav.avatar, size = 48)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = fav.display,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    SourceBadge(source = toSource(fav.source))
                                }
                                Text(
                                    text = "${fav.owner}/${fav.repo}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                StateBadge(state = toState(fav.state))
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = AmberStar,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = " ${Fmt.count(fav.stars.toLong())}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- custom user collections ---
            item {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = strings.collectionsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("add_collection_button")
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = strings.newCollection,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (collections.isEmpty()) {
                item {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = strings.emptyCollections,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(collections, key = { "col-${it.collection.id}" }) { col ->
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "${col.collection.name} (${col.favorites.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(onClick = { onDeleteCollection(col.collection.id) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = strings.remove,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            if (col.favorites.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(col.favorites, key = { "${col.collection.id}-${it.id}" }) { fav ->
                                        Surface(
                                            shape = RoundedCornerShape(11.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            onClick = { onOpenRepo(fav.owner, fav.repo) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                                            ) {
                                                Text(
                                                    fav.display,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                IconButton(
                                                    onClick = { onRemoveFromCollection(col.collection.id, fav.id) }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = strings.remove,
                                                        modifier = Modifier.size(15.dp)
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

            // --- follows ---
            item {
                Spacer(Modifier.height(10.dp))
                SectionHeader(
                    title = strings.followsTitle,
                    leadingIcon = Icons.Rounded.NotificationsActive,
                    iconTint = MaterialTheme.colorScheme.primary
                )
            }

            if (follows.isEmpty()) {
                item {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = strings.emptyFollows,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(follows, key = { "follow-${it.id}" }) { follow ->
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        onClick = { onOpenRepo(follow.owner, follow.repo) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = follow.display,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = follow.lastKnownTag?.let { "${follow.owner}/${follow.repo} • $it" }
                                        ?: "${follow.owner}/${follow.repo}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onUnfollow(follow.id) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = strings.remove,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            // --- GitDive editorial picks ---
            item {
                Spacer(Modifier.height(10.dp))
                SectionHeader(
                    title = strings.gitdivePicks,
                    leadingIcon = Icons.Rounded.AutoAwesome,
                    iconTint = MaterialTheme.colorScheme.primary
                )
            }

            EDITORIAL_COLLECTIONS.forEach { collection ->
                val entries = APP_CATALOG.filter { it.category in collection.categories }
                if (entries.isEmpty()) return@forEach
                val slug = collection.categories.first()
                item(key = "collection-${collection.slug}") {
                    CollectionRow(
                        title = categoryLabel(slug),
                        accent = categoryColor(slug),
                        entries = entries,
                        onOpen = onOpenRepo
                    )
                }
            }
        }
    }
}

private fun toState(name: String): ContentState = when (name) {
    "ready" -> ContentState.READY
    "release" -> ContentState.RELEASE
    "source" -> ContentState.SOURCE
    else -> ContentState.UNKNOWN
}

private fun toSource(name: String): RepoSource = when (name.lowercase()) {
    "fdroid" -> RepoSource.FDROID
    "izzyondroid" -> RepoSource.IZZYONDROID
    "codeberg" -> RepoSource.CODEBERG
    "forgejo" -> RepoSource.FORGEJO
    "gitea" -> RepoSource.GITEA
    "both" -> RepoSource.BOTH
    else -> RepoSource.GITHUB
}

@Composable
private fun CollectionRow(
    title: String,
    accent: androidx.compose.ui.graphics.Color,
    entries: List<CatalogApp>,
    onOpen: (String, String) -> Unit
) {
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(entries, key = { "${it.owner}/${it.repo}" }) { entry ->
                AppCard(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { onOpen(entry.owner, entry.repo) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = entry.display,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = entry.owner,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
