package com.devson.findev

import org.json.JSONObject

class FileIndexer {
    private var status = "not_initialized"
    var indexedDirs: List<String> = listOf("/storage/emulated/0")
    var excludePatterns: List<String> = emptyList()

    fun rebuild(
        dirs: List<String>?,
        includeHidden: Boolean = false,
        onProgress: ((Int) -> Unit)? = null
    ) {
        if (dirs != null) indexedDirs = dirs
        status = "indexing"
        val canonical = indexedDirs
            .map { dir -> runCatching { java.io.File(dir).canonicalPath }.getOrElse { dir } }
            .distinct()
        val listener = onProgress?.let { callback ->
            FileIndexerNative.IndexProgressListener { count -> callback(count) }
        }
        FileIndexerNative.rebuild(
            dirs = canonical.toTypedArray(),
            excludes = excludePatterns.toTypedArray(),
            includeHidden = includeHidden,
            listener = listener
        )
        status = "idle"
    }

    fun upsertPath(path: String, includeHidden: Boolean): Boolean {
        return FileIndexerNative.upsertPath(path, includeHidden)
    }

    fun removePath(path: String): Boolean {
        return FileIndexerNative.removePath(path)
    }

    fun saveSnapshot(snapshotPath: String): Boolean {
        return FileIndexerNative.saveSnapshot(snapshotPath)
    }

    fun loadSnapshot(snapshotPath: String): Int {
        val count = FileIndexerNative.loadSnapshot(snapshotPath)
        if (count > 0) status = "idle"
        return count
    }

    fun search(
        query: String,
        offset: Int = 0,
        max: Int = 100,
        type: String,
        searchInPath: Boolean = false,
        extensions: List<String> = emptyList(),
        prefixExtensionMatch: Boolean = false
    ): JSONObject {
        if (query.isBlank() && extensions.isEmpty()) {
            return JSONObject().put("totalCount", 0).put("results", org.json.JSONArray())
        }
        val json = FileIndexerNative.search(
            query = query,
            offset = offset,
            maxResults = max,
            type = type,
            searchInPath = searchInPath,
            extensions = extensions.toTypedArray(),
            prefixExtensionMatch = prefixExtensionMatch
        )
        return JSONObject(json)
    }

    fun getExtensionCounts(): JSONObject {
        return JSONObject(FileIndexerNative.getExtensionCounts())
    }

    fun getStatus(): JSONObject = JSONObject().apply {
        put("status", status)
        put("fileCount", FileIndexerNative.getFileCount())
        put("indexedDirectories", org.json.JSONArray(indexedDirs))
    }
}
