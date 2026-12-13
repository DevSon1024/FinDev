package com.devson.findev

object FileIndexerNative {
    init {
        System.loadLibrary("filehub")
    }

    fun interface IndexProgressListener {
        fun onProgress(indexedCount: Int)
    }

    external fun rebuild(
        dirs: Array<String>,
        excludes: Array<String>,
        includeHidden: Boolean = false,
        listener: IndexProgressListener? = null
    )

    external fun upsertPath(path: String, includeHidden: Boolean = false): Boolean
    external fun removePath(path: String): Boolean
    external fun saveSnapshot(snapshotPath: String): Boolean
    external fun loadSnapshot(snapshotPath: String): Int

    external fun getFileCount(): Int
    external fun getExtensionCounts(): String
    external fun search(
        query: String,
        offset: Int,
        maxResults: Int,
        type: String,
        searchInPath: Boolean,
        extensions: Array<String> = emptyArray(),
        prefixExtensionMatch: Boolean = false
    ): String
}
