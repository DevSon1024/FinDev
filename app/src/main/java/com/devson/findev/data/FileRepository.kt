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
import com.devson.findev.model.ExtensionStat
import com.devson.findev.model.FileCategory
import com.devson.findev.model.FileItem
import com.devson.findev.model.FilePreview
import com.devson.findev.model.IndexerState
import com.devson.findev.model.SearchMode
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexer = FileIndexer()
    private var watcher: FileWatcher? = null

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
        if (watcher != null) return
        watcher = FileWatcher(
            context = context,
            getDirs = { _indexerState.value.indexedDirs },
            onChanged = {
                scope.launch {
                    rebuildIndex()
                }
            }
        ).also { it.start() }
    }

    fun stopWatching() {
        watcher?.stop()
        watcher = null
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
            startWatching()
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
        maxResults: Int = 200
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val parsed = parseSearchQuery(query, selectedExtensions)
        if (parsed.keywordQuery.isBlank() && parsed.extensions.isEmpty()) {
            return@withContext emptyList()
        }

        var json = indexer.search(
            query = parsed.keywordQuery,
            max = maxResults,
            type = mode.nativeType,
            searchInPath = searchInPath,
            extensions = parsed.extensions,
            prefixExtensionMatch = false
        )
        var items = parseSearchResults(json, category)

        if (items.isEmpty() && parsed.allowPrefixFallback && parsed.extensions.size == 1) {
            json = indexer.search(
                query = parsed.keywordQuery,
                max = maxResults,
                type = mode.nativeType,
                searchInPath = searchInPath,
                extensions = parsed.extensions,
                prefixExtensionMatch = true
            )
            items = parseSearchResults(json, category)
        }
        items
    }

    private fun parseSearchResults(json: org.json.JSONObject, category: FileCategory): List<FileItem> {
        val array = json.optJSONArray("results") ?: return emptyList()
        return buildList(array.length()) {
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
        private const val KEY_INCLUDE_HIDDEN = "include_hidden"
        private const val KEY_SORT_ORDER = "sort_order"
        private const val KEY_SEARCH_MODE = "search_mode"
        private const val KEY_SEARCH_IN_PATH = "search_in_path"
    }
}
