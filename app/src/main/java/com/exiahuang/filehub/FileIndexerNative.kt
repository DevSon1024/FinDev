package com.exiahuang.filehub

import org.json.JSONObject

object FileIndexerNative {
    init {
        System.loadLibrary("filehub")
    }

    external fun rebuild(dirs: Array<String>, excludes: Array<String>)
    external fun getFileCount(): Int
    external fun search(query: String, maxResults: Int, type: String, searchInPath: Boolean): String
}
