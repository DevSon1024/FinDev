package com.devson.findev.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.Environment
import android.os.ParcelFileDescriptor
import com.devson.findev.FileIndexer
import com.devson.findev.FileIndexerNative
import com.devson.findev.FileWatcher
import com.devson.findev.PreviewHelper
import com.devson.findev.model.ArchiveEntry
import com.devson.findev.model.ExtensionStat
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.model.FilePreview
import com.devson.findev.model.IndexerState
import com.devson.findev.model.SearchMode
import com.devson.findev.model.SearchPageResult
import com.devson.findev.model.SortOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class FileRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("findev_prefs", Context.MODE_PRIVATE)
    private val snapshotFile = File(context.filesDir, "index.bin")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexer = FileIndexer()
    private var watcher: FileWatcher? = null
    val hasIndexedData: Boolean get() = FileIndexerNative.getFileCount() > 0

    private val _indexerState = MutableStateFlow(
        IndexerState(
            includeHidden = prefs.getBoolean(KEY_INCLUDE_HIDDEN, false),
            indexedDirs = listOf(Environment.getExternalStorageDirectory().absolutePath)
        )
    )
    val indexerState: StateFlow<IndexerState> = _indexerState.asStateFlow()

    private val _extensionStats = MutableStateFlow<List<ExtensionStat>>(emptyList())
    val extensionStats: StateFlow<List<ExtensionStat>> = _extensionStats.asStateFlow()

    var savedSortOrder: SortOrder
        get() = SortOrder.entries.firstOrNull {
            it.name == prefs.getString(KEY_SORT_ORDER, SortOrder.NAME.name)
        } ?: SortOrder.NAME
        set(value) {
            prefs.edit().putString(KEY_SORT_ORDER, value.name).apply()
        }

    var savedSearchMode: SearchMode
        get() = SearchMode.entries.firstOrNull {
            it.name == prefs.getString(KEY_SEARCH_MODE, SearchMode.STRING.name)
        } ?: SearchMode.STRING
        set(value) {
            prefs.edit().putString(KEY_SEARCH_MODE, value.name).apply()
        }

    var savedSearchInPath: Boolean
        get() = prefs.getBoolean(KEY_SEARCH_IN_PATH, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SEARCH_IN_PATH, value).apply()
        }

    fun startWatching() {
        if (watcher != null || !hasIndexedData) return
        watcher = FileWatcher(
            context = context,
            getDirs = { _indexerState.value.indexedDirs },
            onIncrementalChanges = { upserts, removals ->
                scope.launch {
                    applyIncrementalChanges(upserts, removals)
                }
            }
        ).also { it.start() }
    }

    fun stopWatching() {
        watcher?.stop()
        watcher = null
    }

    suspend fun loadCachedSnapshot(): Int = withContext(Dispatchers.IO) {
        if (!snapshotFile.exists()) return@withContext 0
        val count = indexer.loadSnapshot(snapshotFile.absolutePath)
        if (count > 0) {
            _extensionStats.value = loadExtensionStatsInternal()
            _indexerState.update {
                it.copy(
                    isIndexing = false,
                    indexedCount = count,
                    fileCount = count,
                    statusText = "Loaded $count cached items"
                )
            }
        }
        count
    }

    private suspend fun applyIncrementalChanges(
        upserts: List<String>,
        removals: List<String>
    ) = withContext(Dispatchers.IO) {
        if (_indexerState.value.isIndexing) return@withContext
        val includeHidden = _indexerState.value.includeHidden
        var changed = false
        for (path in removals) {
            if (indexer.removePath(path)) changed = true
        }
        for (path in upserts) {
            if (indexer.upsertPath(path, includeHidden)) changed = true
        }
        if (changed) {
            val count = FileIndexerNative.getFileCount()
            _extensionStats.value = loadExtensionStatsInternal()
            indexer.saveSnapshot(snapshotFile.absolutePath)
            _indexerState.update {
                it.copy(
                    fileCount = count,
                    indexedCount = count,
                    statusText = "Indexed $count items${if (includeHidden) " (incl. hidden)" else ""}"
                )
            }
        }
    }

    suspend fun rebuildIndex(
        dirs: List<String>? = null,
        includeHidden: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        val targetDirs = dirs ?: _indexerState.value.indexedDirs
        val showHidden = includeHidden ?: _indexerState.value.includeHidden
        if (includeHidden != null) {
            prefs.edit().putBoolean(KEY_INCLUDE_HIDDEN, showHidden).apply()
        }
        _indexerState.update {
            it.copy(
                isIndexing = true,
                indexedCount = 0,
                includeHidden = showHidden,
                indexedDirs = targetDirs,
                statusText = "Indexing device storage..."
            )
        }
        runCatching {
            indexer.rebuild(targetDirs, showHidden) { count ->
                _indexerState.update { current ->
                    current.copy(indexedCount = count)
                }
            }
        }.onSuccess {
            val count = FileIndexerNative.getFileCount()
            val stats = loadExtensionStatsInternal()
            indexer.saveSnapshot(snapshotFile.absolutePath)
            _extensionStats.value = stats
            _indexerState.update {
                it.copy(
                    isIndexing = false,
                    indexedCount = count,
                    fileCount = count,
                    includeHidden = showHidden,
                    statusText = "Indexed $count items${if (showHidden) " (incl. hidden)" else ""}"
                )
            }
            startWatching()
        }.onFailure { err ->
            _indexerState.update {
                it.copy(
                    isIndexing = false,
                    statusText = "Index error: ${err.message ?: "Unknown"}"
                )
            }
        }
    }

    suspend fun search(
        query: String,
        mode: SearchMode,
        searchInPath: Boolean,
        category: FileCategory,
        selectedExtensions: Set<String> = emptySet(),
        page: Int = 0,
        pageSize: Int = DEFAULT_PAGE_SIZE
    ): SearchPageResult = withContext(Dispatchers.IO) {
        val parsed = parseSearchQuery(query, selectedExtensions)
        if (parsed.keywordQuery.isBlank() && parsed.extensions.isEmpty()) {
            return@withContext SearchPageResult(emptyList(), 0)
        }

        val categoryExts = FileCategory.extensionsFor(category)
        val effectiveExts = when {
            categoryExts.isEmpty() -> parsed.extensions
            parsed.extensions.isEmpty() -> categoryExts.toList()
            else -> parsed.extensions.filter { it in categoryExts }
        }

        if (categoryExts.isNotEmpty() && parsed.extensions.isNotEmpty() && effectiveExts.isEmpty()) {
            return@withContext SearchPageResult(emptyList(), 0)
        }

        val needsPostFilter = category == FileCategory.FOLDER || category == FileCategory.OTHER
        val fetchOffset = if (needsPostFilter) 0 else page * pageSize
        val fetchMax = if (needsPostFilter) 2000 else pageSize

        var json = indexer.search(
            query = parsed.keywordQuery,
            offset = fetchOffset,
            max = fetchMax,
            type = mode.nativeType,
            searchInPath = searchInPath,
            extensions = effectiveExts,
            prefixExtensionMatch = false
        )
        var (items, totalCount) = parseSearchResults(json, category)

        if (items.isEmpty() && parsed.allowPrefixFallback && effectiveExts.size == 1) {
            json = indexer.search(
                query = parsed.keywordQuery,
                offset = fetchOffset,
                max = fetchMax,
                type = mode.nativeType,
                searchInPath = searchInPath,
                extensions = effectiveExts,
                prefixExtensionMatch = true
            )
            val fallback = parseSearchResults(json, category)
            items = fallback.first
            totalCount = fallback.second
        }

        if (needsPostFilter) {
            val filtered = items
            val fromIndex = (page * pageSize).coerceAtMost(filtered.size)
            val toIndex = ((page + 1) * pageSize).coerceAtMost(filtered.size)
            SearchPageResult(filtered.subList(fromIndex, toIndex), filtered.size)
        } else {
            SearchPageResult(items, totalCount)
        }
    }

    private fun parseSearchResults(json: org.json.JSONObject, category: FileCategory): Pair<List<FileItem>, Int> {
        val totalCount = json.optInt("totalCount", 0)
        val array = json.optJSONArray("results") ?: return emptyList<FileItem>() to 0
        val list = buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name")
                val isDir = obj.optBoolean("isDirectory", false)
                val ext = obj.optString("ext").ifEmpty {
                    FileItem.extractExtension(name, isDir)
                }
                val item = FileItem(
                    name = name,
                    path = obj.optString("path"),
                    size = obj.optLong("size", 0L),
                    modified = obj.optLong("modified", 0L),
                    isDirectory = isDir,
                    extension = ext
                )
                if (category == FileCategory.ALL || item.category == category) {
                    add(item)
                }
            }
        }
        return list to totalCount
    }

    private data class ParsedQuery(
        val keywordQuery: String,
        val extensions: List<String>,
        val allowPrefixFallback: Boolean
    )

    private fun parseSearchQuery(rawQuery: String, pickerExtensions: Set<String>): ParsedQuery {
        val tokens = rawQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val inlineExts = linkedSetOf<String>()
        val dotExts = linkedSetOf<String>()
        val keywords = mutableListOf<String>()

        for (token in tokens) {
            val lower = token.lowercase()
            when {
                lower.startsWith("ext:") && lower.length > 4 -> {
                    lower.substring(4)
                        .split(',')
                        .map { it.trim().removePrefix(".") }
                        .filter { it.isNotEmpty() }
                        .forEach { inlineExts.add(it) }
                }
                lower.startsWith(".") && lower.length > 1 && !lower.contains('/') -> {
                    dotExts.add(lower.substring(1))
                }
                else -> keywords.add(token)
            }
        }

        val combined = linkedSetOf<String>().apply {
            addAll(inlineExts)
            addAll(dotExts)
            pickerExtensions.mapTo(this) { it.lowercase().removePrefix(".") }
        }

        return ParsedQuery(
            keywordQuery = keywords.joinToString(" "),
            extensions = combined.toList(),
            allowPrefixFallback = dotExts.size == 1 && inlineExts.isEmpty() && pickerExtensions.isEmpty()
        )
    }

    private fun loadExtensionStatsInternal(): List<ExtensionStat> {
        val json = indexer.getExtensionCounts()
        val array = json.optJSONArray("extensions") ?: return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val ext = obj.optString("ext")
                val count = obj.optInt("count", 0)
                if (ext.isNotEmpty() && count > 0) {
                    add(ExtensionStat(extension = ext, count = count))
                }
            }
        }
    }

    suspend fun listDirectory(
        path: String,
        showHidden: Boolean = false,
        sortOrder: SortOrder = SortOrder.NAME
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val children = dir.listFiles() ?: return@withContext emptyList()
        val mapped = children.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { file ->
                FileItem(
                    name = file.name,
                    path = file.absolutePath,
                    size = if (file.isDirectory) 0L else file.length(),
                    modified = file.lastModified(),
                    isDirectory = file.isDirectory
                )
            }
            .toList()

        val comparator = when (sortOrder) {
            SortOrder.NAME -> compareByDescending<FileItem> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortOrder.MODIFIED -> compareByDescending<FileItem> { it.isDirectory }
                .thenByDescending { it.modified }
            SortOrder.SIZE -> compareByDescending<FileItem> { it.isDirectory }
                .thenByDescending { it.size }
        }
        mapped.sortedWith(comparator)
    }

    suspend fun loadPreview(fileItem: FileItem): FilePreview = withContext(Dispatchers.IO) {
        val file = File(fileItem.path)
        if (!file.exists() || !file.canRead()) {
            return@withContext FilePreview.Error("File not found or permission denied")
        }
        val ext = fileItem.extension
        return@withContext when (ext) {
            "png", "jpg", "jpeg", "gif", "webp", "bmp" -> {
                val bitmap = decodeSampledBitmap(file.absolutePath, 2048, 2048)
                if (bitmap != null) FilePreview.Image(bitmap)
                else FilePreview.Error("Unable to decode image")
            }
            "pdf" -> {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            FilePreview.Pdf(file.absolutePath, renderer.pageCount)
                        }
                    }
                }.getOrElse { FilePreview.Error("Unable to open PDF: ${it.message}") }
            }
            "mp3", "wav", "ogg", "flac", "aac", "m4a", "mid", "midi", "opus" -> {
                FilePreview.Media(file.absolutePath, isAudio = true, extension = ext)
            }
            "mp4", "webm", "mkv", "avi", "mov", "3gp", "m4v", "ts" -> {
                FilePreview.Media(file.absolutePath, isAudio = false, extension = ext)
            }
            "html", "htm", "xhtml", "mhtml", "svg" -> {
                FilePreview.Web(file.absolutePath, extension = ext)
            }
            "docx" -> FilePreview.Document(file.absolutePath, "viewers/docx.html", ext)
            "xlsx", "xls", "csv", "ods" -> FilePreview.Document(file.absolutePath, "viewers/xlsx.html", ext)
            "pptx" -> FilePreview.Document(file.absolutePath, "viewers/pptx.html", ext)
            "md", "markdown" -> FilePreview.Document(file.absolutePath, "viewers/markdown.html", ext)
            "epub" -> FilePreview.Document(file.absolutePath, "viewers/epub.html", ext)
            "apk", "aab", "xapk", "apks", "apkm" -> FilePreview.Package(file.absolutePath, ext)
            "zip", "jar" -> readArchivePreview(file)
            else -> {
                val json = PreviewHelper.getPreview(file.absolutePath)
                if (!json.optBoolean("success", false)) {
                    FilePreview.Unsupported(
                        extension = ext,
                        reason = json.optString("error", "Preview not supported")
                    )
                } else {
                    when (json.optString("contentEncoding")) {
                        "utf8" -> FilePreview.Text(
                            content = json.optString("data"),
                            charset = json.optString("charset", "UTF-8"),
                            truncated = json.optBoolean("truncated", false),
                            extension = ext
                        )
                        else -> FilePreview.Unsupported(
                            extension = ext,
                            reason = "Open externally to view .$ext files"
                        )
                    }
                }
            }
        }
    }

    private fun readArchivePreview(file: File): FilePreview {
        return runCatching {
            java.util.zip.ZipFile(file).use { zip ->
                val entries = mutableListOf<ArchiveEntry>()
                var totalFiles = 0
                var totalCompressed = 0L
                var totalUncompressed = 0L
                val enumEntries = zip.entries()
                while (enumEntries.hasMoreElements()) {
                    val entry = enumEntries.nextElement()
                    val cleanPath = entry.name.trimEnd('/')
                    if (cleanPath.isEmpty()) continue
                    val entryName = cleanPath.substringAfterLast('/')
                    val comp = entry.compressedSize.coerceAtLeast(0L)
                    val uncomp = entry.size.coerceAtLeast(0L)
                    if (!entry.isDirectory) {
                        totalFiles++
                        totalCompressed += comp
                        totalUncompressed += uncomp
                    }
                    entries.add(
                        ArchiveEntry(
                            name = entryName,
                            fullPath = cleanPath,
                            isDirectory = entry.isDirectory,
                            compressedSize = comp,
                            uncompressedSize = uncomp
                        )
                    )
                }
                FilePreview.Archive(
                    path = file.absolutePath,
                    entries = entries,
                    totalFiles = totalFiles,
                    compressedSize = totalCompressed,
                    uncompressedSize = totalUncompressed
                )
            }
        }.getOrElse {
            FilePreview.Error("Unable to read archive: ${it.message}")
        }
    }

    suspend fun extractArchiveEntry(archivePath: String, entryPath: String): FileItem? = withContext(Dispatchers.IO) {
        runCatching {
            val previewDir = File(context.cacheDir, "archive_preview").apply { mkdirs() }
            java.util.zip.ZipFile(File(archivePath)).use { zip ->
                val entry = zip.getEntry(entryPath) ?: return@withContext null
                val safeName = entryPath.substringAfterLast('/').ifEmpty { "entry" }
                val outFile = File(previewDir, safeName)
                zip.getInputStream(entry).use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                FileItem(
                    name = safeName,
                    path = outFile.absolutePath,
                    size = outFile.length(),
                    modified = outFile.lastModified(),
                    isDirectory = false
                )
            }
        }.getOrNull()
    }

    fun clearArchivePreviewCache() {
        runCatching {
            File(context.cacheDir, "archive_preview").deleteRecursively()
        }
    }

    private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        var inSampleSize = 1
        val (height, width) = options.outHeight to options.outWidth
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        return BitmapFactory.decodeFile(path, decodeOptions)
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 100
        private const val KEY_INCLUDE_HIDDEN = "include_hidden"
        private const val KEY_SORT_ORDER = "sort_order"
        private const val KEY_SEARCH_MODE = "search_mode"
        private const val KEY_SEARCH_IN_PATH = "search_in_path"
    }
}
