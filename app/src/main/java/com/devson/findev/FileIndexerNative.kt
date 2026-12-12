package com.devson.findev

import org.json.JSONObject

object FileIndexerNative {
    init {
        System.loadLibrary("filehub")
    }

    external fun rebuild(dirs: Array<String>, excludes: Array<String>, includeHidden: Boolean = false)
    external fun getFileCount(): Int
    external fun search(query: String, maxResults: Int, type: String, searchInPath: Boolean): String
}
