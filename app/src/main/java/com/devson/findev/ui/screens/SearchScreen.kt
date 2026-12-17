package com.devson.findev.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
    totalResultsCount: Int,
    currentPage: Int,
    pageSize: Int,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchModeChange: (SearchMode) -> Unit,
    onSearchInPathChange: (Boolean) -> Unit,
    onCategoryChange: (FileCategory) -> Unit,
    onExtensionsChange: (Set<String>) -> Unit,
    onPageChange: (Int) -> Unit,
    onRequestStorageAccess: () -> Unit,
    onRefreshIndex: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onOpenFolder: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val formattedTotal = NumberFormat.getInstance().format(indexerState.fileCount)
    val totalPages = ((totalResultsCount + pageSize - 1) / pageSize).coerceAtLeast(1)
    var showExtensionPicker by remember { mutableStateOf(false) }

    LaunchedEffect(currentPage, results) {
        if (results.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        when {
                            indexerState.isIndexing -> "Indexing files..."
                            indexerState.fileCount == 0 -> "Tap refresh to index device files..."
                            else -> "Search Anything..."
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
                    .weight(1f)
                    .semantics { contentDescription = "Search files on device" }
            )

            FilledTonalIconButton(
                onClick = { if (hasStorageAccess) onRefreshIndex() },
                enabled = hasStorageAccess && !indexerState.isIndexing,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh file index"
                )
            }
        }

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
                                    "Tap the refresh button next to the search bar to scan device storage."
                                } else {
                                    "Powered by C++ file_indexer ($formattedTotal items indexed). Tap refresh to update or type a query."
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
                                val countLabel = NumberFormat.getInstance().format(totalResultsCount)
                                val pageSuffix = if (totalPages > 1) " • Page ${currentPage + 1} / $totalPages" else ""
                                Text(
                                    text = "$countLabel results$pageSuffix",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            bottom = if (totalPages > 1) 80.dp else 16.dp
                                        ),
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
                                    if (totalPages > 1) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                            shape = RoundedCornerShape(50),
                                            tonalElevation = 6.dp,
                                            shadowElevation = 8.dp,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            ),
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 14.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FilledTonalIconButton(
                                                    onClick = { if (currentPage > 0) onPageChange(currentPage - 1) },
                                                    enabled = currentPage > 0 && !isSearching,
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous page")
                                                }
                                                Text(
                                                    text = "Page ${currentPage + 1} / $totalPages",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                                FilledTonalIconButton(
                                                    onClick = { if (currentPage < totalPages - 1) onPageChange(currentPage + 1) },
                                                    enabled = currentPage < totalPages - 1 && !isSearching,
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.ChevronRight, contentDescription = "Next page")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    }
                }
            }

            UnifiedPullToCenterIndicator(
                pullDistanceFraction = 0f,
                isIndexing = indexerState.isIndexing,
                indexedCount = indexerState.indexedCount,
                containerHeight = containerHeight,
                modifier = Modifier.align(Alignment.TopCenter)
            )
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
