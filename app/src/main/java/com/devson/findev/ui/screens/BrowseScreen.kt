package com.devson.findev.ui.screens

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devson.findev.data.FileRepository
import com.devson.findev.model.FileItem
import com.devson.findev.model.IndexerState
import com.devson.findev.model.SortOrder
import com.devson.findev.ui.components.EmptyStateCard
import com.devson.findev.ui.components.FileListItem
import com.devson.findev.ui.components.StoragePermissionBanner
import com.devson.findev.ui.components.UnifiedPullToCenterIndicator
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    repository: FileRepository,
    indexerState: IndexerState,
    currentPath: String,
    sortOrder: SortOrder,
    hasStorageAccess: Boolean,
    onPathChange: (String) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onRefreshIndex: () -> Unit,
    onRequestStorageAccess: () -> Unit,
    onOpenFile: (FileItem) -> Unit
) {
    val rootPath = remember { Environment.getExternalStorageDirectory().absolutePath }
    var items by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()
    val contentAlpha by animateFloatAsState(
        targetValue = if (indexerState.isIndexing) 0f else 1f,
        label = "browseContentAlpha"
    )

    val canNavigateUp = currentPath != rootPath && File(currentPath).parent != null

    BackHandler(enabled = canNavigateUp) {
        File(currentPath).parent?.let { onPathChange(it) }
    }

    LaunchedEffect(currentPath, indexerState.includeHidden, sortOrder, hasStorageAccess, indexerState.fileCount) {
        isLoading = true
        items = repository.listDirectory(
            path = currentPath,
            showHidden = indexerState.includeHidden,
            sortOrder = sortOrder
        )
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        if (!hasStorageAccess) {
            StoragePermissionBanner(onGrantClick = onRequestStorageAccess)
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canNavigateUp) {
                IconButton(onClick = { File(currentPath).parent?.let(onPathChange) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go to parent folder")
                }
            }
            Text(
                text = if (currentPath == rootPath) "Internal Storage" else File(currentPath).name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { sortMenuExpanded = true }) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort files")
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    SortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text("Sort by ${order.label}") },
                            onClick = {
                                onSortOrderChange(order)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Root" to rootPath,
                "Download" to "$rootPath/Download",
                "Documents" to "$rootPath/Documents",
                "Pictures" to "$rootPath/Pictures",
                "Music" to "$rootPath/Music",
                "Movies" to "$rootPath/Movies"
            ).forEach { (label, target) ->
                if (File(target).exists()) {
                    AssistChip(
                        onClick = { onPathChange(target) },
                        label = { Text(label) }
                    )
                }
            }
        }

        Text(
            text = currentPath,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 4.dp)
        )

        if (isLoading && !indexerState.isIndexing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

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
                        !isLoading && items.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyStateCard(
                                    icon = Icons.Default.FolderOpen,
                                    title = "Empty Folder",
                                    subtitle = "No visible items in this directory."
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(items, key = { it.path }) { item ->
                                    FileListItem(
                                        item = item,
                                        showPath = false,
                                        onClick = {
                                            if (item.isDirectory) onPathChange(item.path)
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
