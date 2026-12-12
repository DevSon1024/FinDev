package com.devson.findev

import org.json.JSONObject

class FileIndexer {
    private var status = "not_initialized"
    var indexedDirs: List<String> = listOf("/storage/emulated/0")
    var excludePatterns: List<String> = emptyList()

    fun rebuild(dirs: List<String>?, includeHidden: Boolean = false) {
        if (dirs != null) indexedDirs = dirs
        status = "indexing"
        val canonical = indexedDirs.map { runCatching { java.io.File(it).canonicalPath }.getOrElse { it } as String }.distinct()
        FileIndexerNative.rebuild(canonical.toTypedArray(), excludePatterns.toTypedArray(), includeHidden)
        status = "idle"
    }

    fun search(query: String, max: Int, type: String, searchInPath: Boolean = false): JSONObject {
        if (query.isBlank()) return JSONObject().put("results", org.json.JSONArray())
        val json = FileIndexerNative.search(query, max, type, searchInPath)
        return JSONObject(json)
    }

    fun getStatus(): JSONObject = JSONObject().apply {
        put("status", status)
        put("fileCount", FileIndexerNative.getFileCount())
        put("indexedDirectories", org.json.JSONArray(indexedDirs))
    }
}
