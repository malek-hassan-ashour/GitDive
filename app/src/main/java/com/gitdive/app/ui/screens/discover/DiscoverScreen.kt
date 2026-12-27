package com.gitdive.app.ui.screens.discover

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.CATEGORIES
import com.gitdive.app.data.CategoryType
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.RepoCardItem
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.categoryColor
import com.gitdive.app.ui.components.categoryIcon
import com.gitdive.app.ui.components.categoryLabel
import com.gitdive.app.ui.components.vmFactory

@Composable
fun DiscoverScreen(
    container: AppContainer,
    initialCategory: String?,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: DiscoverViewModel = viewModel(factory = vmFactory { DiscoverViewModel(container.repository) })
    val items by vm.items.collectAsState()
    val strings = LocalAppStrings.current

    var selectedSlug by remember { mutableStateOf(initialCategory ?: "android") }
    var type by remember { mutableStateOf(CategoryType.APPS) }

    LaunchedEffect(selectedSlug, type) {
        vm.load(selectedSlug, type)
    }

    Column(modifier = Modifier.fillMaxSize()) {

        Text(
            text = strings.discoverScreenTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        // Content type filter
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TypeChip(
                label = strings.searchScopeApps,
                selected = type == CategoryType.APPS,
                modifier = Modifier.weight(1f)
            ) { type = CategoryType.APPS }
            TypeChip(
                label = strings.searchScopeProjects,
                selected = type == CategoryType.PROJECTS,
                modifier = Modifier.weight(1f)
            ) { type = CategoryType.PROJECTS }
            TypeChip(
                label = strings.searchScopeAll,
                selected = type == CategoryType.ALL,
                modifier = Modifier.weight(1f)
            ) { type = CategoryType.ALL }
        }

        Spacer(Modifier.height(10.dp))

        // Category chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CATEGORIES, key = { it.slug }) { category ->
                val selected = category.slug == selectedSlug
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    tonalElevation = if (selected) 0.dp else 1.dp,
                    modifier = Modifier.clickable { selectedSlug = category.slug }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = categoryIcon(category.slug),
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary
                            else categoryColor(category.slug),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = categoryLabel(category.slug),
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        when (val state = items) {
            is UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(error = state.error, onRetry = { vm.retry() })
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    ErrorBox(
                        error = com.gitdive.app.data.model.AppException.Generic(),
                        onRetry = { vm.retry() }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 0.dp)
                    ) {
                        items(state.data, key = { it.id }) { card ->
                            RepoCardItem(card = card) {
                                onOpenRepo(card.owner, card.repo)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
