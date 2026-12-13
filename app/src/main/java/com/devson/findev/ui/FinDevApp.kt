package com.devson.findev.ui

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
    var searchResults by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(
        searchQuery,
        searchMode,
        searchInPath,
        selectedCategory,
        selectedExtensions,
        indexerState.fileCount
    ) {
        if (searchQuery.isBlank() && selectedExtensions.isEmpty()) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(120)
        searchResults = repository.search(
            query = searchQuery,
            mode = searchMode,
            searchInPath = searchInPath,
            category = selectedCategory,
            selectedExtensions = selectedExtensions
        )
        isSearching = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                if (currentRoute != ROUTE_FAQ) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 3.dp
                    ) {
                        FinDevRoute.entries.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = destination.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = destination.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            )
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
                        isSearching = isSearching,
                        onQueryChange = { searchQuery = it },
                        onSearchModeChange = { mode ->
                            searchMode = mode
                            repository.savedSearchMode = mode
                        },
                        onSearchInPathChange = { inPath ->
                            searchInPath = inPath
                            repository.savedSearchInPath = inPath
                        },
                        onCategoryChange = { selectedCategory = it },
                        onExtensionsChange = { selectedExtensions = it },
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
