package com.gitdive.app.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.APP_CATALOG
import com.gitdive.app.data.EDITORIAL_COLLECTIONS
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.Avatar
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.StateBadge
import com.gitdive.app.ui.components.categoryLabel
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.util.Fmt

@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenDiscover: () -> Unit,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: com.gitdive.app.ui.screens.library.LibraryViewModel = viewModel(factory = vmFactory {
        LibraryViewModel(container.settings)
    })
    val favorites by vm.favorites.collectAsState()
    val strings = LocalAppStrings.current

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                text = strings.libraryScreenTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        // --- user's saved apps ---
        if (favorites.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.LibraryBooks,
                    title = strings.emptyLibrary,
                    body = strings.emptyLibraryBody,
                    ctaLabel = strings.emptyLibraryCta,
                    onCta = onOpenDiscover
                )
                Spacer(Modifier.height(8.dp))
            }
        } else {
            items(favorites, key = { it.id }) { fav ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clickable { onOpenRepo(fav.owner, fav.repo) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(url = fav.avatar, size = 46)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fav.display,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${fav.owner}/${fav.repo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            StateBadge(state = toState(fav.state))
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = androidx.compose.ui.graphics.Color(0xFFF59E0B),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = " ${Fmt.count(fav.stars.toLong())}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- GitDive editorial picks (curated catalog, real entries) ---
        item {
            Spacer(Modifier.height(10.dp))
            Text(
                text = strings.gitdivePicks,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        EDITORIAL_COLLECTIONS.forEach { collection ->
            val entries = APP_CATALOG.filter { it.category in collection.categories }
            if (entries.isEmpty()) return@forEach
            item(key = "collection-${collection.slug}") {
                CollectionRow(
                    title = categoryLabel(collection.categories.first()),
                    entries = entries,
                    onOpen = onOpenRepo
                )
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

@Composable
private fun CollectionRow(
    title: String,
    entries: List<com.gitdive.app.data.CatalogApp>,
    onOpen: (String, String) -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(entries, key = { "${it.owner}/${it.repo}" }) { entry ->
                Surface(
                    modifier = Modifier.clickable { onOpen(entry.owner, entry.repo) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
