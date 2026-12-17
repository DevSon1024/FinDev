package com.devson.findev.model

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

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
        private val docExts = setOf("pdf", "txt", "md", "doc", "docx", "odt", "ppt", "pptx", "xls", "xlsx", "csv", "tsv", "rtf")
        private val imageExts = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "svg", "ico")
        private val audioExts = setOf("mp3", "wav", "ogg", "flac", "aac", "m4a", "mid", "midi", "opus")
        private val videoExts = setOf("mp4", "webm", "mkv", "avi", "mov", "flv", "3gp", "ts", "m4v")
        private val codeExts = setOf(
            "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "json", "xml", "html", "css",
            "yaml", "yml", "toml", "gradle", "sh", "bat", "sql", "rs", "go", "rb", "php",
            "swift", "dart", "c", "cpp", "h", "hpp"
        )
        private val archiveExts = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "apk", "aab", "xapk")

        fun from(extension: String, isDirectory: Boolean): FileCategory {
            if (isDirectory) return FOLDER
            return when (extension) {
                in docExts -> DOCUMENT
                in imageExts -> IMAGE
                in audioExts -> AUDIO
                in videoExts -> VIDEO
                in codeExts -> CODE
                in archiveExts -> ARCHIVE
                else -> OTHER
            }
        }

        fun extensionsFor(category: FileCategory): Set<String> = when (category) {
            DOCUMENT -> docExts
            IMAGE -> imageExts
            AUDIO -> audioExts
            VIDEO -> videoExts
            CODE -> codeExts
            ARCHIVE -> archiveExts
            else -> emptySet()
        }
    }
}

@Immutable
data class ExtensionStat(
    val extension: String,
    val count: Int
)

@Immutable
data class SearchPageResult(
    val items: List<FileItem>,
    val totalCount: Int
)

@Immutable
data class FileItem(
    val name: String,
    val path: String,
    val size: Long,
    val modified: Long,
    val isDirectory: Boolean,
    val extension: String = extractExtension(name, isDirectory)
) {
    val category: FileCategory = FileCategory.from(extension, isDirectory)

    companion object {
        fun extractExtension(name: String, isDirectory: Boolean): String {
            if (isDirectory) return ""
            val dotIndex = name.lastIndexOf('.')
            if (dotIndex <= 0 || dotIndex == name.length - 1) return ""
            return name.substring(dotIndex + 1).lowercase()
        }
    }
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

@Immutable
data class IndexerState(
    val isIndexing: Boolean = false,
    val indexedCount: Int = 0,
    val fileCount: Int = 0,
    val includeHidden: Boolean = false,
    val indexedDirs: List<String> = listOf("/storage/emulated/0"),
    val statusText: String = "Not initialized"
)

@Immutable
data class ArchiveEntry(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val compressedSize: Long,
    val uncompressedSize: Long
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
    data class Document(val path: String, val viewerAsset: String, val extension: String) : FilePreview
    data class Package(val path: String, val extension: String) : FilePreview
    data class Archive(
        val path: String,
        val entries: List<ArchiveEntry>,
        val totalFiles: Int,
        val compressedSize: Long,
        val uncompressedSize: Long
    ) : FilePreview
    data class Unsupported(val extension: String, val reason: String) : FilePreview
    data class Error(val message: String) : FilePreview
}
