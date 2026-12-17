package com.devson.findev.features.apkanalyzer.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devson.findev.features.apkanalyzer.domain.model.ApkAnalysisResult
import com.devson.findev.features.apkanalyzer.domain.model.ApkComponentType
import com.devson.findev.features.apkanalyzer.domain.model.ApkPermissionCategory
import com.devson.findev.features.apkanalyzer.domain.model.SecuritySeverity
import com.devson.findev.features.apkanalyzer.ui.components.ApkComponentsTab
import com.devson.findev.features.apkanalyzer.ui.components.ApkFilesTab
import com.devson.findev.features.apkanalyzer.ui.components.ApkManifestTab
import com.devson.findev.features.apkanalyzer.ui.components.ApkOverviewTab
import com.devson.findev.features.apkanalyzer.ui.components.ApkPermissionsTab
import com.devson.findev.features.apkanalyzer.ui.components.ApkSecurityTab
import com.devson.findev.features.apkanalyzer.ui.components.ApkSignatureTab
import com.devson.findev.util.FileUtils

private enum class ApkDetailTab(val title: String) {
    OVERVIEW("Overview"),
    PERMISSIONS("Permissions"),
    COMPONENTS("Components"),
    SIGNATURE("Signature"),
    SECURITY("Security"),
    FILES("Files"),
    MANIFEST("Manifest")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkDetailsScreen(
    result: ApkAnalysisResult,
    onBack: () -> Unit,
    onExportJson: () -> Unit,
    onOpenExternal: () -> Unit
) {
    var selectedTabIndex by remember(result.metadata.fileName) { mutableIntStateOf(0) }
    var permissionQuery by remember { mutableStateOf("") }
    var selectedPermissionCategory by remember { mutableStateOf<ApkPermissionCategory?>(null) }
    var showDangerousOnly by remember { mutableStateOf(false) }

    var componentQuery by remember { mutableStateOf("") }
    var selectedComponentType by remember { mutableStateOf<ApkComponentType?>(null) }
    var showExportedOnly by remember { mutableStateOf(false) }

    var selectedSeverity by remember { mutableStateOf<SecuritySeverity?>(null) }

    val meta = result.metadata
    val iconBitmap = remember(meta.appIconBytes) {
        meta.appIconBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (iconBitmap != null) {
                                Image(
                                    bitmap = iconBitmap,
                                    contentDescription = "App Icon",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Android,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = meta.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = meta.packageFormat.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${meta.packageName} • ${FileUtils.formatBytes(meta.fileSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onExportJson) {
                        Icon(Icons.Default.Share, contentDescription = "Export JSON Report")
                    }
                    IconButton(onClick = onOpenExternal) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Install / Open With")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    if (selectedTabIndex < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            ) {
                ApkDetailTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selectedTabIndex == index) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            when (ApkDetailTab.entries[selectedTabIndex]) {
                ApkDetailTab.OVERVIEW -> ApkOverviewTab(metadata = result.metadata)
                ApkDetailTab.PERMISSIONS -> ApkPermissionsTab(
                    permissions = result.permissions,
                    summary = result.permissionSummary,
                    searchQuery = permissionQuery,
                    onSearchQueryChange = { permissionQuery = it },
                    selectedCategory = selectedPermissionCategory,
                    onCategorySelected = { selectedPermissionCategory = it },
                    onlyDangerous = showDangerousOnly,
                    onToggleDangerousOnly = { showDangerousOnly = !showDangerousOnly }
                )
                ApkDetailTab.COMPONENTS -> ApkComponentsTab(
                    components = result.components,
                    summary = result.componentsSummary,
                    searchQuery = componentQuery,
                    onSearchQueryChange = { componentQuery = it },
                    selectedType = selectedComponentType,
                    onTypeSelected = { selectedComponentType = it },
                    onlyExported = showExportedOnly,
                    onToggleExportedOnly = { showExportedOnly = !showExportedOnly }
                )
                ApkDetailTab.SIGNATURE -> ApkSignatureTab(signatureInfo = result.signature)
                ApkDetailTab.SECURITY -> ApkSecurityTab(
                    securityReport = result.security,
                    selectedSeverity = selectedSeverity,
                    onSeveritySelected = { selectedSeverity = it }
                )
                ApkDetailTab.FILES -> ApkFilesTab(archiveInfo = result.archive)
                ApkDetailTab.MANIFEST -> ApkManifestTab(manifestData = result.manifest)
            }
        }
    }
}
