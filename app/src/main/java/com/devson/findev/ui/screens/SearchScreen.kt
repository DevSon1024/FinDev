package com.devson.findev.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.devson.findev.model.ExtensionStat
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.model.IndexerState
import com.devson.findev.model.SearchMode
import com.devson.findev.ui.components.EmptyStateCard
import com.devson.findev.ui.components.ExpressiveCategoryDock
import com.devson.findev.ui.components.ExpressiveSearchModeBar
import com.devson.findev.ui.components.ExtensionPickerBottomSheet
import com.devson.findev.ui.components.FileListItem
import com.devson.findev.ui.components.StoragePermissionBanner
import com.devson.findev.ui.components.UnifiedPullToCenterIndicator
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    indexerState: IndexerState,
    extensionStats: List<ExtensionStat>,
    hasStorageAccess: Boolean,
    query: String,
    searchMode: SearchMode,
    searchInPath: Boolean,
    selectedCategory: FileCategory,
    selectedExtensions: Set<String>,
    results: List<FileItem>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchModeChange: (SearchMode) -> Unit,
    onSearchInPathChange: (Boolean) -> Unit,
    onCategoryChange: (FileCategory) -> Unit,
    onExtensionsChange: (Set<String>) -> Unit,
    onRequestStorageAccess: () -> Unit,
    onRefreshIndex: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onOpenFolder: (String) -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()
    val formattedTotal = NumberFormat.getInstance().format(indexerState.fileCount)
    var showExtensionPicker by remember { mutableStateOf(false) }
    val contentAlpha by animateFloatAsState(
        targetValue = if (indexerState.isIndexing) 0f else 1f,
        label = "searchContentAlpha"
    )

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
                    when {
                        indexerState.isIndexing -> "Indexing files..."
                        indexerState.fileCount == 0 -> "Pull down to index device files..."
                        else -> "Search $formattedTotal indexed files..."
                    }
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
            selectedExtensions = selectedExtensions,
            onSearchModeChange = onSearchModeChange,
            onSearchInPathChange = onSearchInPathChange,
            onOpenExtensionPicker = { showExtensionPicker = true },
            onClearExtensions = { onExtensionsChange(emptySet()) }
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

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerHeight = maxHeight
            PullToRefreshBox(
                isRefreshing = indexerState.isIndexing,
                onRefresh = { if (hasStorageAccess) onRefreshIndex() },
                state = pullToRefreshState,
                indicator = {
                    UnifiedPullToCenterIndicator(
                        pullDistanceFraction = pullToRefreshState.distanceFraction,
                        isIndexing = indexerState.isIndexing,
                        indexedCount = indexerState.indexedCount,
                        containerHeight = containerHeight,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = contentAlpha }
                ) {
                    when {
                        query.isBlank() && selectedExtensions.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyStateCard(
                                    icon = Icons.Default.Search,
                                    title = "Instant Native File Search",
                                    subtitle = if (indexerState.fileCount == 0) {
                                        "Pull down to scan device storage, or rebuild from the Indexer tab."
                                    } else {
                                        "Powered by C++ file_indexer ($formattedTotal items indexed). Pull down to refresh or type a query."
                                    }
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
                }
            }
        }
    }

    if (showExtensionPicker) {
        ExtensionPickerBottomSheet(
            extensionStats = extensionStats,
            selectedExtensions = selectedExtensions,
            onDismiss = { showExtensionPicker = false },
            onApply = { onExtensionsChange(it) }
        )
    }
}
