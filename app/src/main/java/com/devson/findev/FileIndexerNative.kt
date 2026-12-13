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

    external fun getFileCount(): Int
    external fun getExtensionCounts(): String
    external fun search(
        query: String,
        maxResults: Int,
        type: String,
        searchInPath: Boolean,
        extensions: Array<String> = emptyArray(),
        prefixExtensionMatch: Boolean = false
    ): String
}
