package com.devson.findev.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.devson.findev.PreviewHelper
import com.devson.findev.data.FileRepository
import com.devson.findev.features.apkanalyzer.data.export.ApkReportExporter
import com.devson.findev.features.apkanalyzer.data.repository.ApkAnalyzerRepositoryImpl
import com.devson.findev.features.apkanalyzer.domain.model.ApkAnalysisResult
import com.devson.findev.features.apkanalyzer.ui.ApkDetailsScreen
import com.devson.findev.model.ArchiveEntry
import com.devson.findev.model.FileItem
import com.devson.findev.model.FilePreview
import com.devson.findev.ui.components.FileTypeIcon
import com.devson.findev.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileViewerScreen(
    fileItem: FileItem,
    repository: FileRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    var preview by remember(fileItem.path) { mutableStateOf<FilePreview>(FilePreview.Loading) }
    var forceInAppBrowser by remember(fileItem.path) { mutableStateOf(false) }
    var showRawMarkdown by remember(fileItem.path) { mutableStateOf(false) }
    var rawMarkdownText by remember(fileItem.path) { mutableStateOf<FilePreview.Text?>(null) }
    var nestedArchiveItem by remember(fileItem.path) { mutableStateOf<FileItem?>(null) }

    val activeNested = nestedArchiveItem
    if (activeNested != null) {
        FileViewerScreen(
            fileItem = activeNested,
            repository = repository,
            onBack = { nestedArchiveItem = null }
        )
        return
    }

    if (fileItem.extension in setOf("apk", "aab", "xapk", "apks", "apkm")) {
        PackageAnalyzerHost(
            fileItem = fileItem,
            onBack = onBack
        )
        return
    }

    DisposableEffect(fileItem.path) {
        onDispose {
            if (fileItem.extension in setOf("zip", "jar", "apk")) {
                repository.clearArchivePreviewCache()
            }
        }
    }

    LaunchedEffect(fileItem.path) {
        preview = FilePreview.Loading
        preview = repository.loadPreview(fileItem)
    }

    LaunchedEffect(showRawMarkdown, fileItem.path) {
        if (showRawMarkdown && rawMarkdownText == null) {
            val json = withContext(Dispatchers.IO) { PreviewHelper.getPreview(fileItem.path) }
            if (json.optBoolean("success", false) && json.optString("contentEncoding") == "utf8") {
                rawMarkdownText = FilePreview.Text(
                    content = json.optString("data"),
                    charset = json.optString("charset", "UTF-8"),
                    truncated = json.optBoolean("truncated", false),
                    extension = fileItem.extension
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = fileItem.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = FileUtils.formatBytes(fileItem.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (fileItem.extension == "md" || fileItem.extension == "markdown") {
                        IconButton(onClick = { showRawMarkdown = !showRawMarkdown }) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = if (showRawMarkdown) "Show rendered Markdown" else "Show raw Markdown",
                                tint = if (showRawMarkdown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    IconButton(onClick = { forceInAppBrowser = !forceInAppBrowser }) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = if (forceInAppBrowser) "Use native viewer" else "Open in in-app browser",
                            tint = if (forceInAppBrowser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { FileUtils.shareFile(context, fileItem.path) }) {
                        Icon(Icons.Default.Share, contentDescription = "Share file")
                    }
                    IconButton(onClick = { FileUtils.openExternally(context, fileItem.path) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open externally")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (forceInAppBrowser) {
                InAppBrowserContent(path = fileItem.path)
            } else {
                when (val state = preview) {
                    is FilePreview.Loading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    is FilePreview.Text -> {
                        TextPreviewContent(state)
                    }
                    is FilePreview.Image -> {
                        ZoomableImageContent(state.bitmap, fileItem.name)
                    }
                    is FilePreview.Pdf -> {
                        PdfViewerContent(state.path, state.pageCount)
                    }
                    is FilePreview.Media -> {
                        if (state.isAudio) {
                            AudioPlayerContent(
                                fileItem = fileItem,
                                onOpenExternal = { FileUtils.openExternally(context, fileItem.path) }
                            )
                        } else {
                            VideoPlayerContent(
                                fileItem = fileItem,
                                onOpenExternal = { FileUtils.openExternally(context, fileItem.path) },
                                onTryInAppBrowser = { forceInAppBrowser = true }
                            )
                        }
                    }
                    is FilePreview.Web -> {
                        InAppBrowserContent(path = state.path)
                    }
                    is FilePreview.Package -> Unit
                    is FilePreview.Document -> {
                        if ((state.extension == "md" || state.extension == "markdown") && showRawMarkdown) {
                            val raw = rawMarkdownText
                            if (raw != null) TextPreviewContent(raw)
                            else CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else {
                            OfflineDocumentWebView(
                                file = File(state.path),
                                viewerHtmlAsset = state.viewerAsset,
                                isDarkTheme = isDarkTheme
                            )
                        }
                    }
                    is FilePreview.Archive -> {
                        ArchiveViewer(
                            archive = state,
                            onOpenEntry = { entry ->
                                scope.launch {
                                    val extracted = repository.extractArchiveEntry(state.path, entry.fullPath)
                                    if (extracted != null) {
                                        nestedArchiveItem = extracted
                                    }
                                }
                            }
                        )
                    }
                    is FilePreview.Unsupported -> {
                        UnsupportedPreviewContent(
                            reason = state.reason,
                            onOpenInAppBrowser = { forceInAppBrowser = true },
                            onOpenExternal = { FileUtils.openExternally(context, fileItem.path) }
                        )
                    }
                    is FilePreview.Error -> {
                        UnsupportedPreviewContent(
                            reason = state.message,
                            onOpenInAppBrowser = { forceInAppBrowser = true },
                            onOpenExternal = { FileUtils.openExternally(context, fileItem.path) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextPreviewContent(state: FilePreview.Text) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        if (state.truncated) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = "Showing first 256 KB (${state.charset}). Open externally for full file.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        SelectionContainer {
            Text(
                text = state.content,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun ZoomableImageContent(bitmap: Bitmap, contentDescription: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    if (newScale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
        )
    }
}

@Composable
private fun PdfViewerContent(path: String, pageCount: Int) {
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(path, currentPage) {
        pageBitmap = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (currentPage in 0 until renderer.pageCount) {
                            renderer.openPage(currentPage).use { page ->
                                val width = (page.width * 2).coerceAtLeast(1080)
                                val height = (page.height * 2).coerceAtLeast(1440)
                                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        } else null
                    }
                }
            }.getOrNull()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val bmp = pageBitmap
            if (bmp != null) {
                ZoomableImageContent(bmp, "PDF page ${currentPage + 1} of $pageCount")
            } else {
                CircularProgressIndicator()
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = { if (currentPage > 0) currentPage-- },
                    enabled = currentPage > 0
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous page")
                    Text("Prev")
                }
                Text(
                    text = "Page ${currentPage + 1} / $pageCount",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                FilledTonalButton(
                    onClick = { if (currentPage < pageCount - 1) currentPage++ },
                    enabled = currentPage < pageCount - 1
                ) {
                    Text("Next")
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next page")
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerContent(
    fileItem: FileItem,
    onOpenExternal: () -> Unit,
    onTryInAppBrowser: () -> Unit
) {
    var playbackError by remember(fileItem.path) { mutableStateOf(false) }

    if (playbackError) {
        UnsupportedPreviewContent(
            reason = "Built-in VideoView could not decode .${fileItem.extension}. Try the in-app browser or an external player.",
            onOpenInAppBrowser = onTryInAppBrowser,
            onOpenExternal = onOpenExternal
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setVideoURI(Uri.fromFile(File(fileItem.path)))
                    setOnPreparedListener { mp ->
                        mp.isLooping = false
                        start()
                    }
                    setOnErrorListener { _, _, _ ->
                        playbackError = true
                        true
                    }
                }
            }
        )
    }
}

@Composable
private fun AudioPlayerContent(
    fileItem: FileItem,
    onOpenExternal: () -> Unit
) {
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(1) }

    val player = remember(fileItem.path) {
        runCatching {
            MediaPlayer().apply {
                setDataSource(fileItem.path)
                prepare()
            }
        }.getOrNull()
    }

    LaunchedEffect(player, isPlaying) {
        if (player != null) {
            durationMs = player.duration.coerceAtLeast(1)
            while (isPlaying) {
                positionMs = player.currentPosition
                delay(250)
            }
        }
    }

    DisposableEffect(player) {
        player?.setOnCompletionListener {
            isPlaying = false
            positionMs = 0
        }
        onDispose {
            runCatching { player?.release() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Icon(
                imageVector = Icons.Default.AudioFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(28.dp)
                    .size(64.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = fileItem.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${fileItem.extension.uppercase()} • ${FileUtils.formatBytes(fileItem.size)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (player != null) {
            Slider(
                value = positionMs.toFloat(),
                onValueChange = { newPos ->
                    positionMs = newPos.toInt()
                    player.seekTo(positionMs)
                },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (player != null) {
                Button(
                    onClick = {
                        if (isPlaying) {
                            player.pause()
                            isPlaying = false
                        } else {
                            player.start()
                            isPlaying = true
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (isPlaying) "Pause" else "Play Audio")
                }
            }
            FilledTonalButton(onClick = onOpenExternal) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Open in Player")
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppBrowserContent(path: String) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = true
                settings.allowContentAccess = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadUrl(Uri.fromFile(File(path)).toString())
            }
        }
    )
}

@Composable
private fun UnsupportedPreviewContent(
    reason: String,
    onOpenInAppBrowser: () -> Unit,
    onOpenExternal: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = onOpenInAppBrowser) {
                Icon(Icons.Default.Language, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("In-App Browser")
            }
            Button(onClick = onOpenExternal) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("External App")
            }
        }
    }
}


@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfflineDocumentWebView(
    file: File,
    viewerHtmlAsset: String,
    isDarkTheme: Boolean
) {
    val context = LocalContext.current
    var webViewRef by remember(file.absolutePath, viewerHtmlAsset) { mutableStateOf<WebView?>(null) }

    val assetLoader = remember(file.absolutePath, context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .addPathHandler("/local-file/") { _ ->
                runCatching {
                    val stream = FileInputStream(file)
                    WebResourceResponse(
                        "application/octet-stream",
                        null,
                        200,
                        "OK",
                        mapOf("Access-Control-Allow-Origin" to "*"),
                        stream
                    )
                }.getOrNull()
            }
            .build()
    }

    DisposableEffect(file.absolutePath, viewerHtmlAsset) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    val themeParam = if (isDarkTheme) "dark" else "light"
    val targetUrl = "https://appassets.androidplatform.net/assets/$viewerHtmlAsset?theme=$themeParam"

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }
                }
                webChromeClient = WebChromeClient()
                loadUrl(targetUrl)
                webViewRef = this
            }
        }
    )
}

@Composable
private fun ArchiveViewer(
    archive: FilePreview.Archive,
    onOpenEntry: (ArchiveEntry) -> Unit
) {
    var currentDir by remember(archive.path) { mutableStateOf("") }

    val visibleEntries = remember(archive.entries, currentDir) {
        val prefix = if (currentDir.isEmpty()) "" else "$currentDir/"
        val folders = linkedMapOf<String, ArchiveEntry>()
        val files = mutableListOf<ArchiveEntry>()

        for (entry in archive.entries) {
            if (prefix.isNotEmpty() && !entry.fullPath.startsWith(prefix)) continue
            val remainder = entry.fullPath.removePrefix(prefix)
            if (remainder.isEmpty()) continue
            val slashIdx = remainder.indexOf('/')
            if (slashIdx >= 0) {
                val folderName = remainder.substring(0, slashIdx)
                val folderPath = if (currentDir.isEmpty()) folderName else "$currentDir/$folderName"
                folders.putIfAbsent(
                    folderPath,
                    ArchiveEntry(
                        name = folderName,
                        fullPath = folderPath,
                        isDirectory = true,
                        compressedSize = 0L,
                        uncompressedSize = 0L
                    )
                )
            } else if (entry.isDirectory) {
                folders.putIfAbsent(entry.fullPath, entry)
            } else {
                files.add(entry)
            }
        }

        val sortedFolders = folders.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        val sortedFiles = files.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        sortedFolders + sortedFiles
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "${NumberFormat.getInstance().format(archive.totalFiles)} files in archive",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Compressed: ${FileUtils.formatBytes(archive.compressedSize)} • Uncompressed: ${FileUtils.formatBytes(archive.uncompressedSize)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { currentDir = "" },
                label = { Text("Root") }
            )
            if (currentDir.isNotEmpty()) {
                val segments = currentDir.split('/')
                segments.forEachIndexed { index, segment ->
                    val targetPath = segments.take(index + 1).joinToString("/")
                    AssistChip(
                        onClick = { currentDir = targetPath },
                        label = { Text(segment) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visibleEntries, key = { "${it.isDirectory}:${it.fullPath}" }) { entry ->
                val pseudoItem = remember(entry) {
                    FileItem(
                        name = entry.name,
                        path = entry.fullPath,
                        size = entry.uncompressedSize,
                        modified = 0L,
                        isDirectory = entry.isDirectory
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (entry.isDirectory) {
                                currentDir = entry.fullPath
                            } else {
                                onOpenEntry(entry)
                            }
                        }
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { FileTypeIcon(file = pseudoItem) },
                        headlineContent = {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                text = if (entry.isDirectory) {
                                    "Folder"
                                } else {
                                    "${FileUtils.formatBytes(entry.uncompressedSize)} (compressed ${FileUtils.formatBytes(entry.compressedSize)})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PackageAnalyzerHost(
    fileItem: FileItem,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var analysisResult by remember(fileItem.path) { mutableStateOf<ApkAnalysisResult?>(null) }
    var errorMessage by remember(fileItem.path) { mutableStateOf<String?>(null) }

    LaunchedEffect(fileItem.path) {
        analysisResult = null
        errorMessage = null
        val repo = ApkAnalyzerRepositoryImpl(context)
        val res = withContext(Dispatchers.IO) {
            repo.analyzeFile(File(fileItem.path))
        }
        res.onSuccess { analysisResult = it }
            .onFailure { errorMessage = it.message ?: "Unable to analyze package" }
    }

    when {
        analysisResult != null -> {
            val result = analysisResult!!
            ApkDetailsScreen(
                result = result,
                onBack = onBack,
                onExportJson = {
                    runCatching {
                        val reportDir = File(context.cacheDir, "apk_reports").apply { mkdirs() }
                        val outFile = File(reportDir, "${result.metadata.packageName}_report.json")
                        outFile.outputStream().use { stream ->
                            ApkReportExporter().exportToJson(result, stream)
                        }
                        FileUtils.shareFile(context, outFile.absolutePath)
                    }
                },
                onOpenExternal = {
                    FileUtils.openExternally(context, fileItem.path)
                }
            )
        }
        errorMessage != null -> {
            UnsupportedPreviewContent(
                reason = errorMessage ?: "Analysis failed",
                onOpenInAppBrowser = {},
                onOpenExternal = { FileUtils.openExternally(context, fileItem.path) }
            )
        }
        else -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ContainedLoadingIndicator(modifier = Modifier.size(64.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Analyzing ${fileItem.name}...",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
