package com.devson.findev.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.devson.findev.data.FileRepository
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.model.IndexerState
import com.devson.findev.model.SearchMode
import com.devson.findev.ui.components.CategoryFilterRow
import com.devson.findev.ui.components.EmptyStateCard
import com.devson.findev.ui.components.FileListItem
import com.devson.findev.ui.components.StoragePermissionBanner
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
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
    onToggleIncludeHidden: (Boolean) -> Unit,
    onRefreshIndex: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onOpenFolder: (String) -> Unit
) {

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
            placeholder = { Text("Search ${indexerState.fileCount} indexed files...") },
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchMode.entries.forEach { mode ->
                FilterChip(
                    selected = searchMode == mode,
                    onClick = { onSearchModeChange(mode) },
                    label = { Text(mode.label) }
                )
            }
            FilterChip(
                selected = searchInPath,
                onClick = { onSearchInPathChange(!searchInPath) },
                label = { Text("Match Path") }
            )
            FilterChip(
                selected = indexerState.includeHidden,
                onClick = { onToggleIncludeHidden(!indexerState.includeHidden) },
                label = { Text("Hidden") }
            )
            IconButton(
                onClick = onRefreshIndex,
                enabled = !indexerState.isIndexing && hasStorageAccess
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh file index")
            }
        }

        CategoryFilterRow(
            selected = selectedCategory,
            onSelect = onCategoryChange
        )

        if (indexerState.isIndexing || isSearching) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            query.isBlank() -> {
                EmptyStateCard(
                    icon = Icons.Default.Search,
                    title = "Instant Native File Search",
                    subtitle = "Powered by C++ file_indexer (${indexerState.fileCount} items indexed). Type a filename, extension, or fuzzy pattern."
                )
            }
            results.isEmpty() && !isSearching -> {
                EmptyStateCard(
                    icon = Icons.Default.Search,
                    title = "No matching files",
                    subtitle = "Try switching between Tokens and Fuzzy search, or enable Match Path."
                )
            }
            else -> {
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
