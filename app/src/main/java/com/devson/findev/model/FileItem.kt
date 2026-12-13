package com.devson.findev.model

import android.graphics.Bitmap

enum class FileCategory(val label: String) {
    ALL("All"),
    FOLDER("Folders"),
    DOCUMENT("Docs"),
    IMAGE("Images"),
    AUDIO("Audio"),
    VIDEO("Video"),
    CODE("Code"),
    ARCHIVE("Archives"),
    OTHER("Other");

    companion object {
        private val docExts = setOf("pdf", "txt", "md", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "csv", "tsv", "rtf")
        private val imageExts = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "svg")
        private val audioExts = setOf("mp3", "wav", "ogg", "flac", "aac", "m4a", "mid", "midi", "opus")
        private val videoExts = setOf("mp4", "webm", "mkv", "avi", "mov", "3gp")
        private val codeExts = setOf(
            "kt", "java", "py", "js", "ts", "tsx", "jsx", "json", "xml", "html", "css",
            "yaml", "yml", "sh", "bat", "sql", "rs", "go", "rb", "php", "swift", "c", "cpp", "h"
        )
        private val archiveExts = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apk")

        fun from(extension: String, isDirectory: Boolean): FileCategory {
            if (isDirectory) return FOLDER
            return when (extension.lowercase()) {
                in docExts -> DOCUMENT
                in imageExts -> IMAGE
                in audioExts -> AUDIO
                in videoExts -> VIDEO
                in codeExts -> CODE
                in archiveExts -> ARCHIVE
                else -> OTHER
            }
        }
    }
}

data class FileItem(
    val name: String,
    val path: String,
    val size: Long,
    val modified: Long,
    val isDirectory: Boolean
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()

    val category: FileCategory
        get() = FileCategory.from(extension, isDirectory)
}

enum class SearchMode(val label: String, val nativeType: String) {
    STRING("Tokens", "string"),
    FUZZY("Fuzzy", "fuzzy")
}

enum class SortOrder(val label: String) {
    NAME("Name"),
    MODIFIED("Modified"),
    SIZE("Size")
}

data class IndexerState(
    val isIndexing: Boolean = false,
    val indexedCount: Int = 0,
    val fileCount: Int = 0,
    val includeHidden: Boolean = false,
    val indexedDirs: List<String> = listOf("/storage/emulated/0"),
    val statusText: String = "Not initialized"
)

sealed interface FilePreview {
    data object Loading : FilePreview
    data class Text(
        val content: String,
        val charset: String,
        val truncated: Boolean,
        val extension: String
    ) : FilePreview

    data class Image(val bitmap: Bitmap) : FilePreview
    data class Pdf(val path: String, val pageCount: Int) : FilePreview
    data class Media(val path: String, val isAudio: Boolean, val extension: String) : FilePreview
    data class Web(val path: String, val extension: String) : FilePreview
    data class Unsupported(val extension: String, val reason: String) : FilePreview
    data class Error(val message: String) : FilePreview
}
