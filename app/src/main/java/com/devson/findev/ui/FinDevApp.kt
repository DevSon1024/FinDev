package com.devson.findev.ui

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.devson.findev.data.FileRepository
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.ui.screens.BrowseScreen
import com.devson.findev.ui.screens.FaqScreen
import com.devson.findev.ui.screens.FileViewerScreen
import com.devson.findev.ui.screens.IndexerStatusScreen
import com.devson.findev.ui.screens.SearchScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ROUTE_FAQ = "faq"

enum class FinDevRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    Search("search", "Search", Icons.Filled.Search, Icons.Outlined.Search),
    Browse("browse", "Browse", Icons.Filled.Folder, Icons.Outlined.Folder),
    Indexer("indexer", "Indexer", Icons.Filled.Storage, Icons.Outlined.Storage)
}

@Composable
fun FinDevApp(
    repository: FileRepository,
    hasStorageAccess: Boolean,
    onRequestStorageAccess: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: FinDevRoute.Search.route
    val indexerState by repository.indexerState.collectAsState()
    val extensionStats by repository.extensionStats.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedFile by remember { mutableStateOf<FileItem?>(null) }
    var browsePath by remember {
        mutableStateOf(Environment.getExternalStorageDirectory().absolutePath)
    }
    var sortOrder by remember { mutableStateOf(repository.savedSortOrder) }

    var searchQuery by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(repository.savedSearchMode) }
    var searchInPath by remember { mutableStateOf(repository.savedSearchInPath) }
    var selectedCategory by remember { mutableStateOf(FileCategory.ALL) }
    var selectedExtensions by remember { mutableStateOf<Set<String>>(emptySet()) }
    var currentPage by remember { mutableIntStateOf(0) }
    var totalResultsCount by remember { mutableIntStateOf(0) }
    var searchResults by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(
        searchQuery,
        searchMode,
        searchInPath,
        selectedCategory,
        selectedExtensions,
        currentPage,
        indexerState.fileCount
    ) {
        if (searchQuery.isBlank() && selectedExtensions.isEmpty()) {
            searchResults = emptyList()
            totalResultsCount = 0
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(120)
        val pageResult = repository.search(
            query = searchQuery,
            mode = searchMode,
            searchInPath = searchInPath,
            category = selectedCategory,
            selectedExtensions = selectedExtensions,
            page = currentPage,
            pageSize = FileRepository.DEFAULT_PAGE_SIZE
        )
        searchResults = pageResult.items
        totalResultsCount = pageResult.totalCount
        isSearching = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                if (currentRoute != ROUTE_FAQ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .height(56.dp)
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FinDevRoute.entries.forEach { destination ->
                                val selected = currentRoute == destination.route
                                val pillBg by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    label = "navPillBg"
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    label = "navContentColor"
                                )

                                Surface(
                                    color = pillBg,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 72.dp, minHeight = 44.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .semantics { this.selected = selected }
                                        .clickable(role = Role.Tab) {
                                            navController.navigate(destination.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                            contentDescription = destination.label,
                                            tint = contentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = destination.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = contentColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = FinDevRoute.Search.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() }
            ) {
                composable(FinDevRoute.Search.route) {
                    SearchScreen(
                        indexerState = indexerState,
                        extensionStats = extensionStats,
                        hasStorageAccess = hasStorageAccess,
                        query = searchQuery,
                        searchMode = searchMode,
                        searchInPath = searchInPath,
                        selectedCategory = selectedCategory,
                        selectedExtensions = selectedExtensions,
                        results = searchResults,
                        totalResultsCount = totalResultsCount,
                        currentPage = currentPage,
                        pageSize = FileRepository.DEFAULT_PAGE_SIZE,
                        isSearching = isSearching,
                        onQueryChange = {
                            searchQuery = it
                            currentPage = 0
                        },
                        onSearchModeChange = { mode ->
                            searchMode = mode
                            repository.savedSearchMode = mode
                            currentPage = 0
                        },
                        onSearchInPathChange = { inPath ->
                            searchInPath = inPath
                            repository.savedSearchInPath = inPath
                            currentPage = 0
                        },
                        onCategoryChange = {
                            selectedCategory = it
                            currentPage = 0
                        },
                        onExtensionsChange = {
                            selectedExtensions = it
                            currentPage = 0
                        },
                        onPageChange = { currentPage = it },
                        onRequestStorageAccess = onRequestStorageAccess,
                        onRefreshIndex = {
                            scope.launch {
                                repository.rebuildIndex()
                            }
                        },
                        onOpenFile = { file -> selectedFile = file },
                        onOpenFolder = { folderPath ->
                            browsePath = folderPath
                            navController.navigate(FinDevRoute.Browse.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(FinDevRoute.Browse.route) {
                    BrowseScreen(
                        repository = repository,
                        indexerState = indexerState,
                        currentPath = browsePath,
                        sortOrder = sortOrder,
                        hasStorageAccess = hasStorageAccess,
                        onPathChange = { browsePath = it },
                        onSortOrderChange = { newOrder ->
                            sortOrder = newOrder
                            repository.savedSortOrder = newOrder
                        },
                        onRefreshIndex = {
                            scope.launch {
                                repository.rebuildIndex()
                            }
                        },
                        onRequestStorageAccess = onRequestStorageAccess,
                        onOpenFile = { file -> selectedFile = file }
                    )
                }
                composable(FinDevRoute.Indexer.route) {
                    IndexerStatusScreen(
                        indexerState = indexerState,
                        hasStorageAccess = hasStorageAccess,
                        onRequestStorageAccess = onRequestStorageAccess,
                        onToggleIncludeHidden = { includeHidden ->
                            scope.launch {
                                repository.rebuildIndex(includeHidden = includeHidden)
                            }
                        },
                        onRebuildIndex = {
                            scope.launch {
                                repository.rebuildIndex()
                            }
                        },
                        onOpenFaq = {
                            navController.navigate(ROUTE_FAQ) {
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(ROUTE_FAQ) {
                    FaqScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
            }
        }

        val openFile = selectedFile
        if (openFile != null) {
            BackHandler { selectedFile = null }
            FileViewerScreen(
                fileItem = openFile,
                repository = repository,
                onBack = { selectedFile = null }
            )
        }
    }
}
