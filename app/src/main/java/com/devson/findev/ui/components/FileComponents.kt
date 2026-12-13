package com.devson.findev.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devson.findev.model.ExtensionStat
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.model.SearchMode
import com.devson.findev.util.FileUtils
import java.text.NumberFormat

@Composable
fun fileCategoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.ALL -> Icons.Filled.Apps
    FileCategory.FOLDER -> Icons.Filled.Folder
    FileCategory.DOCUMENT -> Icons.Filled.Description
    FileCategory.IMAGE -> Icons.Filled.Image
    FileCategory.AUDIO -> Icons.Filled.AudioFile
    FileCategory.VIDEO -> Icons.Filled.VideoFile
    FileCategory.CODE -> Icons.Filled.Code
    FileCategory.ARCHIVE -> Icons.Filled.FolderZip
    FileCategory.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
}

@Composable
fun fileCategoryTint(category: FileCategory): Color = when (category) {
    FileCategory.ALL -> MaterialTheme.colorScheme.primary
    FileCategory.FOLDER -> MaterialTheme.colorScheme.primary
    FileCategory.DOCUMENT -> MaterialTheme.colorScheme.tertiary
    FileCategory.IMAGE -> MaterialTheme.colorScheme.secondary
    FileCategory.AUDIO -> MaterialTheme.colorScheme.primary
    FileCategory.VIDEO -> MaterialTheme.colorScheme.tertiary
    FileCategory.CODE -> MaterialTheme.colorScheme.secondary
    FileCategory.ARCHIVE -> MaterialTheme.colorScheme.error
    FileCategory.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun FileListItem(
    item: FileItem,
    showPath: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sizeOrType = if (item.isDirectory) "Folder" else FileUtils.formatBytes(item.size)
    val dateStr = FileUtils.formatDate(item.modified)
    val subtitle = buildString {
        append(sizeOrType)
        if (dateStr.isNotEmpty()) append(" • $dateStr")
        if (showPath) append("\n${item.path}")
    }
    val accessibilityDesc = "${if (item.isDirectory) "Folder" else "File"} ${item.name}, $sizeOrType"

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityDesc
            }
            .clickable(onClick = onClick)
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                FileTypeIcon(file = item)
            },
            headlineContent = {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (showPath) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UnifiedPullToCenterIndicator(
    pullDistanceFraction: Float,
    isIndexing: Boolean,
    indexedCount: Int,
    containerHeight: Dp,
    modifier: Modifier = Modifier
) {
    val clampedPull = pullDistanceFraction.coerceIn(0f, 1.2f)
    if (!isIndexing && clampedPull <= 0.01f) return

    val targetOffsetY = if (isIndexing) {
        ((containerHeight / 2) - 64.dp).coerceAtLeast(16.dp)
    } else {
        (clampedPull * 56f).dp
    }

    val animatedOffsetY by animateDpAsState(
        targetValue = targetOffsetY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pullToCenterOffset"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isIndexing) 1f else clampedPull.coerceIn(0.35f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pullToCenterScale"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = if (isIndexing) 1f else clampedPull.coerceIn(0f, 1f),
        label = "pullToCenterAlpha"
    )

    Column(
        modifier = modifier
            .offset(y = animatedOffsetY)
            .graphicsLayer {
                alpha = animatedAlpha
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ContainedLoadingIndicator(
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                }
        )
        AnimatedVisibility(
            visible = isIndexing,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Text(
                    text = "Indexing files...",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${NumberFormat.getInstance().format(indexedCount)} files scanned",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun ExpressiveSearchModeBar(
    searchMode: SearchMode,
    searchInPath: Boolean,
    selectedExtensions: Set<String>,
    onSearchModeChange: (SearchMode) -> Unit,
    onSearchInPathChange: (Boolean) -> Unit,
    onOpenExtensionPicker: () -> Unit,
    onClearExtensions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.weight(1f)
        ) {
            SearchMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = searchMode == mode,
                    onClick = { onSearchModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = SearchMode.entries.size
                    ),
                    label = {
                        Text(
                            text = mode.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        val pathBg by animateColorAsState(
            targetValue = if (searchInPath) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "matchPathBg"
        )
        val pathContent by animateColorAsState(
            targetValue = if (searchInPath) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "matchPathContent"
        )

        Surface(
            color = pathBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .clip(RoundedCornerShape(16.dp))
                .semantics {
                    selected = searchInPath
                    contentDescription = "Match full file path"
                }
                .clickable(role = Role.Switch) { onSearchInPathChange(!searchInPath) }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Route,
                    contentDescription = null,
                    tint = pathContent,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Path",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (searchInPath) FontWeight.SemiBold else FontWeight.Medium,
                    color = pathContent
                )
            }
        }

        val hasExtFilter = selectedExtensions.isNotEmpty()
        val extBg by animateColorAsState(
            targetValue = if (hasExtFilter) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "extPillBg"
        )
        val extContent by animateColorAsState(
            targetValue = if (hasExtFilter) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "extPillContent"
        )
        val extLabel = when (selectedExtensions.size) {
            0 -> ".ext"
            1 -> ".${selectedExtensions.first()}"
            else -> "${selectedExtensions.size} ext"
        }

        Surface(
            color = extBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .clip(RoundedCornerShape(16.dp))
                .semantics {
                    selected = hasExtFilter
                    contentDescription = "Filter by file extension"
                }
                .clickable(role = Role.Button, onClick = onOpenExtensionPicker)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Extension,
                    contentDescription = null,
                    tint = extContent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = extLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (hasExtFilter) FontWeight.SemiBold else FontWeight.Medium,
                    color = extContent,
                    maxLines = 1
                )
                if (hasExtFilter) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear extension filter",
                        tint = extContent,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(role = Role.Button, onClick = onClearExtensions)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExtensionPickerBottomSheet(
    extensionStats: List<ExtensionStat>,
    selectedExtensions: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterQuery by remember { mutableStateOf("") }
    var draftSelection by remember(selectedExtensions) { mutableStateOf(selectedExtensions) }
    val isDark = isSystemInDarkTheme()

    val filteredStats = remember(extensionStats, filterQuery) {
        val q = filterQuery.trim().lowercase().removePrefix(".")
        if (q.isEmpty()) extensionStats
        else extensionStats.filter { it.extension.contains(q) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Filter by Extension",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Search extensions (e.g. mk, pdf, kt)...") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButtonFilterClear { filterQuery = "" }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (filteredStats.isEmpty()) {
                Text(
                    text = if (extensionStats.isEmpty()) {
                        "No indexed extensions yet. Pull down to scan device storage first."
                    } else {
                        "No extensions match \"$filterQuery\""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredStats.forEach { stat ->
                        val isSelected = stat.extension in draftSelection
                        val spec = getFileIconSpec(stat.extension, isDirectory = false)
                        val dotColor = if (isDark) spec.darkFg else spec.lightFg
                        val chipBg by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            label = "extChipBg"
                        )
                        val chipFg by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            label = "extChipFg"
                        )

                        Surface(
                            color = chipBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .semantics { this.selected = isSelected }
                                .clickable(role = Role.Checkbox) {
                                    draftSelection = if (isSelected) {
                                        draftSelection - stat.extension
                                    } else {
                                        draftSelection + stat.extension
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(dotColor, CircleShape)
                                )
                                Text(
                                    text = ".${stat.extension} · ${NumberFormat.getInstance().format(stat.count)}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = chipFg
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { draftSelection = emptySet() },
                    enabled = draftSelection.isNotEmpty()
                ) {
                    Text("Clear")
                }
                Button(
                    onClick = {
                        onApply(draftSelection)
                        onDismiss()
                    }
                ) {
                    Text(
                        if (draftSelection.isEmpty()) "Apply"
                        else "Apply (${draftSelection.size})"
                    )
                }
            }
        }
    }
}

@Composable
private fun IconButtonFilterClear(onClick: () -> Unit) {
    Surface(
        color = Color.Transparent,
        shape = CircleShape,
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Clear extension filter",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ExpressiveCategoryDock(
    selected: FileCategory,
    onSelect: (FileCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileCategory.entries.forEach { category ->
                val isSelected = selected == category
                val pillColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "categoryPillBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "categoryPillContent"
                )

                Surface(
                    color = pillColor,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .semantics {
                            this.selected = isSelected
                            contentDescription = "Filter by ${category.label}"
                        }
                        .clickable(role = Role.Tab) { onSelect(category) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = fileCategoryIcon(category),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StoragePermissionBanner(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "All Files Access Required",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "FinDev uses native C++ indexing to search all folders on your device. Grant storage access to index and open files.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(onClick = onGrantClick) {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Grant Storage Access")
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(18.dp)
                    .size(36.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
