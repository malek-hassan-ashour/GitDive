package com.gitdive.app.ui.screens.search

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.ErrorBox
import com.gitdive.app.ui.components.LoadingBox
import com.gitdive.app.ui.components.RepoCardItem
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.components.vmFactory

@Composable
fun SearchScreen(
    container: AppContainer,
    onOpenRepo: (String, String) -> Unit
) {
    val vm: SearchViewModel = viewModel(factory = vmFactory {
        SearchViewModel(container.repository, container.settings)
    })
    val strings = LocalAppStrings.current

    val query by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val appsOnly by vm.scopeAppsOnly.collectAsState()
    val recent by vm.recentSearches.collectAsState()
    val loadingMore by vm.loadingMore.collectAsState()

    val focusRequester = androidx.compose.runtime.remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(modifier = Modifier.fillMaxSize()) {

        OutlinedTextField(
            value = query,
            onValueChange = { vm.setQuery(it) },
            placeholder = { Text(strings.searchHint) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clickable { vm.setQuery("") }
                            .padding(4.dp)
                    )
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .focusRequester(focusRequester)
        )

        // Scope toggle
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScopeChip(
                label = strings.searchScopeAll,
                selected = !appsOnly,
                modifier = Modifier.weight(1f)
            ) { vm.setScope(false) }
            ScopeChip(
                label = strings.searchScopeApps,
                selected = appsOnly,
                modifier = Modifier.weight(1f)
            ) { vm.setScope(true) }
        }

        Spacer(Modifier.height(8.dp))

        when (val state = results) {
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
                        onPick = { vm.setQuery(it); vm.search(it, fresh = true) },
                        onClear = { vm.clearRecent() }
                    )
                }
            }
            is UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(error = state.error, onRetry = {
                vm.search(query, fresh = true)
            })
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = strings.noResults,
                        body = strings.emptySearchBody
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(state.data, key = { it.id }) { card ->
                            RepoCardItem(card = card) {
                                onOpenRepo(card.owner, card.repo)
                            }
                        }
                        if (loadingMore) {
                            item { LoadingBox(Modifier.height(80.dp)) }
                        } else if (state.data.size < vm.totalValue()) {
                            item {
                                Text(
                                    text = strings.loadMore,
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.loadMore() }
                                        .padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun SearchViewModel.totalValue(): Int = total.value

@Composable
private fun ScopeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun RecentSearches(
    recent: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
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
            Text(
                text = strings.clear,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable(onClick = onClear)
            )
        }
        Spacer(Modifier.height(10.dp))
        recent.reversed().forEach { entry ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clickable { onPick(entry) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(entry, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
