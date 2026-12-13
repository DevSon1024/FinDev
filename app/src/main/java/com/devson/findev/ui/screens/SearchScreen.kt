package com.devson.findev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.model.IndexerState
import com.devson.findev.model.SearchMode
import com.devson.findev.ui.components.EmptyStateCard
import com.devson.findev.ui.components.ExpressiveCategoryDock
import com.devson.findev.ui.components.ExpressiveIndexingOverlay
import com.devson.findev.ui.components.ExpressiveRefreshingBanner
import com.devson.findev.ui.components.ExpressiveSearchModeBar
import com.devson.findev.ui.components.FileListItem
import com.devson.findev.ui.components.StoragePermissionBanner
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    indexerState: IndexerState,
    hasStorageAccess: Boolean,
    query: String,
    searchMode: SearchMode,
    searchInPath: Boolean,
    selectedCategory: FileCategory,
    results: List<FileItem>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchModeChange: (SearchMode) -> Unit,
    onSearchInPathChange: (Boolean) -> Unit,
    onCategoryChange: (FileCategory) -> Unit,
    onRequestStorageAccess: () -> Unit,
    onRefreshIndex: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onOpenFolder: (String) -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()
    val formattedTotal = NumberFormat.getInstance().format(indexerState.fileCount)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        if (!hasStorageAccess) {
            StoragePermissionBanner(onGrantClick = onRequestStorageAccess)
            Spacer(modifier = Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    if (indexerState.isIndexing) "Indexing files..."
                    else "Search $formattedTotal indexed files..."
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search icon")
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Search files on device" }
        )

        Spacer(modifier = Modifier.height(10.dp))

        ExpressiveSearchModeBar(
            searchMode = searchMode,
            searchInPath = searchInPath,
            onSearchModeChange = onSearchModeChange,
            onSearchInPathChange = onSearchInPathChange
        )

        Spacer(modifier = Modifier.height(10.dp))

        ExpressiveCategoryDock(
            selected = selectedCategory,
            onSelect = onCategoryChange
        )

        if (isSearching && !indexerState.isIndexing) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(8.dp))

        PullToRefreshBox(
            isRefreshing = indexerState.isIndexing,
            onRefresh = { if (hasStorageAccess) onRefreshIndex() },
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullToRefreshState,
                    isRefreshing = indexerState.isIndexing,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                indexerState.isIndexing && results.isEmpty() -> {
                    ExpressiveIndexingOverlay(indexedCount = indexerState.indexedCount)
                }
                query.isBlank() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Default.Search,
                            title = "Instant Native File Search",
                            subtitle = "Powered by C++ file_indexer ($formattedTotal items indexed). Pull down to refresh or type a query."
                        )
                    }
                }
                results.isEmpty() && !isSearching -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Default.Search,
                            title = "No matching files",
                            subtitle = "Try switching between Tokens and Fuzzy search, or enable Path matching."
                        )
                    }
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = "${results.size} results",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(results, key = { it.path }) { item ->
                                FileListItem(
                                    item = item,
                                    showPath = true,
                                    onClick = {
                                        if (item.isDirectory) onOpenFolder(item.path)
                                        else onOpenFile(item)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (indexerState.isIndexing && results.isNotEmpty()) {
                ExpressiveRefreshingBanner(
                    indexedCount = indexerState.indexedCount,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}
